package io.github.codingjona.jonacraft.core;

import java.nio.charset.StandardCharsets;
import java.util.Objects;

/** Stable, deterministic non-cryptographic seeds for named channels and coordinates. */
public final class ScopedSeed {
    private ScopedSeed() {}

    /**
     * Version 1 of the mixing format. Keep it stable for existing world generation.
     * Channel names and the order/number of coordinates are part of the domain.
     * Include generation version as a coordinate or use a versioned channel.
     */
    public static long derive(long worldSeed, String channel, long... coordinates) {
        Objects.requireNonNull(channel);
        Objects.requireNonNull(coordinates);
        if (!channel.matches("[a-z][a-z0-9_:./-]{0,127}") || coordinates.length > 16)
            throw new IllegalArgumentException("Invalid seed scope");
        long value = mix(worldSeed ^ 0x4a6f6e6143726166L);
        byte[] name = channel.getBytes(StandardCharsets.US_ASCII);
        value = mix(value ^ name.length);
        for (byte b : name) value = mix(value ^ Byte.toUnsignedInt(b));
        value = mix(value ^ coordinates.length);
        for (long coordinate : coordinates) value = mix(value ^ coordinate);
        return value;
    }

    private static long mix(long z) {
        z = (z ^ (z >>> 30)) * 0xbf58476d1ce4e5b9L;
        z = (z ^ (z >>> 27)) * 0x94d049bb133111ebL;
        return z ^ (z >>> 31);
    }
}
