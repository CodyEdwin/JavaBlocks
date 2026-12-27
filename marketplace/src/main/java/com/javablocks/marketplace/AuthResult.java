package com.javablocks.marketplace;

public record AuthResult(String token, User user, long expiresAt) {
}
