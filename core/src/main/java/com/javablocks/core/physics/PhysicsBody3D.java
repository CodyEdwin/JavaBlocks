package com.javablocks.core.physics;

import com.javablocks.core.math.AABB;
import com.javablocks.core.math.Vec3;

/** Rigid body data for the pure-Java 3D physics / buoyancy solver. */
public final class PhysicsBody3D {
    final PhysicsWorld3D world;
    public final int id;
    public BodyType3D type;
    public Shape3D shape;
    public final Vec3 position = new Vec3();
    public final Vec3 velocity = new Vec3();
    public final Vec3 angularVelocity = new Vec3();
    public final Vec3 halfExtents = new Vec3(0.5f, 0.5f, 0.5f);
    public float radius = 0.5f;
    public float mass = 1f;
    public float inverseMass = 1f;
    public float restitution = 0.2f;
    public float friction = 0.5f;
    public float linearDamping = 0.01f;
    public float gravityScale = 1f;
    public boolean useGravity = true;
    public boolean onGround;
    public boolean sleeping;
    public int sleepFrames;
    public Object userData;
    final Vec3 pendingForce = new Vec3();
    final AABB bounds = new AABB();

    PhysicsBody3D(PhysicsWorld3D world, int id, BodyType3D type, Shape3D shape) {
        this.world = world;
        this.id = id;
        this.type = type;
        this.shape = shape;
    }

    public boolean isDynamic() {
        return type == BodyType3D.DYNAMIC;
    }

    public boolean isStatic() {
        return type == BodyType3D.STATIC || type == BodyType3D.KINEMATIC;
    }

    public void wake() {
        sleeping = false;
        sleepFrames = 0;
    }

    public void applyImpulse(float x, float y, float z) {
        if (!isDynamic()) return;
        wake();
        velocity.x += x * inverseMass;
        velocity.y += y * inverseMass;
        velocity.z += z * inverseMass;
    }

    public void applyImpulse(Vec3 impulse) {
        applyImpulse(impulse.x, impulse.y, impulse.z);
    }

    public void applyForce(float x, float y, float z) {
        if (!isDynamic()) return;
        wake();
        pendingForce.add(x, y, z);
    }

    public void applyForce(Vec3 force) {
        applyForce(force.x, force.y, force.z);
    }

    /** Recomputes and returns the world-space axis-aligned bounds (internal reusable instance). */
    public AABB getBounds() {
        world.updateBounds(this);
        return bounds;
    }

    public AABB copyBounds() {
        return getBounds().cpy();
    }

    void setBlocking(float value) {
        if (value >= 0f && value <= 1f) {
            friction = value;
        } else {
            throw new IllegalArgumentException("friction must be in [0,1]");
        }
    }
}
