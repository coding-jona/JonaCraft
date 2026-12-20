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

    public static void main(String[] args) throws java.io.IOException {
        for (long seed : new long[]{1, 42, -42, 764201, -920175, Long.MIN_VALUE, Long.MAX_VALUE}) {
            verify(seed);
        }
        verifyRegions();
        verifyTextures();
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

    private static void verifyRegions() {
        var allHabitats = java.util.EnumSet.noneOf(RegionPreview.Habitat.class);
        var species = java.util.EnumSet.noneOf(RegionPreview.Species.class);
        for (long seed : new long[]{1, 42, -42, 764201, -920175, Long.MIN_VALUE, Long.MAX_VALUE}) {
            RegionPreview preview = new RegionPreview(seed);
            Map<Point, String> digests = new HashMap<>();
            List<Point> chunks = new ArrayList<>();
            for (int z = -8; z <= 8; z += 2) {
                for (int x = -24; x <= 24; x += 2) {
                    var chunk = preview.chunk(x, z);
                    var point = new Point(x, z);
                    chunks.add(point);
                    digests.put(point, chunk.digest());
                    check(chunk.digest().length() == 64);
                    for (int i = 0; i < 256; i++) {
                        var column = chunk.columns().get(i);
                        check(column.x() == x * 16 + i % 16 && column.z() == z * 16 + i / 16);
                        allHabitats.add(column.habitat());
                        check(column.terrain().inChannel() == (column.habitat() == RegionPreview.Habitat.CHANNEL));
                    }
                    if (chunk.tree().isPresent()) {
                        var tree = chunk.tree().orElseThrow();
                        species.add(tree.species());
                        int dx = Math.floorMod(tree.x(), 16), dz = Math.floorMod(tree.z(), 16);
                        check(dx >= 4 && dx <= 11 && dz >= 4 && dz <= 11);
                        var column = chunk.columns().get(dz * 16 + dx);
                        check(column.habitat() == RegionPreview.Habitat.OLD_GROWTH_FOREST);
                        check(tree.y() == column.terrain().surface() + 1);
                    }
                }
            }
            Collections.shuffle(chunks, new Random(11));
            RegionPreview fresh = new RegionPreview(seed);
            check(chunks.parallelStream().allMatch(p -> digests.get(p).equals(fresh.chunk(p.x, p.z).digest())));
            for (int z = -2; z <= 2; z++) {
                for (int x = -2; x <= 2; x++) {
                    var left = preview.chunk(x, z);
                    var right = preview.chunk(x + 1, z);
                    var bottom = preview.chunk(x, z + 1);
                    for (int i = 0; i < 16; i++) {
                        check(Math.abs(left.columns().get(i * 16 + 15).terrain().surface()
                                - right.columns().get(i * 16).terrain().surface()) <= 4);
                        check(Math.abs(left.columns().get(240 + i).terrain().surface()
                                - bottom.columns().get(i).terrain().surface()) <= 4);
                    }
                    if (left.tree().isPresent() && right.tree().isPresent()) {
                        check(right.tree().orElseThrow().x() - left.tree().orElseThrow().x()
                                > 2 * RegionPreview.MAX_CANOPY_RADIUS);
                    }
                    if (left.tree().isPresent() && bottom.tree().isPresent()) {
                        check(bottom.tree().orElseThrow().z() - left.tree().orElseThrow().z()
                                > 2 * RegionPreview.MAX_CANOPY_RADIUS);
                    }
                }
            }
            var low = preview.chunk(Integer.MIN_VALUE / 16, Integer.MIN_VALUE / 16);
            var high = preview.chunk(Integer.MAX_VALUE / 16, Integer.MAX_VALUE / 16);
            check(low.columns().getFirst().x() == Integer.MIN_VALUE);
            check(high.columns().getLast().x() == Integer.MAX_VALUE);
        }
        check(allHabitats.equals(java.util.EnumSet.allOf(RegionPreview.Habitat.class)));
        check(species.equals(java.util.EnumSet.allOf(RegionPreview.Species.class)));
        check(!new RegionPreview(1).chunk(10, -5).digest().equals(new RegionPreview(2).chunk(10, -5).digest()));
        // This digest pins the format and the chosen preview version.
        String golden = new RegionPreview(42).chunk(-4, 3).digest();
        check(golden.equals("9d62cda1eba6acdf71e2429de9b9cc3e8c6e4cdd051c30318c037403fc541de5"));
    }

    private static void verifyTextures() throws java.io.IOException {
        var directory = java.nio.file.Path.of(System.getProperty("jonacraft.assetPreview", "terra/asset-preview"));
        for (var material : ForestTextures.Material.values()) {
            var generated = ForestTextures.render(material);
            var file = directory.resolve(material.name().toLowerCase(java.util.Locale.ROOT) + ".png");
            var checkedIn = javax.imageio.ImageIO.read(file.toFile());
            check(checkedIn != null && checkedIn.getWidth() == 32 && checkedIn.getHeight() == 32);
            var colors = new java.util.HashSet<Integer>();
            for (int y = 0; y < 32; y++) {
                for (int x = 0; x < 32; x++) {
                    int color = generated.getRGB(x, y);
                    colors.add(color);
                    check(color == checkedIn.getRGB(x, y));
                    check((color >>> 24) == 255);
                    check(color == ForestTextures.color(material, x + 32, y - 32));
                }
            }
            check(colors.size() > 32);
        }
    }

    private static void check(boolean value) {
        if (!value) throw new AssertionError("Terrain preview check failed at " + checks);
        checks++;
    }
}

