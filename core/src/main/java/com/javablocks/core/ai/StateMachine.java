package com.javablocks.core.ai;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * Generic finite state machine with guarded transitions, priorities and entry/exit/update hooks.
 * States are plain objects, making the FSM usable for NPCs, menus and game-flow controllers.
 */
public final class StateMachine {
    public interface State {
        String name();

        default void enter(StateMachine machine) {
        }

        default void exit(StateMachine machine) {
        }

        default void update(StateMachine machine, float delta) {
        }
    }

    private record Transition(String from, String to, BooleanSupplier guard, int priority, int order) {
    }

    private final Map<String, State> states = new LinkedHashMap<>();
    private final List<Transition> transitions = new ArrayList<>();
    private final List<Consumer<String>> listeners = new ArrayList<>();
    private State current;
    private String previousStateName;
    private float timeInState;
    private int changeCount;
    private int transitionOrder;

    public StateMachine addState(State state) {
        Objects.requireNonNull(state, "state");
        if (state.name() == null || state.name().isBlank()) throw new IllegalArgumentException("state name required");
        if (states.containsKey(state.name())) throw new IllegalArgumentException("duplicate state: " + state.name());
        states.put(state.name(), state);
        return this;
    }

    /** Adds a transition evaluated after the active state's update. {@code from} may be "*" for any state. */
    public StateMachine addTransition(String from, String to, int priority, BooleanSupplier guard) {
        if (from == null || to == null || guard == null) throw new IllegalArgumentException("from, to and guard required");
        if (!states.containsKey(to)) throw new IllegalArgumentException("unknown target state: " + to);
        if (!"*".equals(from) && !states.containsKey(from)) throw new IllegalArgumentException("unknown source state: " + from);
        transitions.add(new Transition(from, to, guard, priority, transitionOrder++));
        transitions.sort(Comparator.comparingInt(Transition::priority).thenComparingInt(Transition::order));
        return this;
    }

    public StateMachine addListener(Consumer<String> listener) {
        listeners.add(Objects.requireNonNull(listener, "listener"));
        return this;
    }

    public StateMachine setInitialState(String name) {
        State state = requireState(name);
        current = state;
        previousStateName = null;
        timeInState = 0f;
        changeCount = 0;
        state.enter(this);
        for (Consumer<String> listener : listeners) listener.accept(name);
        return this;
    }

    /** Forces an immediate state change, invoking exit/enter hooks even when targeting the current state. */
    public void changeState(String name) {
        State next = requireState(name);
        if (current != null) current.exit(this);
        previousStateName = current == null ? null : current.name();
        current = next;
        timeInState = 0f;
        changeCount++;
        next.enter(this);
        for (Consumer<String> listener : listeners) listener.accept(name);
    }

    /** Updates the current state then fires the first satisfied transition. */
    public void update(float delta) {
        if (current == null) throw new IllegalStateException("State machine has no current state");
        if (delta < 0f || !Float.isFinite(delta)) throw new IllegalArgumentException("delta must be finite and >= 0");
        current.update(this, delta);
        timeInState += delta;
        for (Transition transition : transitions) {
            if (current == null) break;
            boolean fromMatches = "*".equals(transition.from()) || transition.from().equals(current.name());
            if (fromMatches && transition.guard().getAsBoolean()) {
                if (!transition.to().equals(current.name())) changeState(transition.to());
                break;
            }
        }
    }

    public String currentState() {
        return current == null ? null : current.name();
    }

    public State currentStateObject() {
        return current;
    }

    public String previousState() {
        return previousStateName;
    }

    public float timeInState() {
        return timeInState;
    }

    public int changeCount() {
        return changeCount;
    }

    public int stateCount() {
        return states.size();
    }

    private State requireState(String name) {
        State state = states.get(name);
        if (state == null) throw new IllegalArgumentException("unknown state: " + name);
        return state;
    }
}
