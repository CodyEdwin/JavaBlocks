package com.javablocks.core.net;

/** One client input command for a simulation tick. */
public record PlayerInput(int sequence, float moveX, float moveZ, float yaw, float dt,
                          float claimedX, float claimedY, float claimedZ) {
}
