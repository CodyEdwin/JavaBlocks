package com.javablocks.marketplace;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

import com.javablocks.core.net.ChatSanitizer;

/**
 * Social graph, private messaging with block enforcement, friend requests and small parties.
 * Messages pass through the core chat sanitizer before storage.
 */
public final class SocialService {
    public record FriendRequest(long fromUserId, long toUserId, String status, long createdAt) {
    }

    public record SocialMessage(long id, long senderId, long recipientId, String body, long createdAt) {
    }

    public record Party(long id, long leaderId, List<Long> members, long createdAt) {
    }

    public static final int MAX_PARTY_SIZE = 8;

    private final Database db;
    private final AuthService auth;

    public SocialService(Database db, AuthService auth) {
        if (db == null || auth == null) throw new IllegalArgumentException("db and auth required");
        this.db = db.migrate();
        this.auth = auth;
    }

    public FriendRequest sendFriendRequest(long fromUserId, long toUserId) {
        if (fromUserId == toUserId) throw new MarketplaceException(MarketplaceException.Code.VALIDATION, "Cannot friend yourself");
        auth.requireUser(fromUserId);
        auth.requireUser(toUserId);
        if (isBlockedEitherWay(fromUserId, toUserId)) {
            throw new MarketplaceException(MarketplaceException.Code.FORBIDDEN, "Friend request blocked");
        }
        if (areFriends(fromUserId, toUserId)) throw new MarketplaceException(MarketplaceException.Code.CONFLICT, "Already friends");
        long now = System.currentTimeMillis();
        FriendRequest reverse = db.queryOne("SELECT from_user, to_user, status, created_at FROM friend_requests WHERE from_user = ? AND to_user = ?",
                SocialService::mapRequest, toUserId, fromUserId);
        if (reverse != null && "PENDING".equals(reverse.status())) {
            // Mutual request: accept immediately.
            return acceptFriendRequest(toUserId, fromUserId);
        }
        FriendRequest existing = db.queryOne("SELECT from_user, to_user, status, created_at FROM friend_requests WHERE from_user = ? AND to_user = ?",
                SocialService::mapRequest, fromUserId, toUserId);
        if (existing != null && "PENDING".equals(existing.status())) return existing;
        db.inTransaction(connection -> {
            db.update(connection, "DELETE FROM friend_requests WHERE from_user = ? AND to_user = ?", fromUserId, toUserId);
            db.update(connection, "INSERT INTO friend_requests(from_user, to_user, status, created_at) VALUES (?,?,?,?)",
                    fromUserId, toUserId, "PENDING", now);
            return null;
        });
        return new FriendRequest(fromUserId, toUserId, "PENDING", now);
    }

    public FriendRequest acceptFriendRequest(long fromUserId, long toUserId) {
        FriendRequest request = db.queryOne("SELECT from_user, to_user, status, created_at FROM friend_requests WHERE from_user = ? AND to_user = ?",
                SocialService::mapRequest, fromUserId, toUserId);
        if (request == null || !"PENDING".equals(request.status())) {
            throw new MarketplaceException(MarketplaceException.Code.NOT_FOUND, "No pending friend request");
        }
        long now = System.currentTimeMillis();
        long a = Math.min(fromUserId, toUserId);
        long b = Math.max(fromUserId, toUserId);
        db.inTransaction(connection -> {
            if (db.queryOne(connection, "SELECT user_a FROM friendships WHERE user_a = ? AND user_b = ?", rs -> rs.getLong(1), a, b) == null) {
                db.update(connection, "INSERT INTO friendships(user_a, user_b, created_at) VALUES (?,?,?)", a, b, now);
            }
            db.update(connection, "UPDATE friend_requests SET status = 'ACCEPTED' WHERE from_user = ? AND to_user = ?", fromUserId, toUserId);
            return null;
        });
        return new FriendRequest(fromUserId, toUserId, "ACCEPTED", request.createdAt());
    }

    public List<Long> friends(long userId) {
        return db.query("""
                SELECT CASE WHEN user_a = ? THEN user_b ELSE user_a END AS friend_id
                FROM friendships WHERE user_a = ? OR user_b = ? ORDER BY friend_id
                """, rs -> rs.getLong(1), userId, userId, userId);
    }

    public boolean areFriends(long a, long b) {
        long lo = Math.min(a, b), hi = Math.max(a, b);
        Integer count = db.queryOne("SELECT COUNT(*) FROM friendships WHERE user_a = ? AND user_b = ?", rs -> rs.getInt(1), lo, hi);
        return count != null && count > 0;
    }

    public void block(long userId, long blockedId) {
        if (userId == blockedId) throw new MarketplaceException(MarketplaceException.Code.VALIDATION, "Cannot block yourself");
        auth.requireUser(userId);
        auth.requireUser(blockedId);
        long now = System.currentTimeMillis();
        long lo = Math.min(userId, blockedId), hi = Math.max(userId, blockedId);
        db.inTransaction(connection -> {
            int exists = db.queryOne(connection, "SELECT COUNT(*) FROM blocked_users WHERE user_id = ? AND blocked_id = ?", rs -> rs.getInt(1), userId, blockedId);
            if (exists == 0) {
                db.update(connection, "INSERT INTO blocked_users(user_id, blocked_id, created_at) VALUES (?,?,?)", userId, blockedId, now);
            }
            db.update(connection, "DELETE FROM friendships WHERE user_a = ? AND user_b = ?", lo, hi);
            db.update(connection, "DELETE FROM friend_requests WHERE (from_user = ? AND to_user = ?) OR (from_user = ? AND to_user = ?)",
                    userId, blockedId, blockedId, userId);
            return null;
        });
    }

    public void unblock(long userId, long blockedId) {
        db.update("DELETE FROM blocked_users WHERE user_id = ? AND blocked_id = ?", userId, blockedId);
    }

    public boolean isBlockedEitherWay(long a, long b) {
        Integer count = db.queryOne("""
                SELECT COUNT(*) FROM blocked_users WHERE (user_id = ? AND blocked_id = ?) OR (user_id = ? AND blocked_id = ?)
                """, rs -> rs.getInt(1), a, b, b, a);
        return count != null && count > 0;
    }

    public SocialMessage sendMessage(long senderId, long recipientId, String text) {
        if (senderId == recipientId) throw new MarketplaceException(MarketplaceException.Code.VALIDATION, "Cannot message yourself");
        auth.requireUser(senderId);
        auth.requireUser(recipientId);
        if (isBlockedEitherWay(senderId, recipientId)) {
            throw new MarketplaceException(MarketplaceException.Code.FORBIDDEN, "Messaging is blocked between these users");
        }
        String sanitized = ChatSanitizer.sanitizeMessage(text);
        if (sanitized.isEmpty()) throw new MarketplaceException(MarketplaceException.Code.VALIDATION, "Message is empty");
        long now = System.currentTimeMillis();
        long id = db.inTransaction(connection -> db.insert(connection,
                "INSERT INTO social_messages(sender_id, recipient_id, body, created_at) VALUES (?,?,?,?)",
                senderId, recipientId, sanitized, now));
        return new SocialMessage(id, senderId, recipientId, sanitized, now);
    }

    public List<SocialMessage> messagesBetween(long a, long b) {
        return db.query("""
                SELECT id, sender_id, recipient_id, body, created_at FROM social_messages
                WHERE (sender_id = ? AND recipient_id = ?) OR (sender_id = ? AND recipient_id = ?) ORDER BY id
                """, rs -> new SocialMessage(rs.getLong(1), rs.getLong(2), rs.getLong(3), rs.getString(4), rs.getLong(5)), a, b, b, a);
    }

    public Party createParty(long leaderId) {
        auth.requireUser(leaderId);
        long now = System.currentTimeMillis();
        long id = db.inTransaction(connection -> {
            long partyId = db.insert(connection, "INSERT INTO parties(leader_id, created_at) VALUES (?,?)", leaderId, now);
            db.update(connection, "INSERT INTO party_members(party_id, user_id, joined_at) VALUES (?,?,?)", partyId, leaderId, now);
            return partyId;
        });
        return party(id);
    }

    public Party joinParty(long partyId, long userId) {
        Party party = party(partyId);
        auth.requireUser(userId);
        if (party.members().contains(userId)) return party;
        if (party.members().size() >= MAX_PARTY_SIZE) throw new MarketplaceException(MarketplaceException.Code.CONFLICT, "Party is full");
        if (isBlockedEitherWay(party.leaderId(), userId)) throw new MarketplaceException(MarketplaceException.Code.FORBIDDEN, "Cannot join this party");
        db.update("INSERT INTO party_members(party_id, user_id, joined_at) VALUES (?,?,?)", partyId, userId, System.currentTimeMillis());
        return party(partyId);
    }

    /** Removes a member and returns the updated party, or null when the last member left. */
    public Party leaveParty(long partyId, long userId) {
        Party party = party(partyId);
        if (!party.members().contains(userId)) throw new MarketplaceException(MarketplaceException.Code.NOT_FOUND, "Not a party member");
        db.inTransaction(connection -> {
            db.update(connection, "DELETE FROM party_members WHERE party_id = ? AND user_id = ?", partyId, userId);
            List<Long> remaining = db.query(connection, "SELECT user_id FROM party_members WHERE party_id = ? ORDER BY joined_at, user_id", rs -> rs.getLong(1), partyId);
            if (remaining.isEmpty()) {
                db.update(connection, "DELETE FROM parties WHERE id = ?", partyId);
            } else if (party.leaderId() == userId) {
                db.update(connection, "UPDATE parties SET leader_id = ? WHERE id = ?", remaining.get(0), partyId);
            }
            return null;
        });
        return findParty(partyId);
    }

    public Party findParty(long partyId) {
        long[] header = db.queryOne("SELECT id, leader_id, created_at FROM parties WHERE id = ?",
                rs -> new long[]{rs.getLong(1), rs.getLong(2), rs.getLong(3)}, partyId);
        if (header == null) return null;
        List<Long> members = db.query("SELECT user_id FROM party_members WHERE party_id = ? ORDER BY joined_at, user_id", rs -> rs.getLong(1), partyId);
        return new Party(header[0], header[1], members, header[2]);
    }

    public Party party(long partyId) {
        Party party = findParty(partyId);
        if (party == null) throw new MarketplaceException(MarketplaceException.Code.NOT_FOUND, "Party not found: " + partyId);
        return party;
    }

    private static FriendRequest mapRequest(ResultSet rs) throws SQLException {
        return new FriendRequest(rs.getLong(1), rs.getLong(2), rs.getString(3), rs.getLong(4));
    }
}
