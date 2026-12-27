package com.javablocks.core.net;

/** Serializable replicated entity state (immutable; value equality drives delta compression). */
public record EntityState(int id, int ownerId, float x, float y, float z, float yaw,
                          float vx, float vy, float vz) {
}
