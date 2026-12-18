package io.github.codingjona.jonacraft.core;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

/**
 * Bounded, round-robin scheduler owned by the integrated server thread.
 * Tasks and validity checks must be short and cooperative; elapsed time cannot
 * preempt running work. No world references are captured by the scheduler itself.
 */
public final class TickScheduler {
    public enum Priority { NORMAL, URGENT }
    public static final int MAX_TRACKED_MODULES = 256;
    private static final int URGENT_BURST = 3;

    public record Metrics(int pending, long accepted, long rejected, long executed,
                          long failed, long canceled, long lastTickNanos) {}
    public record ModuleMetrics(int pending, long accepted, long rejected, long executed,
                                long failed, long canceled, long totalNanos, long maxNanos) {}
    private record Work(BooleanSupplier valid, Runnable task) {}

    private static final class ModuleQueue {
        final ArrayDeque<Work> normal = new ArrayDeque<>();
        final ArrayDeque<Work> urgent = new ArrayDeque<>();
        int urgentRun;
        long accepted, rejected, executed, failed, canceled, totalNanos, maxNanos;
        int size() { return normal.size() + urgent.size(); }
        Work take() {
            if (!urgent.isEmpty() && (normal.isEmpty() || urgentRun < URGENT_BURST)) {
                urgentRun = Math.min(URGENT_BURST, urgentRun + 1);
                return urgent.removeFirst();
            }
            urgentRun = 0;
            return normal.removeFirst();
        }
        ModuleMetrics snapshot() {
            return new ModuleMetrics(size(), accepted, rejected, executed, failed, canceled, totalNanos, maxNanos);
        }
    }

    private final Thread owner = Thread.currentThread();
    private final CoreConfig config;
    private final LongSupplier clock;
    private final Consumer<RuntimeException> onFailure;
    private final Map<String, ModuleQueue> queues = new HashMap<>();
    private final ArrayDeque<String> ready = new ArrayDeque<>();
    private int pending;
    private long accepted, rejected, executed, failed, canceled, lastTickNanos;
    private boolean ticking;

    public TickScheduler(CoreConfig config, Consumer<RuntimeException> onFailure) {
        this(config, System::nanoTime, onFailure);
    }

    TickScheduler(CoreConfig config, LongSupplier clock, Consumer<RuntimeException> onFailure) {
        this.config = Objects.requireNonNull(config);
        this.clock = Objects.requireNonNull(clock);
        this.onFailure = Objects.requireNonNull(onFailure);
    }

    /** Returns false on backpressure; the caller owns any retry policy. */
    public boolean submit(String module, Runnable task) {
        return submit(module, Priority.NORMAL, () -> true, task);
    }

    /**
     * The validity guard runs on the owner immediately before execution. Use it
     * to check revisions, loaded chunks and identity; false discards stale work.
     * Urgency is local to a module and cannot bypass inter-module fairness.
     */
    public boolean submit(String module, Priority priority, BooleanSupplier valid, Runnable task) {
        assertOwner();
        validateModule(module);
        Objects.requireNonNull(priority);
        Objects.requireNonNull(valid);
        Objects.requireNonNull(task);
        ModuleQueue queue = queues.get(module);
        if (pending >= config.queueCapacity()
                || (queue != null && queue.size() >= config.perModuleCapacity())
                || (queue == null && queues.size() >= MAX_TRACKED_MODULES)) {
            rejected++;
            if (queue != null) queue.rejected++;
            return false;
        }
        if (queue == null) {
            queue = new ModuleQueue();
            queues.put(module, queue);
        }
        if (queue.size() == 0) ready.addLast(module);
        (priority == Priority.URGENT ? queue.urgent : queue.normal).addLast(new Work(valid, task));
        pending++;
        accepted++;
        queue.accepted++;
        return true;
    }

    /** Runs at most the configured number of dequeues, including stale work. */
    public void runTick() {
        assertOwner();
        if (ticking) throw new IllegalStateException("Recursive tick");
        ticking = true;
        long start = clock.getAsLong();
        int ran = 0;
        try {
            while (!ready.isEmpty() && ran < config.maxTasksPerTick()
                    && clock.getAsLong() - start < config.budgetNanos()) {
                String module = ready.removeFirst();
                ModuleQueue queue = queues.get(module);
                Work work = queue.take();
                pending--;
                if (queue.size() != 0) ready.addLast(module);
                ran++;
                long workStart = clock.getAsLong();
                try {
                    // A throwing guard is a failed attempt, not a stale result.
                    executed++;
                    queue.executed++;
                    boolean valid = work.valid().getAsBoolean();
                    if (!valid) {
                        executed--;
                        queue.executed--;
                        canceled++;
                        queue.canceled++;
                    } else {
                        work.task().run();
                    }
                } catch (RuntimeException exception) {
                    failed++;
                    queue.failed++;
                    try { onFailure.accept(exception); }
                    catch (RuntimeException ignored) { /* isolate diagnostics failure */ }
                } finally {
                    long duration = Math.max(0, clock.getAsLong() - workStart);
                    queue.totalNanos += Math.min(Long.MAX_VALUE - queue.totalNanos, duration);
                    queue.maxNanos = Math.max(queue.maxNanos, duration);
                }
            }
        } finally {
            lastTickNanos = Math.max(0, clock.getAsLong() - start);
            ticking = false;
        }
    }

    public Metrics metrics() {
        assertOwner();
        return new Metrics(pending, accepted, rejected, executed, failed, canceled, lastTickNanos);
    }

    /** Immutable snapshots; bounded to MAX_TRACKED_MODULES per world session. */
    public Map<String, ModuleMetrics> moduleMetrics() {
        assertOwner();
        Map<String, ModuleMetrics> snapshot = new HashMap<>();
        queues.forEach((name, queue) -> snapshot.put(name, queue.snapshot()));
        return Map.copyOf(snapshot);
    }

    /** Cancels all pending work for one module; does not interrupt running work. */
    public int cancelModule(String module) {
        assertOwner();
        validateModule(module);
        ModuleQueue queue = queues.get(module);
        if (queue == null) return 0;
        int count = queue.size();
        ready.remove(module);
        pending -= count;
        canceled += count;
        queue.canceled += count;
        queue.normal.clear();
        queue.urgent.clear();
        queue.urgentRun = 0;
        return count;
    }

    public void clear() {
        assertOwner();
        // Keep bounded counters available after cancellation.
        for (String module : queues.keySet()) cancelModule(module);
    }

    private static void validateModule(String module) {
        if (module == null || !module.matches("[a-z][a-z0-9_]{0,63}"))
            throw new IllegalArgumentException("Invalid module ID");
    }

    private void assertOwner() {
        if (Thread.currentThread() != owner)
            throw new IllegalStateException("Scheduler may only be accessed on its owning server thread");
    }
}
