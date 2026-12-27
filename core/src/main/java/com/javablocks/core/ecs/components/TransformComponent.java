package com.javablocks.core.ecs.components;

import com.javablocks.core.ecs.Component;
import com.javablocks.core.ecs.ComponentType;
import com.javablocks.core.math.Transform3D;

/** Local transform data for pure ECS entities not backed by a {@code Node}. */
public final class TransformComponent implements Component {
    public static final ComponentType<TransformComponent> TYPE = ComponentType.of(TransformComponent.class);

    public final Transform3D local = new Transform3D();

    public TransformComponent() {
    }

    public TransformComponent(float x, float y, float z) {
        local.position.set(x, y, z);
    }
}
