package io.github.codingjona.jonacraft.terra;

import io.github.codingjona.jonacraft.core.ScopedSeed;

/**
 * Pure coordinate sampler for one experimental mountain-valley region.
 * Not a Minecraft chunk generator or world preset. No I/O, caches or world access.
 * The coordinate-defined river backbone is the fallback from the Terra design.
 */
public final class TerrainPreview {
    public static final int GENERATION_VERSION = 1;
    public static final int MIN_SURFACE = 48;
    public static final int MAX_SURFACE = 244;
    public static final int WATER_LEVEL = 63;
    public record Sample(int surface, double riverCenter, double riverWidth, boolean inChannel,
                         double temperature, double moisture) {}

    private final long ridgeSeed, detailSeed, riverSeed, widthSeed, temperatureSeed, moistureSeed;
    public TerrainPreview(long worldSeed) {
        ridgeSeed = ScopedSeed.derive(worldSeed, "terra:ridge", GENERATION_VERSION);
        detailSeed = ScopedSeed.derive(worldSeed, "terra:detail", GENERATION_VERSION);
        riverSeed = ScopedSeed.derive(worldSeed, "terra:river", GENERATION_VERSION);
        widthSeed = ScopedSeed.derive(worldSeed, "terra:width", GENERATION_VERSION);
        temperatureSeed = ScopedSeed.derive(worldSeed, "terra:temperature", GENERATION_VERSION);
        moistureSeed = ScopedSeed.derive(worldSeed, "terra:moisture", GENERATION_VERSION);
    }

    /** The same backbone and width are shared by all columns at a given z. */
    public double riverCenter(int z) {
        return 112 * noise(riverSeed, 0, z, 512) + 32 * noise(riverSeed, 0, z, 128);
    }
    public double riverWidth(int z) {
        return 27.5 + 12.5 * noise(widthSeed, 0, z, 512);
    }

    public Sample sample(int x, int z) {
        double center = riverCenter(z);
        double width = riverWidth(z);
        double distance = Math.abs(x - center);
        double bankDistance = distance - width / 2;
        boolean channel = bankDistance <= 0;
        double height;
        if (channel) {
            double fromCenter = distance / (width / 2);
            height = 55 + 7 * smooth(fromCenter);
        } else {
            // Adjacent banks blend continuously into a broad navigable valley.
            double bank = smooth(bankDistance / 28);
            double highland = smooth(bankDistance / 330);
            double ridge = 1 - Math.abs(noise(ridgeSeed, x, z, 512));
            double detail = noise(detailSeed, x, z, 64);
            height = 62 + bank * (10 + 3 * detail)
                    + highland * (40 + 111 * ridge + 8 * detail);
        }
        int surface = (int) Math.round(clamp(height, MIN_SURFACE, MAX_SURFACE));
        double temperature = clamp(0.65 + 0.26 * noise(temperatureSeed, x, z, 1024)
                - Math.max(0, surface - 70) / 400.0, 0, 1);
        double moisture = clamp(0.55 + 0.28 * noise(moistureSeed, x, z, 512)
                + 0.20 * (1 - smooth(Math.max(0, bankDistance) / 130)), 0, 1);
        return new Sample(surface, center, width, channel, temperature, moisture);
    }

    private static double noise(long seed, int x, int z, int scale) {
        long gx = Math.floorDiv(x, scale), gz = Math.floorDiv(z, scale);
        double tx = smooth(Math.floorMod(x, scale) / (double) scale);
        double tz = smooth(Math.floorMod(z, scale) / (double) scale);
        double a = lerp(lattice(seed, gx, gz), lattice(seed, gx + 1, gz), tx);
        double b = lerp(lattice(seed, gx, gz + 1), lattice(seed, gx + 1, gz + 1), tx);
        return lerp(a, b, tz);
    }

    private static double lattice(long seed, long x, long z) {
        long mixed = mix(seed ^ mix(x) ^ Long.rotateLeft(mix(z), 29));
        return ((mixed >>> 11) * 0x1.0p-53) * 2 - 1;
    }
    private static long mix(long z) {
        z = (z ^ (z >>> 30)) * 0xbf58476d1ce4e5b9L;
        z = (z ^ (z >>> 27)) * 0x94d049bb133111ebL;
        return z ^ (z >>> 31);
    }
    private static double clamp(double value, double lower, double upper) {
        return Math.max(lower, Math.min(upper, value));
    }
    private static double smooth(double value) {
        double t = clamp(value, 0, 1);
        return t * t * (3 - 2 * t);
    }
    private static double lerp(double a, double b, double t) {
        return a + (b - a) * t;
    }
}
