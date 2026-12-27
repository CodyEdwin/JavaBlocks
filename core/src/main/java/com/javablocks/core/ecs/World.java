package com.javablocks.core.ecs;

import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.IntArray;
import com.badlogic.gdx.utils.ObjectMap;

/**
 * Generational entity/component world. Component storage is id-indexed and dense, queries are reusable,
 * and destroyed entity ids are recycled to keep memory stable in long-running games.
 */
public final class World {
    final Array<Entity> entities = new Array<>(false, 128);
    private final ObjectMap<ComponentType<?>, ComponentStore<?>> stores = new ObjectMap<>();
    private final Array<ComponentStore<?>> storeList = new Array<>(false, 16);
    private final IntArray generations = new IntArray();
    private final IntArray freeIds = new IntArray();
    private final Array<EntitySystem> systems = new Array<>(false, 8);

    public Entity createEntity() {
        int id;
        if (freeIds.size > 0) {
            id = freeIds.pop();
        } else {
            id = generations.size;
            generations.add(0);
        }
        int generation = generations.get(id) + 1;
        generations.set(id, generation);
        Entity entity = new Entity(this, id, generation, entities.size);
        entities.add(entity);
        return entity;
    }

    public boolean isAlive(Entity entity) {
        if (entity == null || entity.world != this || !entity.alive) return false;
        if (entity.id < 0 || entity.id >= generations.size) return false;
        if (generations.get(entity.id) != entity.generation) return false;
        return entity.denseIndex >= 0 && entity.denseIndex < entities.size && entities.get(entity.denseIndex) == entity;
    }

    public int entityCount() {
        return entities.size;
    }

    public int freeIdCount() {
        return freeIds.size;
    }

    @SuppressWarnings("unchecked")
    private <T extends Component> ComponentStore<T> store(ComponentType<T> type) {
        ComponentStore<?> store = stores.get(type);
        if (store == null) {
            store = new ComponentStore<>(type);
            stores.put(type, store);
            storeList.add(store);
        }
        return (ComponentStore<T>) store;
    }

    boolean hasStore(ComponentType<?> type) {
        return stores.containsKey(type);
    }

    Array<Entity> entitiesInternal() {
        return entities;
    }

    @SuppressWarnings("unchecked")
    private <T extends Component> ComponentStore<T> existingStore(ComponentType<T> type) {
        return (ComponentStore<T>) stores.get(type);
    }

    public <T extends Component> T get(Entity entity, ComponentType<T> type) {
        requireAlive(entity);
        ComponentStore<T> store = existingStore(type);
        return store == null ? null : store.get(entity.id);
    }

    public <T extends Component> boolean has(Entity entity, ComponentType<T> type) {
        return get(entity, type) != null;
    }

    public <T extends Component> void set(Entity entity, ComponentType<T> type, T component) {
        requireAlive(entity);
        if (component == null) {
            remove(entity, type);
            return;
        }
        store(type).set(entity.id, component);
    }

    public <T extends Component> T remove(Entity entity, ComponentType<T> type) {
        requireAlive(entity);
        ComponentStore<T> store = existingStore(type);
        return store == null ? null : store.remove(entity.id);
    }

    /** Destroys an entity, clears every component, and recycles its id. Safe to call twice. */
    public void destroyEntity(Entity entity) {
        if (entity == null || entity.world != this || !entity.alive) return;
        if (!isAlive(entity)) {
            entity.alive = false;
            return;
        }
        for (int i = 0; i < storeList.size; i++) {
            storeList.get(i).remove(entity.id);
        }
        int index = entity.denseIndex;
        Entity last = entities.pop();
        if (index < entities.size) {
            entities.set(index, last);
            last.denseIndex = index;
        }
        entity.alive = false;
        freeIds.add(entity.id);
    }

    public Query query(ComponentType<?>... types) {
        return new Query(this, types);
    }

    public void addSystem(EntitySystem system) {
        if (system == null) throw new IllegalArgumentException("system must not be null");
        int index = 0;
        while (index < systems.size && systems.get(index).priority() <= system.priority()) index++;
        systems.insert(index, system);
    }

    public boolean removeSystem(EntitySystem system) {
        return systems.removeValue(system, true);
    }

    public Array<EntitySystem> systems() {
        return systems;
    }

    /** Runs registered systems in priority order. */
    public void update(float delta) {
        int count = systems.size;
        for (int i = 0; i < count; i++) {
            systems.get(i).update(this, delta);
        }
    }

    /** Destroys all entities while keeping systems and storage capacity for reuse. */
    public void clear() {
        for (int i = entities.size - 1; i >= 0; i--) {
            destroyEntity(entities.get(i));
        }
    }

    private void requireAlive(Entity entity) {
        if (!isAlive(entity)) throw new IllegalStateException("Entity is not alive in this world: " + entity);
    }
}
