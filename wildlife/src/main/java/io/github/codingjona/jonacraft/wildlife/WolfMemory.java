package io.github.codingjona.jonacraft.wildlife;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Bounded, immutable memories. A location is a hint, never permission to load or mutate a chunk. */
public final class WolfMemory {
    public static final int MAX_LOCATIONS = 32;
    public static final int MAX_PLAYERS = 16;
    public static final int MAX_DIMENSION_LENGTH = 128;

    private WolfMemory() {}

    public enum Kind { FOOD, WATER, THREAT, PLAYER }

    public record Location(String dimension, int x, int y, int z) {
        public Location {
            Objects.requireNonNull(dimension);
            if (dimension.length() > MAX_DIMENSION_LENGTH || !dimension.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) {
                throw new IllegalArgumentException("invalid dimension identifier");
            }
        }
    }

    /** Player associations deliberately contain no position. Trust is distinct from vanilla taming/ownership. */
    public record Key(Kind kind, Location location, UUID player) {
        public Key {
            Objects.requireNonNull(kind);
            if (kind == Kind.PLAYER ? location != null || player == null : location == null || player != null) {
                throw new IllegalArgumentException("invalid memory target");
            }
        }
    }

    public record Entry(Key key, long observedAt, int confidence, int trust) {
        public Entry {
            Objects.requireNonNull(key);
            if (observedAt < 0 || confidence < 1 || confidence > 1_000 || trust < -1_000 || trust > 1_000
                || (key.kind != Kind.PLAYER && trust != 0)) throw new IllegalArgumentException("invalid memory");
        }
        /** One confidence unit per minute of game simulation for locations, per day for player associations. */
        public int confidenceAt(long tick) {
            if (tick < observedAt) throw new IllegalArgumentException("memory is from the future");
            long period = key.kind == Kind.PLAYER ? 24_000 : 1_200;
            return (int) Math.max(0, confidence - (tick - observedAt) / period);
        }
    }

    public record Book(List<Entry> entries) {
        public Book {
            Objects.requireNonNull(entries);
            if (entries.size() > MAX_LOCATIONS + MAX_PLAYERS) throw new IllegalArgumentException("memory cap exceeded");
            entries = List.copyOf(entries);
            HashSet<Key> keys = new HashSet<>();
            int players = 0;
            for (Entry entry : entries) {
                if (!keys.add(entry.key)) throw new IllegalArgumentException("duplicate memory");
                if (entry.key.kind == Kind.PLAYER) players++;
            }
            if (players > MAX_PLAYERS || entries.size() - players > MAX_LOCATIONS) {
                throw new IllegalArgumentException("memory category cap exceeded");
            }
        }

        public static Book empty() { return new Book(List.of()); }

        public Book prune(long now) {
            if (now < 0) throw new IllegalArgumentException("negative time");
            return new Book(entries.stream().filter(entry -> entry.confidenceAt(now) > 0).toList());
        }

        /** Older asynchronous observations may not overwrite newer records. Expired hints are ignored. */
        public Book remember(Entry incoming, long now) {
            Objects.requireNonNull(incoming);
            Book current = prune(now);
            if (incoming.confidenceAt(now) == 0) return current;
            List<Entry> result = new ArrayList<>(current.entries);
            for (int i = 0; i < result.size(); i++) {
                Entry entry = result.get(i);
                if (entry.key.equals(incoming.key)) {
                    if (entry.observedAt <= incoming.observedAt) result.set(i, incoming);
                    return new Book(result);
                }
            }
            boolean player = incoming.key.kind == Kind.PLAYER;
            int cap = player ? MAX_PLAYERS : MAX_LOCATIONS;
            long count = result.stream().filter(entry -> (entry.key.kind == Kind.PLAYER) == player).count();
            result.add(incoming);
            if (count >= cap) {
                // Weakest then oldest first. Stable key tie-break makes equal-confidence eviction reproducible.
                Comparator<Entry> rank = Comparator.comparingInt((Entry entry) -> entry.confidenceAt(now))
                    .thenComparingLong(Entry::observedAt)
                    .thenComparing(entry -> entry.key.toString());
                Entry remove = result.stream()
                    .filter(entry -> (entry.key.kind == Kind.PLAYER) == player)
                    .min(rank).orElseThrow();
                result.remove(remove);
            }
            return new Book(result);
        }

        /** Only authoritative feeding or injury events; mere proximity must not call this method. */
        public Book interacted(UUID player, boolean positive, long now) {
            Book current = prune(now);
            Key key = new Key(Kind.PLAYER, null, player);
            Entry old = current.entries.stream().filter(entry -> entry.key.equals(key)).findFirst().orElse(null);
            if (old != null && positive && now - old.observedAt < 40) return current;
            int trust = old == null ? 0 : old.trust;
            int delta = positive ? Math.max(1, (1000 - trust) / 20) : -100;
            trust = Math.max(-1000, Math.min(1000, trust + delta));
            return current.remember(new Entry(key, now, 1000, trust), now);
        }

        public List<Entry> locations(Kind kind, String dimension, long now) {
            Objects.requireNonNull(kind); Objects.requireNonNull(dimension);
            if (kind == Kind.PLAYER) throw new IllegalArgumentException("not a location kind");
            return prune(now).entries.stream()
                .filter(entry -> entry.key.kind == kind && entry.key.location.dimension.equals(dimension))
                .sorted(Comparator.comparingInt((Entry entry) -> entry.confidenceAt(now)).reversed()
                    .thenComparing(Comparator.comparingLong(Entry::observedAt).reversed())
                    .thenComparing(entry -> entry.key.toString()))
                .toList();
        }
    }
}
