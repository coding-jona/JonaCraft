package io.github.codingjona.jonacraft.core;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/** Small, typed registry for versioned module services. No module dependencies in Core. */
public final class CapabilityRegistry {
    public record Key<T>(String id, int apiVersion, Class<T> type) {
        public Key {
            Objects.requireNonNull(id);
            Objects.requireNonNull(type);
            if (!id.matches("[a-z0-9_]+:[a-z0-9_/.-]+") || apiVersion < 1)
                throw new IllegalArgumentException("Invalid capability key");
        }
    }

    private record Address(String id, int version) {}
    private record Entry(Class<?> type, Object value) {}
    private final Map<Address, Entry> entries = new HashMap<>();
    private boolean frozen;

    public synchronized <T> void register(Key<T> key, T service) {
        Objects.requireNonNull(key);
        Objects.requireNonNull(service);
        if (frozen) throw new IllegalStateException("Capability registry is frozen");
        Address address = new Address(key.id(), key.apiVersion());
        if (entries.putIfAbsent(address, new Entry(key.type(), key.type().cast(service))) != null)
            throw new IllegalStateException("Duplicate capability " + address);
    }

    public synchronized <T> Optional<T> find(Key<T> key) {
        Objects.requireNonNull(key);
        Entry entry = entries.get(new Address(key.id(), key.apiVersion()));
        if (entry == null) return Optional.empty();
        if (!key.type().equals(entry.type())) throw new IllegalArgumentException("Capability type mismatch");
        return Optional.of(key.type().cast(entry.value()));
    }

    public synchronized void freeze() { frozen = true; }
}
