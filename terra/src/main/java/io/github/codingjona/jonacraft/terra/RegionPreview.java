package io.github.codingjona.jonacraft.terra;

import io.github.codingjona.jonacraft.core.ScopedSeed;
import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

/**
 * Immutable 16x16 preview for the first forest/valley region. Biome categories
 * are preview labels, not registered Minecraft biomes. Tree anchors are proposals
 * for a future feature placer, not block placement.
 */
public final class RegionPreview {
    public static final int CHUNK_SIZE = 16;
    public static final int MAX_CANOPY_RADIUS = 4;
    public enum Habitat { CHANNEL, RIVERBANK, MEADOW, OLD_GROWTH_FOREST, ALPINE }
    public enum Species { MAPLE, REDWOOD }
    public record Column(int x, int z, TerrainPreview.Sample terrain, Habitat habitat) {}
    public record TreeAnchor(int x, int y, int z, Species species) {}
    public record Chunk(int chunkX, int chunkZ, List<Column> columns, Optional<TreeAnchor> tree) {
        public Chunk {
            columns = List.copyOf(columns);
            if (columns.size() != CHUNK_SIZE * CHUNK_SIZE)
                throw new IllegalArgumentException("Invalid column count");
            tree = java.util.Objects.requireNonNull(tree);
        }

        /** Explicit v1 digest format; never use Java's incidental object hash codes. */
        public String digest() {
            try {
                MessageDigest digest = MessageDigest.getInstance("SHA-256");
                ByteBuffer buffer = ByteBuffer.allocate(64);
                buffer.putInt(TerrainPreview.GENERATION_VERSION).putInt(chunkX).putInt(chunkZ);
                digest.update(buffer.array(), 0, buffer.position());
                for (Column column : columns) {
                    var terrain = column.terrain();
                    buffer.clear();
                    buffer.putInt(column.x()).putInt(column.z()).putInt(terrain.surface())
                            .putDouble(terrain.riverCenter()).putDouble(terrain.riverWidth())
                            .put((byte) (terrain.inChannel() ? 1 : 0))
                            .putDouble(terrain.temperature()).putDouble(terrain.moisture())
                            .putInt(column.habitat().ordinal());
                    digest.update(buffer.array(), 0, buffer.position());
                }
                buffer.clear();
                buffer.put((byte) (tree.isPresent() ? 1 : 0));
                tree.ifPresent(t -> buffer.putInt(t.x()).putInt(t.y()).putInt(t.z()).putInt(t.species().ordinal()));
                digest.update(buffer.array(), 0, buffer.position());
                return HexFormat.of().formatHex(digest.digest());
            } catch (NoSuchAlgorithmException ex) {
                throw new IllegalStateException("SHA-256 unavailable", ex);
            }
        }
    }

    private final long seed;
    private final TerrainPreview terrain;
    public RegionPreview(long seed) {
        this.seed = seed;
        terrain = new TerrainPreview(seed);
    }

    public Column column(int x, int z) {
        var sample = terrain.sample(x, z);
        double bankDistance = Math.abs(x - sample.riverCenter()) - sample.riverWidth() / 2;
        Habitat habitat;
        if (sample.inChannel()) habitat = Habitat.CHANNEL;
        else if (bankDistance < 18) habitat = Habitat.RIVERBANK;
        else if (sample.surface() >= 165 || sample.temperature() < 0.26) habitat = Habitat.ALPINE;
        else if (sample.moisture() >= 0.50 && sample.temperature() >= 0.32)
            habitat = Habitat.OLD_GROWTH_FOREST;
        else habitat = Habitat.MEADOW;
        return new Column(x, z, sample, habitat);
    }

    public Chunk chunk(int chunkX, int chunkZ) {
        int baseX = Math.multiplyExact(chunkX, CHUNK_SIZE);
        int baseZ = Math.multiplyExact(chunkZ, CHUNK_SIZE);
        List<Column> columns = new ArrayList<>(CHUNK_SIZE * CHUNK_SIZE);
        for (int dz = 0; dz < CHUNK_SIZE; dz++) {
            for (int dx = 0; dx < CHUNK_SIZE; dx++) {
                columns.add(column(baseX + dx, baseZ + dz));
            }
        }
        // Jitter stays at least four blocks from owner edges. The preview
        // four-block canopies cannot overlap neighboring anchors.
        long random = ScopedSeed.derive(seed, "terra:forest_anchor", TerrainPreview.GENERATION_VERSION, chunkX, chunkZ);
        int dx = 4 + (int) (random & 7);
        int dz = 4 + (int) ((random >>> 3) & 7);
        Column candidate = columns.get(dz * CHUNK_SIZE + dx);
        Optional<TreeAnchor> tree = Optional.empty();
        if (candidate.habitat() == Habitat.OLD_GROWTH_FOREST && ((random >>> 6) & 3) != 0
                && mildSlope(columns, dx, dz)) {
            Species species = ((random >>> 8) & 7) == 0 ? Species.REDWOOD : Species.MAPLE;
            tree = Optional.of(new TreeAnchor(candidate.x(), candidate.terrain().surface() + 1, candidate.z(), species));
        }
        return new Chunk(chunkX, chunkZ, columns, tree);
    }

    private static boolean mildSlope(List<Column> columns, int dx, int dz) {
        int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
        for (int z = dz - 2; z <= dz + 2; z++) {
            for (int x = dx - 2; x <= dx + 2; x++) {
                int surface = columns.get(z * CHUNK_SIZE + x).terrain().surface();
                low = Math.min(low, surface); high = Math.max(high, surface);
            }
        }
        return high - low <= 3;
    }
}
