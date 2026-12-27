package com.javablocks.marketplace;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Cloud save slots with AES-256-GCM encryption at rest, monotonic versions and per-player isolation.
 * The key is derived from a server-side secret; H2 never stores plaintext payloads.
 */
public final class CloudSaveService {
    public record CloudSave(long playerId, String slot, String payload, int version, long updatedAt) {
    }

    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final int MAX_PAYLOAD_CHARS = 1_000_000;

    private final Database db;
    private final SecretKeySpec key;
    private final SecureRandom random = new SecureRandom();

    public CloudSaveService(Database db, String secret) {
        if (db == null) throw new IllegalArgumentException("db required");
        if (secret == null || secret.length() < 8) throw new IllegalArgumentException("cloud save secret must be at least 8 characters");
        this.db = db.migrate();
        this.key = new SecretKeySpec(sha256(secret.getBytes(StandardCharsets.UTF_8)), "AES");
    }

    public CloudSave putSave(long playerId, String slot, String payload) {
        validateSlot(slot);
        if (payload == null) throw new MarketplaceException(MarketplaceException.Code.VALIDATION, "payload required");
        if (payload.length() > MAX_PAYLOAD_CHARS) throw new MarketplaceException(MarketplaceException.Code.VALIDATION, "payload too large");
        String encrypted = encrypt(payload);
        long now = System.currentTimeMillis();
        return db.inTransaction(connection -> {
            Integer currentVersion = db.queryOne(connection, "SELECT version FROM cloud_saves WHERE player_id = ? AND slot = ?",
                    rs -> rs.getInt(1), playerId, slot);
            int nextVersion = currentVersion == null ? 1 : currentVersion + 1;
            int updated = db.update(connection, "UPDATE cloud_saves SET payload = ?, version = ?, updated_at = ? WHERE player_id = ? AND slot = ?",
                    encrypted, nextVersion, now, playerId, slot);
            if (updated == 0) {
                db.update(connection, "INSERT INTO cloud_saves(player_id, slot, payload, version, updated_at) VALUES (?,?,?,?,?)",
                        playerId, slot, encrypted, nextVersion, now);
            }
            return new CloudSave(playerId, slot, payload, nextVersion, now);
        });
    }

    public CloudSave getSave(long playerId, String slot) {
        validateSlot(slot);
        String encrypted = db.queryOne("SELECT payload FROM cloud_saves WHERE player_id = ? AND slot = ?", rs -> rs.getString(1), playerId, slot);
        if (encrypted == null) return null;
        int version = db.queryOne("SELECT version FROM cloud_saves WHERE player_id = ? AND slot = ?", rs -> rs.getInt(1), playerId, slot);
        long updatedAt = db.queryOne("SELECT updated_at FROM cloud_saves WHERE player_id = ? AND slot = ?", rs -> rs.getLong(1), playerId, slot);
        return new CloudSave(playerId, slot, decrypt(encrypted), version, updatedAt);
    }

    public List<CloudSave> listSaves(long playerId) {
        return db.query("SELECT player_id, slot, payload, version, updated_at FROM cloud_saves WHERE player_id = ? ORDER BY slot",
                rs -> new CloudSave(rs.getLong(1), rs.getString(2), decrypt(rs.getString(3)), rs.getInt(4), rs.getLong(5)), playerId);
    }

    public boolean deleteSave(long playerId, String slot) {
        validateSlot(slot);
        return db.update("DELETE FROM cloud_saves WHERE player_id = ? AND slot = ?", playerId, slot) > 0;
    }

    private static void validateSlot(String slot) {
        if (slot == null || !slot.matches("[A-Za-z0-9_-]{1,32}")) {
            throw new MarketplaceException(MarketplaceException.Code.VALIDATION, "slot must be 1-32 letters, digits, '_' or '-'");
        }
    }

    private String encrypt(String plaintext) {
        try {
            byte[] iv = new byte[IV_BYTES];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            byte[] ciphertext = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            byte[] combined = new byte[iv.length + ciphertext.length];
            System.arraycopy(iv, 0, combined, 0, iv.length);
            System.arraycopy(ciphertext, 0, combined, iv.length, ciphertext.length);
            return Base64.getEncoder().encodeToString(combined);
        } catch (Exception e) {
            throw new IllegalStateException("Cloud save encryption failed", e);
        }
    }

    private String decrypt(String encoded) {
        try {
            byte[] combined = Base64.getDecoder().decode(encoded);
            if (combined.length <= IV_BYTES) throw new IllegalArgumentException("ciphertext too short");
            byte[] iv = java.util.Arrays.copyOfRange(combined, 0, IV_BYTES);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            return new String(cipher.doFinal(combined, IV_BYTES, combined.length - IV_BYTES), StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new IllegalStateException("Cloud save decryption failed", e);
        }
    }

    private static byte[] sha256(byte[] input) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(input);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
