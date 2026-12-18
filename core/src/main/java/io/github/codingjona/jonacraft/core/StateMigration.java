package io.github.codingjona.jonacraft.core;

import java.io.IOException;
import java.util.Map;
import java.util.Objects;
import java.util.function.UnaryOperator;

/**
 * Explicit consecutive schema migrations. Returns a new payload only; the
 * caller validates its semantics before atomically saving it. No disk IO here.
 */
public final class StateMigration {
    private static final int MAX_STEPS = 64;
    private StateMigration() {}

    public static VersionedStateStore.Payload migrate(VersionedStateStore.Payload source,
            int targetSchema, int maxPayload, Map<Integer, UnaryOperator<byte[]>> steps) throws IOException {
        Objects.requireNonNull(source);
        Objects.requireNonNull(steps);
        if (targetSchema < 1 || maxPayload < 1 || maxPayload > 16 * 1024 * 1024)
            throw new IllegalArgumentException("Invalid migration limits");
        if (source.schema() > targetSchema || (long) targetSchema - source.schema() > MAX_STEPS)
            throw new IOException("Unsupported state schema: " + source.schema());
        byte[] data = source.bytes();
        if (data.length > maxPayload) throw new IOException("Source payload exceeds limit");
        for (int version = source.schema(); version < targetSchema; version++) {
            var step = steps.get(version);
            if (step == null) throw new IOException("Missing migration from schema " + version);
            try {
                byte[] next = Objects.requireNonNull(step.apply(data));
                if (next.length > maxPayload) throw new IOException("Migrated payload exceeds limit");
                data = next.clone();
            } catch (RuntimeException exception) {
                throw new IOException("Migration failed from schema " + version, exception);
            }
        }
        return new VersionedStateStore.Payload(targetSchema, data);
    }
}
