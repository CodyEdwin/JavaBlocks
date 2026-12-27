package com.javablocks.marketplace;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Human moderation queue with automatic text policy checks and SHA-256 duplicate-content
 * fingerprinting. New listings are queued for review; moderators approve or reject them.
 */
public final class ModerationService {
    public record ModerationItem(long id, String contentType, long contentId, long reporterId, String reason,
                                 String status, long createdAt) {
    }

    public record ScanResult(boolean allowed, String reason) {
    }

    private static final Pattern PROHIBITED = Pattern.compile("\\b(scam|scams|malware|keylogger|phishing|stolen|hacktool|exploit)\\b");

    private final Database db;
    private final MarketplaceService marketplace;

    public ModerationService(Database db, MarketplaceService marketplace) {
        if (db == null || marketplace == null) throw new IllegalArgumentException("db and marketplace required");
        this.db = db.migrate();
        this.marketplace = marketplace;
    }

    public static ScanResult scanListingText(String text) {
        if (text == null) return new ScanResult(true, "");
        Matcher matcher = PROHIBITED.matcher(text.toLowerCase(Locale.ROOT));
        if (matcher.find()) return new ScanResult(false, "prohibited term '" + matcher.group(1) + "'");
        return new ScanResult(true, "");
    }

    /** Queues a listing for moderation; policy violations are auto-rejected without human review. */
    public ModerationItem submitListing(long listingId, long reporterId) {
        MarketplaceService.Listing listing = marketplace.listingForModeration(listingId);
        ScanResult scan = scanListingText(listing.title() + " " + listing.description() + " " + listing.tags());
        long now = System.currentTimeMillis();
        if (!scan.allowed()) {
            marketplace.updateStatus(listingId, MarketplaceService.STATUS_REJECTED);
            long id = db.inTransaction(connection -> db.insert(connection,
                    "INSERT INTO moderation_queue(content_type, content_id, reporter_id, reason, status, created_at) VALUES (?,?,?,?,?,?)",
                    "listing", listingId, reporterId, "Policy violation: " + scan.reason(), "AUTO_REJECTED", now));
            return requireItem(id);
        }
        long id = db.inTransaction(connection -> db.insert(connection,
                "INSERT INTO moderation_queue(content_type, content_id, reporter_id, reason, status, created_at) VALUES (?,?,?,?,?,?)",
                "listing", listingId, reporterId, "New listing awaiting review", "OPEN", now));
        return requireItem(id);
    }

    public List<ModerationItem> queue() {
        return db.query("SELECT id, content_type, content_id, reporter_id, reason, status, created_at FROM moderation_queue WHERE status = 'OPEN' ORDER BY id",
                ModerationService::mapItem);
    }

    public ModerationItem findItem(long id) {
        return db.queryOne("SELECT id, content_type, content_id, reporter_id, reason, status, created_at FROM moderation_queue WHERE id = ?",
                ModerationService::mapItem, id);
    }

    public ModerationItem requireItem(long id) {
        ModerationItem item = findItem(id);
        if (item == null) throw new MarketplaceException(MarketplaceException.Code.NOT_FOUND, "Moderation item not found: " + id);
        return item;
    }

    /** Resolves an open queue item and approves/rejects the underlying listing. */
    public ModerationItem moderate(long itemId, long moderatorId, boolean approve, String notes) {
        ModerationItem item = requireItem(itemId);
        if (!"OPEN".equals(item.status())) {
            throw new MarketplaceException(MarketplaceException.Code.CONFLICT, "Moderation item is already resolved");
        }
        String resolvedStatus = approve ? "APPROVED" : "REJECTED";
        db.inTransaction(connection -> {
            if ("listing".equals(item.contentType())) {
                db.update(connection, "UPDATE listings SET status = ? WHERE id = ?",
                        approve ? MarketplaceService.STATUS_APPROVED : MarketplaceService.STATUS_REJECTED, item.contentId());
            }
            String reason = item.reason();
            if (notes != null && !notes.isBlank()) reason = reason + " | moderator: " + notes.trim();
            db.update(connection, "UPDATE moderation_queue SET status = ?, reason = ? WHERE id = ?", resolvedStatus, reason, itemId);
            return null;
        });
        return requireItem(itemId);
    }

    /**
     * Registers a SHA-256 fingerprint for duplicate/IP detection. Returns false when another listing
     * already owns the same content hash.
     */
    public boolean registerFingerprint(long listingId, byte[] content) {
        if (content == null || content.length == 0) throw new MarketplaceException(MarketplaceException.Code.VALIDATION, "content required");
        marketplace.requireListing(listingId);
        String hash = sha256(content);
        Long existing = db.queryOne("SELECT listing_id FROM content_fingerprints WHERE hash = ?", rs -> rs.getLong(1), hash);
        if (existing != null) return existing == listingId;
        db.update("INSERT INTO content_fingerprints(hash, listing_id, created_at) VALUES (?,?,?)", hash, listingId, System.currentTimeMillis());
        return true;
    }

    public static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private static ModerationItem mapItem(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new ModerationItem(rs.getLong(1), rs.getString(2), rs.getLong(3), rs.getLong(4), rs.getString(5), rs.getString(6), rs.getLong(7));
    }
}
