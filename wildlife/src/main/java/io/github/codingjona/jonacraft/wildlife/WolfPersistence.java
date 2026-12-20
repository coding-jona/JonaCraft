package io.github.codingjona.jonacraft.wildlife;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Versioned, bounded payload for use inside a world/entity store. No file or Minecraft NBT access. */
public final class WolfPersistence {
    private static final int MAGIC = 0x4a435746; // JCWF
    private static final int SCHEMA = 1;
    public static final int MAX_BYTES = 16_384;

    private WolfPersistence() {}

    /** Saves only durable needs/identity/memory; active paths, retries and action revisions are session-local. */
    public record Snapshot(UUID identity, WolfBrain.Needs needs, WolfMemory.Book book) {
        public Snapshot {
            Objects.requireNonNull(identity); Objects.requireNonNull(needs); Objects.requireNonNull(book);
        }
    }

    public static byte[] encode(Snapshot snapshot) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeInt(MAGIC); out.writeInt(SCHEMA);
            writeUuid(out, snapshot.identity);
            WolfBrain.Needs needs = snapshot.needs;
            out.writeShort(needs.hunger()); out.writeShort(needs.thirst());
            out.writeShort(needs.fatigue()); out.writeShort(needs.fear());
            out.writeByte(snapshot.book.entries().size());
            for (WolfMemory.Entry entry : snapshot.book.entries()) {
                WolfMemory.Key key = entry.key();
                // Explicit versioned identifiers, not enum ordinals.
                out.writeByte(switch (key.kind()) {
                    case FOOD -> 1; case WATER -> 2; case THREAT -> 3; case PLAYER -> 4;
                });
                if (key.kind() == WolfMemory.Kind.PLAYER) {
                    writeUuid(out, key.player());
                } else {
                    WolfMemory.Location loc = key.location();
                    out.writeUTF(loc.dimension());
                    out.writeInt(loc.x()); out.writeInt(loc.y()); out.writeInt(loc.z());
                }
                out.writeLong(entry.observedAt()); out.writeShort(entry.confidence()); out.writeShort(entry.trust());
            }
        }
        if (bytes.size() > MAX_BYTES) throw new IOException("wolf payload exceeds byte limit");
        return bytes.toByteArray();
    }

    public static Snapshot decode(byte[] bytes, long now) throws IOException {
        Objects.requireNonNull(bytes);
        if (bytes.length > MAX_BYTES || now < 0) throw new IOException("invalid wolf payload length/time");
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes))) {
            if (in.readInt() != MAGIC || in.readInt() != SCHEMA) throw new IOException("unknown wolf schema");
            UUID identity = readUuid(in);
            WolfBrain.Needs needs = new WolfBrain.Needs(in.readUnsignedShort(), in.readUnsignedShort(),
                in.readUnsignedShort(), in.readUnsignedShort());
            int count = in.readUnsignedByte();
            if (count > WolfMemory.MAX_LOCATIONS + WolfMemory.MAX_PLAYERS) throw new IOException("memory record cap exceeded");
            List<WolfMemory.Entry> entries = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                WolfMemory.Kind kind = switch (in.readUnsignedByte()) {
                    case 1 -> WolfMemory.Kind.FOOD; case 2 -> WolfMemory.Kind.WATER;
                    case 3 -> WolfMemory.Kind.THREAT; case 4 -> WolfMemory.Kind.PLAYER;
                    default -> throw new IOException("unknown wolf memory kind");
                };
                WolfMemory.Key key = kind == WolfMemory.Kind.PLAYER ?
                    new WolfMemory.Key(kind, null, readUuid(in)) :
                    new WolfMemory.Key(kind, new WolfMemory.Location(in.readUTF(), in.readInt(), in.readInt(), in.readInt()), null);
                long observedAt = in.readLong();
                if (observedAt > now) throw new IOException("future wolf memory");
                entries.add(new WolfMemory.Entry(key, observedAt, in.readUnsignedShort(), in.readShort()));
            }
            if (in.read() != -1) throw new IOException("unexpected trailing wolf payload");
            return new Snapshot(identity, needs, new WolfMemory.Book(entries).prune(now));
        } catch (IllegalArgumentException ex) {
            throw new IOException("invalid wolf payload", ex);
        }
    }

    private static void writeUuid(DataOutputStream out, UUID id) throws IOException {
        out.writeLong(id.getMostSignificantBits()); out.writeLong(id.getLeastSignificantBits());
    }
    private static UUID readUuid(DataInputStream in) throws IOException {
        return new UUID(in.readLong(), in.readLong());
    }
}
