package io.github.codingjona.jonacraft.industry;

import java.nio.ByteBuffer;
import java.util.Objects;

/**
 * Pure single-recipe mechanical mill prototype. Raw copper -> copper concentrate, 1:1.
 * All values are abstract game units. No world, inventory, network or IO access.
 * The owning server adapter must commit state and debit accepted work in one transaction.
 */
public final class MechanicalMill {
    public static final int CAPACITY = 64;
    public static final int WORK_PER_RECIPE = 40;
    public static final int MAX_WORK_PER_TICK = 8;
    public static final int MIN_SPEED = 1, MAX_SPEED = 16, MIN_TORQUE = 2;
    private static final int MAGIC = 0x4a434d4c; // JCML
    private static final int SCHEMA = 1;
    public static final int PAYLOAD_BYTES = 13;
    private MechanicalMill() {}

    public enum Status { DISABLED, NO_INPUT, OUTPUT_FULL, DISCONNECTED, INCOMPATIBLE_ROTATION, NO_WORK, WORKING, COMPLETED }

    /** Counts of this fixed recipe's input/output; progress belongs to one reserved input. */
    public record State(int input, int output, int progress, boolean enabled) {
        public State {
            if (input < 0 || input > CAPACITY || output < 0 || output > CAPACITY
                    || progress < 0 || progress >= WORK_PER_RECIPE
                    || (progress > 0 && (input == 0 || output == CAPACITY))) {
                throw new IllegalArgumentException("Invalid mill state");
            }
        }
        public static State empty() { return new State(0, 0, 0, true); }
        public int extractableInput() { return input - (progress > 0 ? 1 : 0); }
    }

    /** Offer from a loaded compatible connection; supplied work cannot be reused by another consumer. */
    public record Rotation(boolean connected, int speed, int torque, int offeredWork) {
        public Rotation {
            if (speed < 0 || torque < 0 || offeredWork < 0) throw new IllegalArgumentException("Negative rotation");
        }
    }

    public record Transfer(State state, int moved) {}
    public record Step(State state, Status status, int acceptedWork, int produced) {}

    public static State enabled(State state, boolean enabled) {
        return new State(state.input, state.output, state.progress, enabled);
    }

    /** Insert only the recipe's named input, never a generic stack or an incompatible component variant. */
    public static Transfer insert(State state, int count) {
        requireCount(count);
        int moved = Math.min(count, CAPACITY - state.input);
        return new Transfer(new State(state.input + moved, state.output, state.progress, state.enabled), moved);
    }

    /** Partial extraction; the active input remains reserved until completion or explicit cancellation. */
    public static Transfer extractInput(State state, int count) {
        requireCount(count);
        int moved = Math.min(count, state.extractableInput());
        return new Transfer(new State(state.input - moved, state.output, state.progress, state.enabled), moved);
    }

    public static Transfer extractOutput(State state, int count) {
        requireCount(count);
        int moved = Math.min(count, state.output);
        return new Transfer(new State(state.input, state.output - moved, state.progress, state.enabled), moved);
    }

    /** Discards only previously invested work; the reserved material becomes extractable. */
    public static State cancel(State state) {
        return new State(state.input, state.output, 0, state.enabled);
    }

    public static Step tick(State state, Rotation rotation) {
        Objects.requireNonNull(state); Objects.requireNonNull(rotation);
        if (!state.enabled) return stopped(state, Status.DISABLED);
        if (state.input == 0) return stopped(state, Status.NO_INPUT);
        if (state.output == CAPACITY) return stopped(state, Status.OUTPUT_FULL);
        if (!rotation.connected) return stopped(state, Status.DISCONNECTED);
        if (rotation.speed < MIN_SPEED || rotation.speed > MAX_SPEED || rotation.torque < MIN_TORQUE)
            return stopped(state, Status.INCOMPATIBLE_ROTATION);
        // Long multiplication prevents an overflow with malformed but nonnegative large offers.
        long mechanicalLimit = (long) rotation.speed * rotation.torque;
        int accepted = (int) Math.min(Math.min(Math.min(mechanicalLimit, MAX_WORK_PER_TICK),
                rotation.offeredWork), WORK_PER_RECIPE - state.progress);
        if (accepted == 0) return stopped(state, Status.NO_WORK);
        int progress = state.progress + accepted;
        if (progress == WORK_PER_RECIPE) {
            // The input debit and output credit are a single immutable state transition.
            return new Step(new State(state.input - 1, state.output + 1, 0, true), Status.COMPLETED, accepted, 1);
        }
        return new Step(new State(state.input, state.output, progress, true), Status.WORKING, accepted, 0);
    }

    private static Step stopped(State state, Status status) { return new Step(state, status, 0, 0); }
    private static void requireCount(int count) {
        if (count < 0) throw new IllegalArgumentException("Negative item amount");
    }

    /** Fixed versioned, bounded, big-endian payload; unknown versions never fall back to empty. */
    public static byte[] encode(State state) {
        return ByteBuffer.allocate(PAYLOAD_BYTES).putInt(MAGIC).putInt(SCHEMA)
                .put((byte) state.input).put((byte) state.output).putShort((short) state.progress)
                .put((byte) (state.enabled ? 1 : 0)).array();
    }

    public static State decode(byte[] payload) {
        Objects.requireNonNull(payload);
        if (payload.length != PAYLOAD_BYTES) throw new IllegalArgumentException("Invalid mill payload length");
        ByteBuffer data = ByteBuffer.wrap(payload);
        if (data.getInt() != MAGIC || data.getInt() != SCHEMA) throw new IllegalArgumentException("Unknown mill schema");
        int input = Byte.toUnsignedInt(data.get()), output = Byte.toUnsignedInt(data.get());
        int progress = Short.toUnsignedInt(data.getShort());
        byte enabled = data.get();
        if (enabled != 0 && enabled != 1) throw new IllegalArgumentException("Invalid mill enabled flag");
        return new State(input, output, progress, enabled == 1);
    }
}
