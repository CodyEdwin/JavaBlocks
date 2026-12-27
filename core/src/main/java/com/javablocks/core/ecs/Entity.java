package com.javablocks.core.ecs;

/** Lightweight handle to an entity. Valid only while {@link #isAlive()} returns true. */
public final class Entity {
    final World world;
    final int id;
    final int generation;
    int denseIndex;
    boolean alive = true;

    Entity(World world, int id, int generation, int denseIndex) {
        this.world = world;
        this.id = id;
        this.generation = generation;
        this.denseIndex = denseIndex;
    }

    public int id() {
        return id;
    }

    public int generation() {
        return generation;
    }

    /** Stable 64-bit id combining generation and slot. */
    public long uid() {
        return ((long) generation << 32) | (id & 0xffffffffL);
    }

    public boolean isAlive() {
        return world.isAlive(this);
    }

    public <T extends Component> T get(ComponentType<T> type) {
        return world.get(this, type);
    }

    public <T extends Component> T require(ComponentType<T> type) {
        T component = world.get(this, type);
        if (component == null) {
            throw new IllegalStateException("Entity " + uid() + " has no component " + type.type().getSimpleName());
        }
        return component;
    }

    public <T extends Component> Entity set(ComponentType<T> type, T component) {
        world.set(this, type, component);
        return this;
    }

    public <T extends Component> boolean has(ComponentType<T> type) {
        return world.get(this, type) != null;
    }

    public <T extends Component> T remove(ComponentType<T> type) {
        return world.remove(this, type);
    }

    public void destroy() {
        world.destroyEntity(this);
    }

    @Override
    public String toString() {
        return "Entity{id=" + id + ", gen=" + generation + ", alive=" + alive + "}";
    }
}
