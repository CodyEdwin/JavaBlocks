package com.javablocks.marketplace;

public record User(long id, String username, String displayName, String role, long createdAt) {
    public boolean hasRole(String... roles) {
        for (String role : roles) if (this.role.equals(role)) return true;
        return false;
    }
}
