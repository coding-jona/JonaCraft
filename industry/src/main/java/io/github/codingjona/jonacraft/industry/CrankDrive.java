package io.github.codingjona.jonacraft.industry;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Pure single-source mechanical segment: explicit hand-crank strokes, bounded stored work
 * and fair allocation to loaded mills. Not a Minecraft adapter, shaft graph or infinite energy source.
 * Commit returned drive AND mill states together on the authoritative thread exactly once.
 */
public final class CrankDrive {
    public static final int BUFFER_CAPACITY = 40;
    public static final int WORK_PER_STROKE = 8;
    public static final int STROKE_COOLDOWN = 4;
    public static final int SPEED = 4, TORQUE = 2;
    public static final int MAX_PORTS = 64;
    private static final int MAGIC = 0x4a434452; // JCDR
    private static final int SCHEMA = 1;
    public static final int PAYLOAD_BYTES = 36;
    private CrankDrive() {}

    /** Nonnegative endpoint keys are stable within this segment; -1 is the initial cursor. */
    public record State(int storedWork, long lastStrokeTick, long lastDriveTick, long cursor) {
        public State {
            if (storedWork < 0 || storedWork > BUFFER_CAPACITY || lastStrokeTick < -1
                    || lastDriveTick < -1 || cursor < -1)
                throw new IllegalArgumentException("Invalid drive state");
        }
        public static State empty() { return new State(0, -1, -1, -1); }
    }

    /** connected means a validated, loaded, compatible port; unloaded mills are never touched. */
    public record Port(long key, boolean connected, MechanicalMill.State mill) {
        public Port {
            if (key < 0) throw new IllegalArgumentException("Invalid port key");
            Objects.requireNonNull(mill);
        }
    }

    public record Stroke(State state, int generatedWork) {}
    public record Delivery(long portKey, int acceptedWork, int itemsProduced) {}
    public record Step(State state, List<Port> ports, List<Delivery> deliveries, int acceptedWork) {
        public Step {
            ports = List.copyOf(ports);
            deliveries = List.copyOf(deliveries);
        }
    }

    /** The caller must validate a real player crank interaction; no time-based generation. */
    public static Stroke crank(State state, long tick) {
        Objects.requireNonNull(state);
        checkTime(state, tick);
        if (state.lastStrokeTick >= 0 && tick - state.lastStrokeTick < STROKE_COOLDOWN)
            return new Stroke(state, 0);
        int added = Math.min(WORK_PER_STROKE, BUFFER_CAPACITY - state.storedWork);
        if (added == 0) return new Stroke(state, 0);
        return new Stroke(new State(state.storedWork + added, tick, state.lastDriveTick, state.cursor), added);
    }

    /** At most one allocation per simulation tick; no catch-up on (re)load. */
    public static Step tick(State state, long tick, boolean sourceConnected, List<Port> endpoints) {
        Objects.requireNonNull(state);
        checkTime(state, tick);
        if (endpoints.size() > MAX_PORTS) throw new IllegalArgumentException("Too many drive ports");
        List<Port> sorted = new ArrayList<>(endpoints);
        sorted.sort(Comparator.comparingLong(Port::key));
        for (int i = 1; i < sorted.size(); i++)
            if (sorted.get(i-1).key == sorted.get(i).key)
                throw new IllegalArgumentException("Duplicate drive port");
        if (tick == state.lastDriveTick) return new Step(state, sorted, List.of(), 0);

        int remaining = sourceConnected ? Math.min(state.storedWork, SPEED * TORQUE) : 0;
        int initial = remaining;
        long cursor = state.cursor;
        List<Delivery> deliveries = new ArrayList<>();
        // Starting strictly after the last consumer that received work makes insertion/removal
        // of a stable key deterministic and gives each ready consumer a turn under saturation.
        int start = 0;
        while (start < sorted.size() && sorted.get(start).key <= cursor) start++;
        for (int offset = 0; offset < sorted.size() && remaining > 0; offset++) {
            int index = (start + offset) % sorted.size();
            Port port = sorted.get(index);
            if (!port.connected) continue;
            var step = MechanicalMill.tick(port.mill, new MechanicalMill.Rotation(true, SPEED, TORQUE, remaining));
            if (step.acceptedWork() == 0) continue;
            sorted.set(index, new Port(port.key, true, step.state()));
            deliveries.add(new Delivery(port.key, step.acceptedWork(), step.produced()));
            remaining -= step.acceptedWork();
            cursor = port.key;
        }
        int consumed = initial - remaining;
        return new Step(new State(state.storedWork - consumed, state.lastStrokeTick, tick, cursor),
                sorted, deliveries, consumed);
    }

    private static void checkTime(State state, long tick) {
        if (tick < 0 || tick < state.lastStrokeTick || tick < state.lastDriveTick)
            throw new IllegalArgumentException("Drive time moved backwards");
    }

    /** Drive-only state. Port inventories belong to the owning mill; do not duplicate them here. */
    public static byte[] encode(State state) {
        return ByteBuffer.allocate(PAYLOAD_BYTES).putInt(MAGIC).putInt(SCHEMA).putInt(state.storedWork)
                .putLong(state.lastStrokeTick).putLong(state.lastDriveTick).putLong(state.cursor).array();
    }

    public static State decode(byte[] payload) {
        Objects.requireNonNull(payload);
        if (payload.length != PAYLOAD_BYTES) throw new IllegalArgumentException("Invalid drive payload length");
        ByteBuffer data = ByteBuffer.wrap(payload);
        if (data.getInt() != MAGIC || data.getInt() != SCHEMA)
            throw new IllegalArgumentException("Unknown drive schema");
        return new State(data.getInt(), data.getLong(), data.getLong(), data.getLong());
    }
}
