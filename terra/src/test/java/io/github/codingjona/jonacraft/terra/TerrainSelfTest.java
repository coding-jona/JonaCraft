package io.github.codingjona.jonacraft.terra;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

public final class TerrainSelfTest {
    private static int checks;
    private record Point(int x, int z) {}

    public static void main(String[] args) {
        for (long seed : new long[]{1, 42, -42, 764201, -920175, Long.MIN_VALUE, Long.MAX_VALUE}) {
            verify(seed);
        }
        check(!new TerrainPreview(1).sample(700, 500).equals(new TerrainPreview(2).sample(700, 500)));
        System.out.println("TerrainSelfTest passed: " + checks + " checks (pure preview, not world generation)");
    }

    private static void verify(long seed) {
        TerrainPreview preview = new TerrainPreview(seed);
        List<Point> points = new ArrayList<>();
        Map<Point, TerrainPreview.Sample> reference = new HashMap<>();
        boolean mountain = false;
        for (int z = -640; z <= 640; z += 16) {
            int center = (int) Math.round(preview.riverCenter(z));
            var river = preview.sample(center, z);
            check(river.inChannel() && river.surface() < TerrainPreview.WATER_LEVEL);
            check(river.riverWidth() >= 15 && river.riverWidth() <= 40);
            check(Math.abs(preview.riverCenter(z + 1) - preview.riverCenter(z)) < 2);
            for (int x = -640; x <= 640; x += 16) {
                Point point = new Point(x, z);
                points.add(point);
                var sample = preview.sample(x, z);
                reference.put(point, sample);
                check(sample.surface() >= TerrainPreview.MIN_SURFACE && sample.surface() <= TerrainPreview.MAX_SURFACE);
                check(sample.temperature() >= 0 && sample.temperature() <= 1);
                check(sample.moisture() >= 0 && sample.moisture() <= 1);
                check(Math.abs(sample.surface() - preview.sample(x + 1, z).surface()) <= 4);
                check(Math.abs(sample.surface() - preview.sample(x, z + 1).surface()) <= 4);
                check(sample.riverCenter() == river.riverCenter());
                mountain |= sample.surface() >= 150;
            }
        }
        check(mountain);
        Collections.shuffle(points, new Random(7));
        TerrainPreview fresh = new TerrainPreview(seed);
        for (Point p : points) check(reference.get(p).equals(fresh.sample(p.x, p.z)));
        // Parallel evaluations share the same immutable sampler.
        check(points.parallelStream().allMatch(p -> reference.get(p).equals(preview.sample(p.x, p.z))));
        for (int x : new int[]{Integer.MIN_VALUE, Integer.MAX_VALUE}) {
            var edge = preview.sample(x, x);
            check(edge.surface() >= TerrainPreview.MIN_SURFACE && edge.surface() <= TerrainPreview.MAX_SURFACE);
        }
    }

    private static void check(boolean value) {
        if (!value) throw new AssertionError("Terrain preview check failed at " + checks);
        checks++;
    }
}
