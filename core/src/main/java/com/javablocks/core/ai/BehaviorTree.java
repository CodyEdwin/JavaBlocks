package com.javablocks.core.ai;

import java.util.Objects;
import java.util.function.Function;
import java.util.function.Predicate;

import com.badlogic.gdx.utils.ObjectMap;

/**
 * Lightweight behavior tree for NPC logic. Leaves and composites are immutable behavior objects;
 * per-agent data lives in a {@link Blackboard}, so one tree can drive many NPCs.
 */
public final class BehaviorTree {
    public enum Status { SUCCESS, FAILURE, RUNNING }

    public static final class Blackboard {
        private final ObjectMap<String, Object> values = new ObjectMap<>();
        private float delta;

        public Blackboard put(String key, Object value) {
            values.put(key, value);
            return this;
        }

        public Object get(String key) {
            return values.get(key);
        }

        public boolean getBool(String key, boolean defaultValue) {
            Object value = values.get(key);
            return value instanceof Boolean b ? b : defaultValue;
        }

        public float getFloat(String key, float defaultValue) {
            Object value = values.get(key);
            return value instanceof Number n ? n.floatValue() : defaultValue;
        }

        public int getInt(String key, int defaultValue) {
            Object value = values.get(key);
            return value instanceof Number n ? n.intValue() : defaultValue;
        }

        public float delta() {
            return delta;
        }

        public void clear() {
            values.clear();
        }
    }

    @FunctionalInterface
    public interface Behavior {
        Status tick(Blackboard blackboard);

        default void reset() {
        }
    }

    private final Behavior root;
    private final Blackboard blackboard;
    private Status lastStatus = Status.FAILURE;

    public BehaviorTree(Behavior root) {
        this.root = Objects.requireNonNull(root, "root");
        this.blackboard = new Blackboard();
    }

    public BehaviorTree(Behavior root, Blackboard blackboard) {
        this.root = Objects.requireNonNull(root, "root");
        this.blackboard = Objects.requireNonNull(blackboard, "blackboard");
    }

    public Status tick(float delta) {
        if (delta < 0f || !Float.isFinite(delta)) throw new IllegalArgumentException("delta must be finite and >= 0");
        blackboard.delta = delta;
        lastStatus = root.tick(blackboard);
        return lastStatus;
    }

    public void reset() {
        root.reset();
        lastStatus = Status.FAILURE;
    }

    public Blackboard blackboard() {
        return blackboard;
    }

    public Status lastStatus() {
        return lastStatus;
    }

    public static Behavior success() {
        return bb -> Status.SUCCESS;
    }

    public static Behavior failure() {
        return bb -> Status.FAILURE;
    }

    public static Behavior condition(Predicate<Blackboard> predicate) {
        Objects.requireNonNull(predicate, "predicate");
        return bb -> predicate.test(bb) ? Status.SUCCESS : Status.FAILURE;
    }

    public static Behavior action(Function<Blackboard, Status> action) {
        Objects.requireNonNull(action, "action");
        return action::apply;
    }

    public static Behavior sequence(Behavior... children) {
        Behavior[] copy = children.clone();
        if (copy.length == 0) throw new IllegalArgumentException("sequence needs at least one child");
        return new Behavior() {
            @Override
            public Status tick(Blackboard bb) {
                for (Behavior child : copy) {
                    Status status = child.tick(bb);
                    if (status != Status.SUCCESS) return status;
                }
                return Status.SUCCESS;
            }

            @Override
            public void reset() {
                for (Behavior child : copy) child.reset();
            }
        };
    }

    public static Behavior selector(Behavior... children) {
        Behavior[] copy = children.clone();
        if (copy.length == 0) throw new IllegalArgumentException("selector needs at least one child");
        return new Behavior() {
            @Override
            public Status tick(Blackboard bb) {
                for (Behavior child : copy) {
                    Status status = child.tick(bb);
                    if (status != Status.FAILURE) return status;
                }
                return Status.FAILURE;
            }

            @Override
            public void reset() {
                for (Behavior child : copy) child.reset();
            }
        };
    }

    public static Behavior inverter(Behavior child) {
        Objects.requireNonNull(child, "child");
        return new Behavior() {
            @Override
            public Status tick(Blackboard bb) {
                Status status = child.tick(bb);
                if (status == Status.SUCCESS) return Status.FAILURE;
                if (status == Status.FAILURE) return Status.SUCCESS;
                return Status.RUNNING;
            }

            @Override
            public void reset() {
                child.reset();
            }
        };
    }

    /** Repeats a child until {@code times} successes, returning RUNNING between ticks. */
    public static Behavior repeat(Behavior child, int times) {
        if (times < 1) throw new IllegalArgumentException("times must be >= 1");
        return new Behavior() {
            private int completed;

            @Override
            public Status tick(Blackboard bb) {
                while (completed < times) {
                    Status status = child.tick(bb);
                    if (status == Status.RUNNING) return Status.RUNNING;
                    if (status == Status.FAILURE) return Status.FAILURE;
                    completed++;
                }
                return Status.SUCCESS;
            }

            @Override
            public void reset() {
                completed = 0;
                child.reset();
            }
        };
    }
}
