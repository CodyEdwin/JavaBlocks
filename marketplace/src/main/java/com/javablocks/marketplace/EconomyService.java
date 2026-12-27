package com.javablocks.marketplace;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;

/**
 * JavaBucks wallet ledger and revenue split rules. Every balance change writes an append-only
 * transaction row; purchases split 70% to creators and 30% to the platform.
 */
public final class EconomyService {
    public static final int SIGNUP_BONUS = 500;
    public static final int CREATOR_SHARE_PERCENT = 70;
    public static final int PLATFORM_SHARE_PERCENT = 30;

    public record Transaction(long id, long userId, int amount, String reason, String reference, long createdAt) {
    }

    public record RevenueSplit(int creatorShare, int platformShare) {
    }

    private final Database db;

    public EconomyService(Database db) {
        if (db == null) throw new IllegalArgumentException("db required");
        this.db = db.migrate();
    }

    public static RevenueSplit revenueSplit(int price) {
        if (price < 0) throw new MarketplaceException(MarketplaceException.Code.VALIDATION, "price must be >= 0");
        int creator = price * CREATOR_SHARE_PERCENT / 100;
        return new RevenueSplit(creator, price - creator);
    }

    public int balance(long userId) {
        Integer balance = db.queryOne("SELECT balance FROM wallets WHERE user_id = ?", rs -> rs.getInt(1), userId);
        if (balance == null) throw new MarketplaceException(MarketplaceException.Code.NOT_FOUND, "Wallet not found for user " + userId);
        return balance;
    }

    public int credit(long userId, int amount, String reason, String reference) {
        if (amount <= 0) throw new MarketplaceException(MarketplaceException.Code.VALIDATION, "credit amount must be > 0");
        return db.inTransaction(connection -> creditIn(connection, userId, amount, reason, reference, System.currentTimeMillis()));
    }

    public int debit(long userId, int amount, String reason, String reference) {
        if (amount <= 0) throw new MarketplaceException(MarketplaceException.Code.VALIDATION, "debit amount must be > 0");
        return db.inTransaction(connection -> debitIn(connection, userId, amount, reason, reference, System.currentTimeMillis()));
    }

    int debitIn(Connection connection, long userId, int amount, String reason, String reference, long nowMillis) throws SQLException {
        int updated = db.update(connection, "UPDATE wallets SET balance = balance - ?, updated_at = ? WHERE user_id = ? AND balance >= ?",
                amount, nowMillis, userId, amount);
        if (updated == 0) {
            if (db.queryOne(connection, "SELECT user_id FROM wallets WHERE user_id = ?", rs -> rs.getLong(1), userId) == null) {
                throw new MarketplaceException(MarketplaceException.Code.NOT_FOUND, "Wallet not found for user " + userId);
            }
            throw new MarketplaceException(MarketplaceException.Code.INSUFFICIENT_FUNDS, "Insufficient JavaBucks");
        }
        db.update(connection, "INSERT INTO wallet_transactions(user_id, amount, reason, reference, created_at) VALUES (?,?,?,?,?)",
                userId, -amount, reason, reference, nowMillis);
        return db.queryOne(connection, "SELECT balance FROM wallets WHERE user_id = ?", rs -> rs.getInt(1), userId);
    }

    int creditIn(Connection connection, long userId, int amount, String reason, String reference, long nowMillis) throws SQLException {
        int updated = db.update(connection, "UPDATE wallets SET balance = balance + ?, updated_at = ? WHERE user_id = ?",
                amount, nowMillis, userId);
        if (updated == 0) throw new MarketplaceException(MarketplaceException.Code.NOT_FOUND, "Wallet not found for user " + userId);
        db.update(connection, "INSERT INTO wallet_transactions(user_id, amount, reason, reference, created_at) VALUES (?,?,?,?,?)",
                userId, amount, reason, reference, nowMillis);
        return db.queryOne(connection, "SELECT balance FROM wallets WHERE user_id = ?", rs -> rs.getInt(1), userId);
    }

    public List<Transaction> history(long userId, int limit) {
        int capped = Math.max(1, Math.min(200, limit));
        return db.query("SELECT id, user_id, amount, reason, reference, created_at FROM wallet_transactions WHERE user_id = ? ORDER BY id DESC LIMIT ?",
                rs -> new Transaction(rs.getLong(1), rs.getLong(2), rs.getInt(3), rs.getString(4), rs.getString(5), rs.getLong(6)),
                userId, capped);
    }
}
