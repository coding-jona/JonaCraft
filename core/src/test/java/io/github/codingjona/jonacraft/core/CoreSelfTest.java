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
        owningThread();
        capabilities();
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
