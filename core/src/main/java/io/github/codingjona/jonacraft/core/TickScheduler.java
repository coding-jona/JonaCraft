package io.github.codingjona.jonacraft.core;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

/**
 * Bounded, round-robin scheduler owned by the integrated server thread.
 * Tasks must be short and cooperative; elapsed time cannot preempt a running task.
 * No world references are captured by the scheduler itself.
 */
public final class TickScheduler {
    public record Metrics(int pending, long accepted, long rejected, long executed,
                          long failed, long canceled, long lastTickNanos) {}

    private final Thread owner = Thread.currentThread();
    private final CoreConfig config;
    private final LongSupplier clock;
    private final Consumer<RuntimeException> onFailure;
    private final Map<String, ArrayDeque<Runnable>> queues = new HashMap<>();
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
        assertOwner();
        Objects.requireNonNull(module);
        Objects.requireNonNull(task);
        if (!module.matches("[a-z][a-z0-9_]{0,63}")) {
            throw new IllegalArgumentException("Invalid module ID");
        }
        ArrayDeque<Runnable> queue = queues.get(module);
        if (pending >= config.queueCapacity()
                || (queue != null && queue.size() >= config.perModuleCapacity())) {
            rejected++;
            return false;
        }
        if (queue == null) {
            queue = new ArrayDeque<>();
            queues.put(module, queue);
            ready.addLast(module);
        }
        queue.addLast(task);
        pending++;
        accepted++;
        return true;
    }

    /** Runs at most the configured number of short tasks and observes elapsed time. */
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
                ArrayDeque<Runnable> queue = queues.get(module);
                Runnable task = queue.removeFirst();
                pending--;
                if (queue.isEmpty()) queues.remove(module);
                else ready.addLast(module);
                ran++;
                executed++;
                try {
                    task.run();
                } catch (RuntimeException exception) {
                    failed++;
                    try { onFailure.accept(exception); }
                    catch (RuntimeException ignored) { /* isolate diagnostics failure */ }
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

    public void clear() {
        assertOwner();
        canceled += pending;
        queues.clear();
        ready.clear();
        pending = 0;
    }

    private void assertOwner() {
        if (Thread.currentThread() != owner)
            throw new IllegalStateException("Scheduler may only be accessed on its owning server thread");
    }
}
