package com.javablocks.core.ecs.components;

import com.javablocks.core.ecs.Component;
import com.javablocks.core.ecs.ComponentType;
import com.javablocks.core.math.Vec3;

/** Linear and angular velocity used by custom 3D physics and gameplay systems. */
public final class VelocityComponent implements Component {
    public static final ComponentType<VelocityComponent> TYPE = ComponentType.of(VelocityComponent.class);

    public final Vec3 linear = new Vec3();
    public final Vec3 angular = new Vec3();
    public float damping = 0.01f;
}
