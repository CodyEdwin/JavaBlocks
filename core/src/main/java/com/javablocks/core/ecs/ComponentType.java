package com.javablocks.core.ecs;

import com.badlogic.gdx.utils.ObjectMap;

/** Type-safe, interned handle for a component class. */
public final class ComponentType<T extends Component> {
    private static final ObjectMap<Class<?>, ComponentType<?>> CACHE = new ObjectMap<>();

    private final Class<T> type;

    private ComponentType(Class<T> type) {
        this.type = type;
    }

    @SuppressWarnings("unchecked")
    public static synchronized <T extends Component> ComponentType<T> of(Class<T> type) {
        ComponentType<?> existing = CACHE.get(type);
        if (existing == null) {
            existing = new ComponentType<>(type);
            CACHE.put(type, existing);
        }
        return (ComponentType<T>) existing;
    }

    public Class<T> type() {
        return type;
    }

    @Override
    public String toString() {
        return "ComponentType(" + type.getSimpleName() + ")";
    }
}
