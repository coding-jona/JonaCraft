package io.github.codingjona.jonacraft.terra;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;

/** Original repeatable 32x32 forest material studies. No game assets are read. */
public final class ForestTextures {
    public static final int SIZE = 32;
    public enum Material { BARK, FOLIAGE, GROUND }
    private ForestTextures() {}

    public static BufferedImage render(Material material) {
        BufferedImage image = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < SIZE; y++)
            for (int x = 0; x < SIZE; x++) image.setRGB(x, y, color(material, x, y));
        return image;
    }

    /** Coordinates wrap exactly, including negative values. */
    public static int color(Material material, int x, int y) {
        x = Math.floorMod(x, SIZE);
        y = Math.floorMod(y, SIZE);
        double grain = noise(x, y, 16, 16, 709);
        double fleck = noise(x, y, 32, 32, 1107);
        double coarse = noise(x, y, 4, 4, 191);
        return switch (material) {
            case BARK -> {
                double wander = noise(x, y, 4, 4, 901) * 0.9;
                double groove = noise(x + wander, y, 16, 2, 19);
                double shade = groove * 0.57 + coarse * 0.24 + grain * .12 + fleck * .07;
                yield ramp(shade, 0x37291f, 0x77513b, 0xae8159);
            }
            case FOLIAGE -> {
                double leaves = noise(x, y, 8, 8, 128);
                double shade = leaves * 0.48 + grain * .25 + coarse * .18 + fleck * .09;
                yield ramp(shade, 0x172b23, 0x3e613b, 0x8caa64);
            }
            case GROUND -> {
                double patches = noise(x, y, 8, 8, 721);
                double shade = coarse * .31 + patches * .34 + grain * .23 + fleck * .12;
                yield ramp(shade, 0x352d23, 0x746044, 0xa39a5a);
            }
        };
    }

    private static double noise(double x, double y, int cellsX, int cellsY, int seed) {
        double sx = x * cellsX / SIZE, sy = y * cellsY / SIZE;
        int ix = (int) Math.floor(sx), iy = (int) Math.floor(sy);
        double tx = smooth(sx - ix), ty = smooth(sy - iy);
        int x0 = Math.floorMod(ix, cellsX), x1 = Math.floorMod(ix + 1, cellsX);
        int y0 = Math.floorMod(iy, cellsY), y1 = Math.floorMod(iy + 1, cellsY);
        return lerp(lerp(hash(seed, x0, y0), hash(seed, x1, y0), tx),
                lerp(hash(seed, x0, y1), hash(seed, x1, y1), tx), ty);
    }

    private static double hash(int seed, int x, int y) {
        long v = seed ^ (long) x * 0x9e3779b9L ^ (long) y * 0x85ebca6bL;
        v ^= v >>> 16; v *= 0x45d9f3bL; v ^= v >>> 16;
        v *= 0x45d9f3bL; v ^= v >>> 16;
        return (v & 0xffffL) / 65535.0;
    }
    private static double smooth(double t) { return t * t * (3 - 2 * t); }
    private static double lerp(double a, double b, double t) { return a + (b - a) * t; }
    private static int ramp(double t, int dark, int middle, int light) {
        int a = t < .5 ? dark : middle, b = t < .5 ? middle : light;
        double f = t < .5 ? t * 2 : (t - .5) * 2;
        int rgb = 0xff000000;
        for (int shift : new int[]{16, 8, 0}) {
            int channel = (int) Math.round(lerp((a >>> shift) & 255, (b >>> shift) & 255, f));
            rgb |= channel << shift;
        }
        return rgb;
    }

    /** Usage: ForestTextures <output-directory>. Refuses to overwrite existing files. */
    public static void main(String[] args) throws IOException {
        if (args.length != 1) throw new IllegalArgumentException("Expected output directory");
        Path directory = Path.of(args[0]);
        Files.createDirectories(directory);
        for (Material material : Material.values()) {
            Path output = directory.resolve(material.name().toLowerCase(java.util.Locale.ROOT) + ".png");
            try (var stream = Files.newOutputStream(output, java.nio.file.StandardOpenOption.CREATE_NEW)) {
                if (!ImageIO.write(render(material), "PNG", stream))
                    throw new IOException("PNG writer unavailable");
            }
        }
    }
}
