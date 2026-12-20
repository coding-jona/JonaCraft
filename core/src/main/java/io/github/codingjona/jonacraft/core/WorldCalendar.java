package io.github.codingjona.jonacraft.core;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.Objects;
import java.util.Optional;

/**
 * Version 1 of the shared calendar. The world's persisted simulation clock is the
 * source of elapsed time (not time-of-day, wall time or client time).
 * The epoch and season length are fixed for a save. No per-tick disk writes.
 */
public final class WorldCalendar {
    public static final int SCHEMA = 1;
    public static final int DEFAULT_DAYS_PER_SEASON = 24;
    public static final long TICKS_PER_DAY = 24_000L;
    public static final CapabilityRegistry.Key<View> CAPABILITY =
            new CapabilityRegistry.Key<>("jonacraft_core:calendar", 1, View.class);

    @FunctionalInterface
    public interface View {
        Optional<Snapshot> snapshot();
    }

    public enum Season { SPRING, SUMMER, AUTUMN, WINTER }

    /** Day is zero-based; revision increases once per season boundary. */
    public record Snapshot(Season season, int day, int daysPerSeason,
                           double progress, long revision, long elapsedTicks) {}

    private final long epoch;
    private final int daysPerSeason;

    private WorldCalendar(long epoch, int daysPerSeason) {
        if (epoch < 0 || daysPerSeason < 1 || daysPerSeason > 365)
            throw new IllegalArgumentException("Invalid calendar epoch or season length");
        this.epoch = epoch;
        this.daysPerSeason = daysPerSeason;
    }

    /** Opens the existing epoch, or creates one once. Never rewrites invalid data. */
    public static WorldCalendar open(VersionedStateStore store, long worldGameTime) throws IOException {
        Objects.requireNonNull(store);
        if (worldGameTime < 0) throw new IOException("Negative world simulation time");
        var saved = store.read("core", "calendar");
        if (saved.isEmpty()) {
            WorldCalendar calendar = new WorldCalendar(worldGameTime, DEFAULT_DAYS_PER_SEASON);
            store.write("core", "calendar", calendar.encode());
            return calendar;
        }
        var payload = saved.orElseThrow();
        byte[] bytes = payload.bytes();
        if (payload.schema() != SCHEMA || bytes.length != Long.BYTES + Integer.BYTES)
            throw new IOException("Unsupported calendar schema or payload length");
        ByteBuffer data = ByteBuffer.wrap(bytes);
        try {
            WorldCalendar calendar = new WorldCalendar(data.getLong(), data.getInt());
            if (worldGameTime < calendar.epoch)
                throw new IOException("World simulation time precedes calendar epoch");
            return calendar;
        } catch (IllegalArgumentException ex) {
            throw new IOException("Invalid calendar state", ex);
        }
    }

    private VersionedStateStore.Payload encode() {
        return new VersionedStateStore.Payload(SCHEMA,
                ByteBuffer.allocate(Long.BYTES + Integer.BYTES).putLong(epoch).putInt(daysPerSeason).array());
    }

    public Snapshot snapshot(long worldGameTime) {
        if (worldGameTime < epoch) throw new IllegalArgumentException("Simulation time precedes epoch");
        long elapsed = worldGameTime - epoch;
        long seasonTicks = daysPerSeason * TICKS_PER_DAY;
        long revision = elapsed / seasonTicks;
        long within = elapsed % seasonTicks;
        return new Snapshot(Season.values()[(int) (revision % 4)], (int) (within / TICKS_PER_DAY),
                daysPerSeason, within / (double) seasonTicks, revision, elapsed);
    }
}
