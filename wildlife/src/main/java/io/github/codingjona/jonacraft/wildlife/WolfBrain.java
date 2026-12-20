package io.github.codingjona.jonacraft.wildlife;

import java.util.Objects;

/** Pure, immutable-data wolf decision prototype. Contains no entity, world, navigation or render hooks. */
public final class WolfBrain {
    public static final int NEED_MAX = 1_000;
    public static final int MAX_ELAPSED_TICKS = 200;
    private static final long ACTION_TIMEOUT = 240;
    private static final long RETRY_TICKS = 80;
    private static final int SWITCH_MARGIN = 120;
    private static final Action[] OPTIONS = { Action.DRINK, Action.FORAGE, Action.REST };

    private WolfBrain() {}

    public enum Action { IDLE, FORAGE, DRINK, REST, FLEE }

    /** Fixed-point pressures: 0 = satisfied/safe, 1000 = maximum need. */
    public record Needs(int hunger, int thirst, int fatigue, int fear) {
        public Needs {
            checkNeed(hunger); checkNeed(thirst); checkNeed(fatigue); checkNeed(fear);
        }
        private static void checkNeed(int value) {
            if (value < 0 || value > NEED_MAX) throw new IllegalArgumentException("need out of range");
        }
    }

    /** Adapter supplies only bounded, validated observations; no search or pathfinding occurs here. */
    public record Perception(boolean foodReachable, boolean waterReachable, boolean safeRest,
                             boolean immediateThreat, boolean moving) {}

    /** Cooldowns are per action, so multiple different failing actions cannot reset each other's backoff. */
    public record State(Needs needs, long tick, Action action, long startedAt,
                        long foodRetryAt, long waterRetryAt, long restRetryAt, long actionRevision) {
        public State {
            Objects.requireNonNull(needs, "needs");
            Objects.requireNonNull(action, "action");
            if (tick < 0 || startedAt < 0 || startedAt > tick || foodRetryAt < 0
                || waterRetryAt < 0 || restRetryAt < 0 || actionRevision < 0) throw new IllegalArgumentException("invalid time");
        }
    }

    public static State start(Needs needs, long tick) {
        return new State(needs, tick, Action.IDLE, tick, 0, 0, 0, 0);
    }

    /** `tick` is authoritative elapsed world simulation time, never wall clock or day time. */
    public static State decide(State previous, long tick, Perception seen) {
        Objects.requireNonNull(previous); Objects.requireNonNull(seen);
        if (tick < previous.tick) throw new IllegalArgumentException("simulation time moved backwards");
        long delta = Math.min(tick - previous.tick, MAX_ELAPSED_TICKS);
        // Integer, boundary-relative increments are independent of normal decision cadence. No offline catch-up.
        long periods = tick / 20 - (tick - delta) / 20;
        Needs old = previous.needs;
        Needs needs = new Needs(clamp(old.hunger + 2 * periods), clamp(old.thirst + 3 * periods),
            clamp(old.fatigue + (seen.moving ? 4 * periods : 0)),
            seen.immediateThreat ? NEED_MAX : clamp(old.fear - 30 * periods));
        State next = new State(needs, tick, previous.action, previous.startedAt,
            previous.foodRetryAt, previous.waterRetryAt, previous.restRetryAt, previous.actionRevision);
        // Threat is immediate. FLEE is a safe intent even when the adapter has not found an escape path yet.
        if (seen.immediateThreat || needs.fear >= 700) return switchTo(next, Action.FLEE);
        if (next.action != Action.IDLE && next.action != Action.FLEE && (tick - next.startedAt >= ACTION_TIMEOUT || score(next, seen, next.action) < 0)) {
            next = failed(next, next.action, next.actionRevision);
        }
        Action best = Action.IDLE;
        int bestScore = score(next, seen, best);
        // Stable ties: drink before forage, rest afterward. Existing feasible action gets hysteresis below.
        for (Action option : OPTIONS) {
            int score = score(next, seen, option);
            if (score > bestScore) { best = option; bestScore = score; }
        }
        int currentScore = score(next, seen, next.action);
        if (next.action != Action.IDLE && currentScore >= 0 && currentScore + SWITCH_MARGIN >= bestScore) {
            return next;
        }
        return switchTo(next, best);
    }

    /** Call only on an authoritative, actually completed interaction (not intent, path arrival, or animation). */
    public static State completed(State state, Action action, long expectedRevision) {
        if (action != state.action || expectedRevision != state.actionRevision) return state; // stale callback
        Needs old = state.needs;
        Needs next = switch (action) {
            case FORAGE -> new Needs(clamp(old.hunger - 500), old.thirst, old.fatigue, old.fear);
            case DRINK -> new Needs(old.hunger, clamp(old.thirst - 650), old.fatigue, old.fear);
            case REST -> new Needs(old.hunger, old.thirst, clamp(old.fatigue - 450), old.fear);
            default -> old;
        };
        if (action == Action.IDLE || action == Action.FLEE) return state;
        return new State(next, state.tick, Action.IDLE, state.tick,
            state.foodRetryAt, state.waterRetryAt, state.restRetryAt, Math.incrementExact(state.actionRevision));
    }

    /** Report blocked/unloaded/unreachable/timed-out action; no need reduction, finite type-specific backoff. */
    public static State failed(State state, Action action, long expectedRevision) {
        if (expectedRevision != state.actionRevision || action != state.action || action == Action.IDLE || action == Action.FLEE) return state;
        long retry = state.tick > Long.MAX_VALUE - RETRY_TICKS ? Long.MAX_VALUE : state.tick + RETRY_TICKS;
        return new State(state.needs, state.tick, Action.IDLE, state.tick,
            action == Action.FORAGE ? retry : state.foodRetryAt,
            action == Action.DRINK ? retry : state.waterRetryAt,
            action == Action.REST ? retry : state.restRetryAt, Math.incrementExact(state.actionRevision));
    }

    private static int score(State state, Perception seen, Action action) {
        return switch (action) {
            case IDLE -> 250;
            case FLEE -> -1; // threat override handled before ordinary needs
            case FORAGE -> seen.foodReachable && state.tick >= state.foodRetryAt ? state.needs.hunger : -1;
            case DRINK -> seen.waterReachable && state.tick >= state.waterRetryAt ? state.needs.thirst : -1;
            case REST -> seen.safeRest && state.tick >= state.restRetryAt ? state.needs.fatigue : -1;
        };
    }

    private static State switchTo(State state, Action action) {
        if (state.action == action) return state;
        return new State(state.needs, state.tick, action, state.tick,
            state.foodRetryAt, state.waterRetryAt, state.restRetryAt, Math.incrementExact(state.actionRevision));
    }

    private static int clamp(long value) { return (int) Math.max(0, Math.min(NEED_MAX, value)); }
}
