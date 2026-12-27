package com.javablocks.core.ecs;

import java.util.Iterator;
import java.util.NoSuchElementException;

import com.badlogic.gdx.utils.Array;

/**
 * Reusable query over entities that own every required component. Call {@link #refresh()} before iterating.
 */
public final class Query implements Iterable<Entity> {
    private final World world;
    private final ComponentType<?>[] types;
    private final Array<Entity> results = new Array<>(false, 64);
    private final EntityIterator iterator = new EntityIterator();

    Query(World world, ComponentType<?>[] types) {
        this.world = world;
        this.types = types.clone();
    }

    /** Re-evaluates the query against the current world state. */
    public Query refresh() {
        results.clear();
        int storeCount = types.length;
        for (int s = 0; s < storeCount; s++) {
            if (!world.hasStore(types[s])) return this;
        }
        Array<Entity> all = world.entitiesInternal();
        for (int i = 0; i < all.size; i++) {
            Entity e = all.get(i);
            if (matches(e)) results.add(e);
        }
        return this;
    }

    private boolean matches(Entity e) {
        for (int i = 0; i < types.length; i++) {
            if (!world.has(e, types[i])) return false;
        }
        return true;
    }

    public int size() {
        return results.size;
    }

    public boolean isEmpty() {
        return results.size == 0;
    }

    public Entity get(int index) {
        return results.get(index);
    }

    public int componentCount() {
        return types.length;
    }

    @Override
    public Iterator<Entity> iterator() {
        iterator.index = 0;
        return iterator;
    }

    private final class EntityIterator implements Iterator<Entity> {
        int index;

        @Override
        public boolean hasNext() {
            return index < results.size;
        }

        @Override
        public Entity next() {
            if (index >= results.size) throw new NoSuchElementException();
            return results.get(index++);
        }
    }
}
