package io.github.codingjona.jonacraft.core;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

public final class CoreSelfTest {
    private static int checks;
    public static void main(String[] args) throws Exception {
        config();
        fairnessAndBackpressure();
        failureAndCancellation();
        timeBudget();
        prioritiesAndStaleness();
        moduleLimit();
        owningThread();
        capabilities();
        persistence();
        System.out.println("CoreSelfTest passed: " + checks + " checks");
    }

    private static void config() throws Exception {
        Properties p = new Properties();
        equal(CoreConfig.defaults(), CoreConfig.parse(p));
        p.setProperty("queueCapacity", "oops");
        throwsType(IllegalArgumentException.class, () -> CoreConfig.parse(p));
        p.setProperty("queueCapacity", "1");
        throwsType(IllegalArgumentException.class, () -> CoreConfig.parse(p));
        Path dir = Files.createTempDirectory("jc-core-test");
        Path file = dir.resolve("core.properties");
        try {
            equal(CoreConfig.defaults(), CoreConfig.load(file));
            equal(CoreConfig.defaults(), CoreConfig.load(file));
            Files.writeString(file, "schemaVersion=99\n");
            throwsType(IllegalArgumentException.class, () -> CoreConfig.load(file));
            equal("schemaVersion=99\n", Files.readString(file));
        } finally {
            Files.deleteIfExists(file); Files.deleteIfExists(dir);
        }
    }

    private static void fairnessAndBackpressure() {
        TickScheduler s = new TickScheduler(new CoreConfig(1, 4, 2, 2, 1_000_000), () -> 0L, e -> {});
        List<String> order = new ArrayList<>();
        check(s.submit("a", () -> order.add("a1")));
        check(s.submit("a", () -> order.add("a2")));
        check(!s.submit("a", () -> {}));
        check(s.submit("b", () -> order.add("b1")));
        check(s.submit("b", () -> order.add("b2")));
        check(!s.submit("c", () -> {}));
        s.runTick();
        equal(List.of("a1", "b1"), order);
        equal(2, s.metrics().pending());
        s.runTick();
        equal(List.of("a1", "b1", "a2", "b2"), order);
        equal(0, s.metrics().pending());
        equal(2L, s.metrics().rejected());
        throwsType(IllegalArgumentException.class, () -> s.submit("BAD", () -> {}));
    }

    private static void failureAndCancellation() {
        List<RuntimeException> errors = new ArrayList<>();
        TickScheduler s = new TickScheduler(CoreConfig.defaults(), () -> 0L, errors::add);
        check(s.submit("a", () -> { throw new IllegalStateException("expected"); }));
        check(s.submit("a", () -> s.submit("b", () -> {})));
        s.runTick();
        equal(1, errors.size()); equal(1L, s.metrics().failed());
        equal(3L, s.metrics().executed());
        check(s.submit("a", () -> {}));
        s.clear();
        equal(1L, s.metrics().canceled()); equal(0, s.metrics().pending());
    }

    private static void timeBudget() {
        AtomicLong clock = new AtomicLong();
        TickScheduler s = new TickScheduler(new CoreConfig(1, 8, 8, 8, 100_000), clock::get, e -> {});
        check(s.submit("a", () -> clock.addAndGet(100_000)));
        check(s.submit("a", () -> {}));
        s.runTick();
        equal(1, s.metrics().pending());
        s.runTick();
        equal(0, s.metrics().pending());
    }

    private static void prioritiesAndStaleness() {
        AtomicLong clock = new AtomicLong();
        List<String> order = new ArrayList<>();
        List<RuntimeException> errors = new ArrayList<>();
        TickScheduler s = new TickScheduler(new CoreConfig(1, 16, 8, 16, 100_000), clock::get, errors::add);
        check(s.submit("a", () -> order.add("normal")));
        for (int i = 0; i < 4; i++) {
            int n = i;
            check(s.submit("a", TickScheduler.Priority.URGENT, () -> true,
                    () -> { order.add("urgent" + n); clock.addAndGet(10); }));
        }
        check(s.submit("b", () -> order.add("b")));
        check(s.submit("b", TickScheduler.Priority.NORMAL, () -> false,
                () -> { throw new AssertionError("stale work ran"); }));
        check(s.submit("b", TickScheduler.Priority.NORMAL,
                () -> { throw new IllegalStateException("guard"); }, () -> {}));
        s.runTick();
        equal(List.of("urgent0", "b", "urgent1", "urgent2", "normal", "urgent3"), order);
        equal(7L, s.metrics().executed());
        equal(1L, s.metrics().canceled());
        equal(1L, s.metrics().failed());
        equal(1, errors.size());
        var a = s.moduleMetrics().get("a");
        equal(5L, a.executed()); equal(40L, a.totalNanos()); equal(10L, a.maxNanos());
        equal(1L, s.moduleMetrics().get("b").canceled());
        check(s.submit("a", () -> {})); check(s.submit("b", () -> order.add("after")));
        equal(1, s.cancelModule("a")); equal(0, s.cancelModule("a"));
        s.runTick();
        equal("after", order.getLast());
        equal(0, s.metrics().pending());
        equal(s.metrics().accepted(), s.metrics().executed() + s.metrics().canceled());
        equal(5L, a.executed()); // immutable historical snapshot
        throwsType(UnsupportedOperationException.class, () -> s.moduleMetrics().clear());
    }

    private static void moduleLimit() {
        TickScheduler s = new TickScheduler(CoreConfig.defaults(), () -> 0L, e -> {});
        for (int i = 0; i < TickScheduler.MAX_TRACKED_MODULES; i++) {
            check(s.submit("m" + i, () -> {}));
        }
        s.clear();
        equal(TickScheduler.MAX_TRACKED_MODULES, s.moduleMetrics().size());
        check(!s.submit("overflow", () -> {}));
        check(s.submit("m0", () -> {}));
        s.runTick();
        equal(1L, s.metrics().executed());
    }

    private static void owningThread() throws InterruptedException {
        TickScheduler s = new TickScheduler(CoreConfig.defaults(), e -> {});
        AtomicReference<Throwable> error = new AtomicReference<>();
        Thread thread = new Thread(() -> {
            try { s.submit("a", () -> {}); } catch (Throwable t) { error.set(t); }
        });
        thread.start(); thread.join();
        check(error.get() instanceof IllegalStateException);
    }

    private static void capabilities() {
        CapabilityRegistry r = new CapabilityRegistry();
        var key = new CapabilityRegistry.Key<>("test:service", 1, String.class);
        check(r.find(key).isEmpty());
        r.register(key, "hello");
        equal("hello", r.find(key).orElseThrow());
        check(r.find(new CapabilityRegistry.Key<>("test:service", 2, String.class)).isEmpty());
        throwsType(IllegalStateException.class, () -> r.register(key, "duplicate"));
        throwsType(IllegalArgumentException.class, () -> r.find(new CapabilityRegistry.Key<>("test:service", 1, Integer.class)));
        r.freeze();
        throwsType(IllegalStateException.class, () -> r.register(new CapabilityRegistry.Key<>("test:other", 1, String.class), "late"));
    }

    private static void persistence() throws Exception {
        Path dir = Files.createTempDirectory("jc-state-test");
        try {
            VersionedStateStore store = new VersionedStateStore(dir, 32);
            check(store.read("wildlife", "memory").isEmpty());
            byte[] original = {1, 2, 3};
            VersionedStateStore.Payload payload = new VersionedStateStore.Payload(1, original);
            original[0] = 9;
            byte[] returned = payload.bytes(); returned[1] = 9;
            store.write("wildlife", "memory", payload);
            var first = store.read("wildlife", "memory").orElseThrow();
            equal(1, first.schema());
            check(java.util.Arrays.equals(new byte[]{1, 2, 3}, first.bytes()));
            store.write("wildlife", "memory", new VersionedStateStore.Payload(2, new byte[]{4}));
            var second = store.read("wildlife", "memory").orElseThrow();
            equal(2, second.schema());
            check(java.util.Arrays.equals(new byte[]{4}, second.bytes()));
            throwsType(IllegalArgumentException.class, () -> store.write("wildlife", "memory",
                    new VersionedStateStore.Payload(2, new byte[33])));
            equal(2, store.read("wildlife", "memory").orElseThrow().schema());
            throwsType(IllegalArgumentException.class, () -> store.read("..", "memory"));
            Path saved = dir.resolve("wildlife").resolve("memory.jcs");
            byte[] corrupted = Files.readAllBytes(saved);
            corrupted[16] ^= 1;
            Files.write(saved, corrupted);
            throwsType(java.io.IOException.class, () -> store.read("wildlife", "memory"));
            try (var stream = Files.list(saved.getParent())) {
                equal(1L, stream.count());
            }
        } finally {
            try (var stream = Files.walk(dir)) {
                for (Path path : stream.sorted(java.util.Comparator.reverseOrder()).toList())
                    Files.deleteIfExists(path);
            }
        }
    }

    private static void check(boolean value) {
        if (!value) throw new AssertionError("check failed");
        checks++;
    }

    private static void equal(Object expected, Object actual) {
        if (!java.util.Objects.equals(expected, actual))
            throw new AssertionError("Expected " + expected + ", got " + actual);
        checks++;
    }

    @FunctionalInterface interface Throwing { void run() throws Exception; }
    private static void throwsType(Class<? extends Throwable> expected, Throwing body) {
        try {
            body.run();
        } catch (Throwable failure) {
            if (!expected.isInstance(failure)) throw new AssertionError("Unexpected exception", failure);
            checks++;
            return;
        }
        throw new AssertionError("Expected " + expected.getName());
    }
}

