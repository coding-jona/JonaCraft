package io.github.codingjona.jonacraft.core;

import java.io.*;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.util.Objects;
import java.util.Optional;
import java.util.zip.CRC32;

/**
 * Bounded, versioned opaque payloads for module-owned world data.
 * Each file is replaced atomically or the write fails; no non-atomic fallback.
 * The module owns payload semantics and migrations. Use on a controlled IO path,
 * not for continuous per-tick writes.
 */
public final class VersionedStateStore {
    private static final int MAGIC = 0x4A435331; // JCS1
    private static final int FORMAT = 1;
    private static final int MAX_ALLOWED = 16 * 1024 * 1024;
    private final Path directory;
    private final int maxPayload;

    public record Payload(int schema, byte[] bytes) {
        public Payload {
            if (schema < 1) throw new IllegalArgumentException("Invalid schema");
            bytes = Objects.requireNonNull(bytes).clone();
        }
        @Override public byte[] bytes() { return bytes.clone(); }
    }

    public VersionedStateStore(Path directory, int maxPayload) {
        this.directory = Objects.requireNonNull(directory).toAbsolutePath().normalize();
        if (maxPayload < 1 || maxPayload > MAX_ALLOWED)
            throw new IllegalArgumentException("Invalid maximum payload");
        this.maxPayload = maxPayload;
    }

    public synchronized Optional<Payload> read(String module, String key) throws IOException {
        Path path = path(module, key);
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(Files.newInputStream(path)))) {
            if (in.readInt() != MAGIC || in.readInt() != FORMAT) throw new IOException("Unknown state format");
            int schema = in.readInt();
            int length = in.readInt();
            if (schema < 1 || length < 0 || length > maxPayload) throw new IOException("Invalid state header");
            byte[] data = in.readNBytes(length);
            if (data.length != length) throw new EOFException("Truncated state payload");
            long checksum = in.readLong();
            if (checksum != checksum(schema, data) || in.read() != -1) throw new IOException("Corrupt state payload");
            return Optional.of(new Payload(schema, data));
        } catch (NoSuchFileException absent) {
            return Optional.empty();
        }
    }

    public synchronized void write(String module, String key, Payload payload) throws IOException {
        Objects.requireNonNull(payload);
        Path path = path(module, key);
        byte[] data = payload.bytes();
        if (data.length > maxPayload) throw new IllegalArgumentException("State payload exceeds limit");
        Files.createDirectories(path.getParent());
        Path temporary = Files.createTempFile(path.getParent(), "jc-state-", ".tmp");
        try {
            try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(temporary)))) {
                out.writeInt(MAGIC); out.writeInt(FORMAT);
                out.writeInt(payload.schema()); out.writeInt(data.length);
                out.write(data); out.writeLong(checksum(payload.schema(), data));
            }
            try (FileChannel channel = FileChannel.open(temporary, StandardOpenOption.WRITE)) {
                channel.force(true);
            }
            Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private Path path(String module, String key) {
        validate(module); validate(key);
        return directory.resolve(module).resolve(key + ".jcs");
    }

    private static void validate(String part) {
        if (part == null || !part.matches("[a-z][a-z0-9_]{0,63}")) {
            throw new IllegalArgumentException("Invalid state storage key");
        }
    }

    private static long checksum(int schema, byte[] data) {
        CRC32 crc = new CRC32();
        for (int shift = 24; shift >= 0; shift -= 8) crc.update(schema >>> shift);
        crc.update(data);
        return crc.getValue();
    }
}
