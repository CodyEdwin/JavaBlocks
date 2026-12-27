package com.javablocks.core.net;

import com.javablocks.core.math.Vec3;

/** Mutable server/client view of a replicated entity. */
public final class NetworkEntity {
    private final int id;
    private final int ownerId;
    private final Vec3 position;
    private final Vec3 velocity;
    private float yaw;

    public NetworkEntity(int id, int ownerId, Vec3 position, Vec3 velocity, float yaw) {
        this.id = id;
        this.ownerId = ownerId;
        this.position = new Vec3(position);
        this.velocity = new Vec3(velocity);
        this.yaw = yaw;
    }

    public int id() {
        return id;
    }

    public int ownerId() {
        return ownerId;
    }

    public Vec3 position() {
        return position;
    }

    public Vec3 velocity() {
        return velocity;
    }

    public float yaw() {
        return yaw;
    }

    public void setYaw(float yaw) {
        this.yaw = yaw;
    }

    public EntityState state() {
        return new EntityState(id, ownerId, position.x, position.y, position.z, yaw, velocity.x, velocity.y, velocity.z);
    }

    public NetworkEntity copy() {
        return new NetworkEntity(id, ownerId, position, velocity, yaw);
    }

    @Override
    public String toString() {
        return "NetworkEntity{id=" + id + ", owner=" + ownerId + ", pos=" + position + ", yaw=" + yaw + "}";
    }
}
