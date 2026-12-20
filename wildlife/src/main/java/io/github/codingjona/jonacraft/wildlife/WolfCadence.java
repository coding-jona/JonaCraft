package io.github.codingjona.jonacraft.wildlife;

import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Pure adapter policy for loaded wolves. No world scans, threads, chunk tickets or pathfinding.
 * The future adapter supplies nearest eligible player distance and uses Core for fair scheduling.
 */
public final class WolfCadence {
    public static final int HYSTERESIS_BLOCKS = 2;
    public static final int MAX_PATHS_PER_TICK = 8;
    private WolfCadence() {}

    public enum Tier {
        ACTIVE(16, 8), NEAR(48, 16), FAR(96, 40), SUMMARY(Integer.MAX_VALUE, 0);
        private final int radius, interval;
        Tier(int radius, int interval) { this.radius = radius; this.interval = interval; }
        public int interval() { return interval; }
    }

    private static final Tier[] TIERS = Tier.values();

    /** Positive infinity means no eligible player. Unloaded always means summary. */
    public static Tier classify(Tier previous, boolean loaded, double distanceSquared) {
        Objects.requireNonNull(previous);
        if (Double.isNaN(distanceSquared) || distanceSquared < 0)
            throw new IllegalArgumentException("Invalid squared distance");
        if (!loaded || distanceSquared == Double.POSITIVE_INFINITY) return Tier.SUMMARY;
        Tier nominal = Tier.SUMMARY;
        for (Tier tier : TIERS) {
            if (tier != Tier.SUMMARY && distanceSquared <= square(tier.radius)) {
                nominal = tier;
                break;
            }
        }
        // Move through multiple tiers immediately if necessary, but don't flap at boundaries.
        if (nominal.ordinal() > previous.ordinal()
                && distanceSquared <= square(previous.radius + HYSTERESIS_BLOCKS)) return previous;
        if (nominal.ordinal() < previous.ordinal()) {
            // If moving inward but not yet beyond a candidate's entry threshold, select
            // the next outward tier that actually has been reached (rather than sticking at SUMMARY).
            for (Tier candidate : TIERS) {
                if (candidate.ordinal() < previous.ordinal() && candidate != Tier.SUMMARY
                        && distanceSquared <= square(candidate.radius - HYSTERESIS_BLOCKS)) return candidate;
            }
            return previous;
        }
        return nominal;
    }

    /** Stable per-UUID offset; no shared random or dependence on entity iteration order. */
    public static int phase(UUID identity, Tier tier) {
        Objects.requireNonNull(identity); Objects.requireNonNull(tier);
        if (tier == Tier.SUMMARY) throw new IllegalArgumentException("No precise summary cadence");
        long hash = identity.getMostSignificantBits() ^ Long.rotateLeft(identity.getLeastSignificantBits(), 31);
        hash = (hash ^ (hash >>> 30)) * 0xbf58476d1ce4e5b9L;
        hash = (hash ^ (hash >>> 27)) * 0x94d049bb133111ebL;
        hash ^= hash >>> 31;
        return Math.floorMod(hash, tier.interval);
    }

    /** The adapter records lastDecisionTick after actual execution; no duplicate or offline catch-up. */
    public static boolean ordinaryDue(Tier tier, UUID identity, long tick, long lastDecisionTick) {
        Objects.requireNonNull(tier); Objects.requireNonNull(identity);
        if (tick < 0 || lastDecisionTick < -1 || lastDecisionTick > tick)
            throw new IllegalArgumentException("Invalid decision timeline");
        return tier != Tier.SUMMARY && lastDecisionTick != tick && tick % tier.interval == phase(identity, tier);
    }

    private static double square(int blocks) { return (double) blocks * blocks; }

    /** Session-local admission accounting; Core scheduling remains responsible for fair request order. */
    public record PathQuota(long tick, Set<UUID> claimed) {
        public PathQuota {
            Objects.requireNonNull(claimed);
            if (tick < -1 || claimed.size() > MAX_PATHS_PER_TICK || (tick == -1 && !claimed.isEmpty()))
                throw new IllegalArgumentException("Invalid path quota");
            claimed = Set.copyOf(claimed);
        }
        public static PathQuota empty() { return new PathQuota(-1, Set.of()); }
        public int used() { return claimed.size(); }
    }

    public record Claim(PathQuota quota, boolean admitted) {}

    /** One claim per animal per tick, including emergency paths; rejection does not trigger a retry loop. */
    public static Claim claim(PathQuota quota, UUID identity, Tier tier, long tick) {
        Objects.requireNonNull(quota); Objects.requireNonNull(identity); Objects.requireNonNull(tier);
        if (tick < 0 || tick < quota.tick) throw new IllegalArgumentException("Path quota time moved backwards");
        PathQuota current = tick == quota.tick ? quota : new PathQuota(tick, Set.of());
        if (tier == Tier.SUMMARY || current.used() >= MAX_PATHS_PER_TICK || current.claimed.contains(identity))
            return new Claim(current, false);
        var next = new HashSet<>(current.claimed);
        next.add(identity);
        return new Claim(new PathQuota(tick, next), true);
    }
}
