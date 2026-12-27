package com.javablocks.core.ecs;

import com.badlogic.gdx.utils.Array;

/** Dense, id-indexed component storage owned by a {@link World}. */
final class ComponentStore<T extends Component> {
    private final ComponentType<T> type;
    final Array<T> data = new Array<>(false, 32);

    ComponentStore(ComponentType<T> type) {
        this.type = type;
    }

    ComponentType<T> type() {
        return type;
    }

    T get(int id) {
        return id >= 0 && id < data.size ? data.get(id) : null;
    }

    boolean has(int id) {
        return get(id) != null;
    }

    void set(int id, T component) {
        while (data.size <= id) data.add(null);
        data.set(id, component);
    }

    T remove(int id) {
        T old = get(id);
        if (existing(id)) data.set(id, null);
        return old;
    }

    private boolean existing(int id) {
        return id >= 0 && id < data.size;
    }
}
