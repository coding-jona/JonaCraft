package io.github.codingjona.jonacraft.atmosphere;

import java.util.ArrayDeque;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** Bounded, client-thread-only ownership of transient particles; no game classes or world references. */
public final class SplashBudget<T> {
    public static final int MAX_LIFETIME = 12;
    public enum Profile {
        OFF(0,0,0), PERFORMANCE(4,32,12), BALANCED(8,64,24), ULTRA(16,128,40);
        public final int candidates, cap, radius;
        Profile(int candidates, int cap, int radius) {
            this.candidates = candidates; this.cap = cap; this.radius = radius;
        }
    }
    private record Entry<T>(T particle, long expiry) {}
    private final ArrayDeque<Entry<T>> active = new ArrayDeque<>();
    private final Consumer<T> remove;
    private Profile profile = Profile.OFF;
    private long tick;
    private int remaining;

    public SplashBudget(Consumer<T> remove) { this.remove = Objects.requireNonNull(remove); }
    public Profile profile() { return profile; }
    public int active() { return active.size(); }

    public void profile(Profile next) {
        profile = Objects.requireNonNull(next);
        remaining = 0;
        while (active.size() > next.cap) remove.accept(active.removeFirst().particle());
    }

    /** Advance at most once per actual, unpaused client tick. No wall-clock catch-up. */
    public void beginTick(Predicate<T> alive) {
        tick++;
        for (var it = active.iterator(); it.hasNext();) {
            var entry = it.next();
            if (!alive.test(entry.particle()) || entry.expiry() <= tick) {
                remove.accept(entry.particle());
                it.remove();
            }
        }
        remaining = profile.candidates;
    }

    /** Count every attempted sample, including unloaded/invalid candidates. */
    public boolean candidate() {
        if (remaining <= 0 || !hasRoom()) return false;
        remaining--;
        return true;
    }

    public boolean hasRoom() { return active.size() < profile.cap; }
    public boolean track(T particle) {
        Objects.requireNonNull(particle);
        if (!hasRoom()) return false;
        active.addLast(new Entry<>(particle, tick + MAX_LIFETIME + 1));
        return true;
    }

    public void clear() {
        while (!active.isEmpty()) remove.accept(active.removeFirst().particle());
        remaining = 0;
    }
}
