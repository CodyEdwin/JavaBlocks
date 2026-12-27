package com.javablocks.marketplace;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Marketplace catalog, search, recommendations, purchases, ratings and creator revenue analytics.
 * Purchases are atomic: buyer debit, 70% creator credit and purchase row commit or roll back together.
 */
public final class MarketplaceService {
    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_APPROVED = "APPROVED";
    public static final String STATUS_REJECTED = "REJECTED";
    public static final String STATUS_DELISTED = "DELISTED";
    private static final Set<String> ASSET_TYPES = Set.of("MODEL", "SCRIPT", "ANIMATION", "AUDIO", "GAME_PASS", "AVATAR_ITEM");
    private static final String LISTING_COLUMNS = "id, creator_id, title, description, category, asset_type, price, status, rating_sum, rating_count, downloads, tags, created_at";

    public record Listing(long id, long creatorId, String title, String description, String category, String assetType,
                          int price, String status, double ratingAverage, int ratingCount, long downloads,
                          String tags, long createdAt) {
    }

    public record Review(long listingId, long userId, String username, int rating, String text, long createdAt) {
    }

    public record PurchaseResult(long purchaseId, long listingId, long buyerId, int price, int creatorShare,
                                 int platformShare, int buyerBalanceAfter) {
    }

    public record ListingQuery(String text, String category, String assetType, Integer maxPrice, Double minRating,
                               String sort, int limit) {
        public ListingQuery() {
            this(null, null, null, null, null, "newest", 50);
        }
    }

    public record CreatorDashboard(long listingCount, long totalDownloads, int totalSales, int grossRevenue, int netRevenue) {
    }

    private final Database db;
    private final EconomyService economy;

    public MarketplaceService(Database db, EconomyService economy) {
        if (db == null || economy == null) throw new IllegalArgumentException("db and economy required");
        this.db = db.migrate();
        this.economy = economy;
    }

    public Listing createListing(long creatorId, String title, String description, String category, String assetType,
                                 int price, String tags) {
        if (title == null || title.trim().length() < 3 || title.trim().length() > 80) {
            throw new MarketplaceException(MarketplaceException.Code.VALIDATION, "title must be 3-80 characters");
        }
        String desc = description == null ? "" : description.trim();
        if (desc.length() > 2000) throw new MarketplaceException(MarketplaceException.Code.VALIDATION, "description too long");
        if (category == null || category.isBlank() || category.length() > 32) {
            throw new MarketplaceException(MarketplaceException.Code.VALIDATION, "category required (max 32 chars)");
        }
        String type = assetType == null ? "" : assetType.trim().toUpperCase(Locale.ROOT);
        if (!ASSET_TYPES.contains(type)) {
            throw new MarketplaceException(MarketplaceException.Code.VALIDATION, "assetType must be one of " + ASSET_TYPES);
        }
        if (price < 0 || price > 100_000) throw new MarketplaceException(MarketplaceException.Code.VALIDATION, "price must be 0..100000");
        String normalizedTags = tags == null ? "" : tags.trim().toLowerCase(Locale.ROOT).replaceAll("\\s*,\\s*", ",");
        if (normalizedTags.length() > 200) throw new MarketplaceException(MarketplaceException.Code.VALIDATION, "tags too long");
        long now = System.currentTimeMillis();
        long id = db.inTransaction(connection -> db.insert(connection,
                "INSERT INTO listings(creator_id, title, description, category, asset_type, price, status, tags, created_at) VALUES (?,?,?,?,?,?,?,?,?)",
                creatorId, title.trim(), desc, category.trim(), type, price, STATUS_PENDING, normalizedTags, now));
        return requireListing(id);
    }

    public Listing requireListing(long listingId) {
        Listing listing = findListing(listingId);
        if (listing == null) throw new MarketplaceException(MarketplaceException.Code.NOT_FOUND, "Listing not found: " + listingId);
        return listing;
    }

    public Listing findListing(long listingId) {
        return db.queryOne("SELECT " + LISTING_COLUMNS + " FROM listings WHERE id = ?", MarketplaceService::mapListing, listingId);
    }

    private Listing requireListing(Connection connection, long listingId) throws SQLException {
        Listing listing = db.queryOne(connection, "SELECT " + LISTING_COLUMNS + " FROM listings WHERE id = ?", MarketplaceService::mapListing, listingId);
        if (listing == null) throw new MarketplaceException(MarketplaceException.Code.NOT_FOUND, "Listing not found: " + listingId);
        return listing;
    }

    public Listing updateStatus(long listingId, String status) {
        if (!Set.of(STATUS_PENDING, STATUS_APPROVED, STATUS_REJECTED, STATUS_DELISTED).contains(status)) {
            throw new MarketplaceException(MarketplaceException.Code.VALIDATION, "Unknown listing status: " + status);
        }
        requireListing(listingId);
        db.update("UPDATE listings SET status = ? WHERE id = ?", status, listingId);
        return requireListing(listingId);
    }

    /** Public catalog search: only APPROVED listings are visible, with filtering, sorting and limit. */
    public List<Listing> search(ListingQuery query) {
        ListingQuery q = query == null ? new ListingQuery() : query;
        StringBuilder sql = new StringBuilder("SELECT " + LISTING_COLUMNS + " FROM listings WHERE status = ?");
        List<Object> params = new ArrayList<>();
        params.add(STATUS_APPROVED);
        if (q.text() != null && !q.text().isBlank()) {
            String like = "%" + q.text().trim().toLowerCase(Locale.ROOT) + "%";
            sql.append(" AND (LOWER(title) LIKE ? OR LOWER(description) LIKE ? OR LOWER(tags) LIKE ? OR LOWER(category) LIKE ?)");
            params.add(like);
            params.add(like);
            params.add(like);
            params.add(like);
        }
        if (q.category() != null && !q.category().isBlank()) {
            sql.append(" AND LOWER(category) = ?");
            params.add(q.category().trim().toLowerCase(Locale.ROOT));
        }
        if (q.assetType() != null && !q.assetType().isBlank()) {
            sql.append(" AND asset_type = ?");
            params.add(q.assetType().trim().toUpperCase(Locale.ROOT));
        }
        if (q.maxPrice() != null) {
            if (q.maxPrice() < 0) throw new MarketplaceException(MarketplaceException.Code.VALIDATION, "maxPrice must be >= 0");
            sql.append(" AND price <= ?");
            params.add(q.maxPrice());
        }
        List<Listing> results = new ArrayList<>(db.query(sql.toString(), MarketplaceService::mapListing, params.toArray()));
        if (q.minRating() != null) {
            double min = q.minRating();
            results.removeIf(listing -> listing.ratingAverage() + 1.0e-9 < min);
        }
        String sort = q.sort() == null || q.sort().isBlank() ? "newest" : q.sort().trim().toLowerCase(Locale.ROOT);
        Comparator<Listing> comparator = switch (sort) {
            case "price_asc" -> Comparator.comparingInt(Listing::price).thenComparing(Listing::id);
            case "price_desc" -> Comparator.comparingInt(Listing::price).reversed().thenComparing(Listing::id);
            case "rating" -> Comparator.comparingDouble(Listing::ratingAverage).reversed()
                    .thenComparing(Comparator.comparingInt(Listing::ratingCount).reversed()).thenComparing(Listing::id);
            case "downloads" -> Comparator.comparingLong(Listing::downloads).reversed().thenComparing(Listing::id);
            case "trending" -> Comparator.comparingDouble(MarketplaceService::trendingScore).reversed().thenComparing(Listing::id);
            case "newest" -> Comparator.comparingLong(Listing::createdAt).reversed().thenComparing(Listing::id);
            default -> throw new MarketplaceException(MarketplaceException.Code.VALIDATION, "Unknown sort: " + sort);
        };
        results.sort(comparator);
        int limit = Math.max(1, Math.min(100, q.limit()));
        if (limit < results.size()) return List.copyOf(results.subList(0, limit));
        return List.copyOf(results);
    }

    private static double trendingScore(Listing listing) {
        return listing.downloads() + listing.ratingAverage() * 50.0 + Math.log1p(listing.downloads()) * 10.0;
    }

    public PurchaseResult purchase(long listingId, long buyerId) {
        return db.inTransaction(connection -> {
            Listing listing = requireListing(connection, listingId);
            if (!STATUS_APPROVED.equals(listing.status())) {
                throw new MarketplaceException(MarketplaceException.Code.CONFLICT, "Listing is not available for purchase");
            }
            if (listing.creatorId() == buyerId) {
                throw new MarketplaceException(MarketplaceException.Code.VALIDATION, "Creators cannot purchase their own listing");
            }
            if (hasPurchased(connection, listingId, buyerId)) {
                throw new MarketplaceException(MarketplaceException.Code.CONFLICT, "Listing already purchased");
            }
            EconomyService.RevenueSplit split = EconomyService.revenueSplit(listing.price());
            long now = System.currentTimeMillis();
            int buyerBalance;
            if (listing.price() > 0) {
                buyerBalance = economy.debitIn(connection, buyerId, listing.price(), "purchase", "listing:" + listingId, now);
            } else {
                buyerBalance = balance(connection, buyerId);
            }
            if (split.creatorShare() > 0) {
                economy.creditIn(connection, listing.creatorId(), split.creatorShare(), "creator_revenue", "listing:" + listingId, now);
            }
            long purchaseId = db.insert(connection, "INSERT INTO purchases(listing_id, buyer_id, price, creator_share, platform_share, created_at) VALUES (?,?,?,?,?,?)",
                    listingId, buyerId, listing.price(), split.creatorShare(), split.platformShare(), now);
            db.update(connection, "UPDATE listings SET downloads = downloads + 1 WHERE id = ?", listingId);
            return new PurchaseResult(purchaseId, listingId, buyerId, listing.price(), split.creatorShare(), split.platformShare(), buyerBalance);
        });
    }

    private int balance(Connection connection, long userId) throws SQLException {
        Integer balance = db.queryOne(connection, "SELECT balance FROM wallets WHERE user_id = ?", rs -> rs.getInt(1), userId);
        if (balance == null) throw new MarketplaceException(MarketplaceException.Code.NOT_FOUND, "Wallet not found for user " + userId);
        return balance;
    }

    public boolean hasPurchased(long listingId, long userId) {
        Integer count = db.queryOne("SELECT COUNT(*) FROM purchases WHERE listing_id = ? AND buyer_id = ?", rs -> rs.getInt(1), listingId, userId);
        return count != null && count > 0;
    }

    private boolean hasPurchased(Connection connection, long listingId, long userId) throws SQLException {
        Integer count = db.queryOne(connection, "SELECT COUNT(*) FROM purchases WHERE listing_id = ? AND buyer_id = ?", rs -> rs.getInt(1), listingId, userId);
        return count != null && count > 0;
    }

    public List<Long> purchasedListingIds(long userId) {
        return db.query("SELECT listing_id FROM purchases WHERE buyer_id = ? ORDER BY id DESC", rs -> rs.getLong(1), userId);
    }

    /** Ratings are restricted to buyers; one rating per buyer per listing (upsert). */
    public Listing rateListing(long listingId, long userId, int rating, String review) {
        if (rating < 1 || rating > 5) throw new MarketplaceException(MarketplaceException.Code.VALIDATION, "rating must be 1..5");
        String text = review == null ? "" : review.trim();
        if (text.length() > 500) throw new MarketplaceException(MarketplaceException.Code.VALIDATION, "review too long");
        Listing listing = requireListing(listingId);
        if (listing.creatorId() == userId) {
            throw new MarketplaceException(MarketplaceException.Code.VALIDATION, "Creators cannot rate their own listing");
        }
        if (!hasPurchased(listingId, userId)) {
            throw new MarketplaceException(MarketplaceException.Code.FORBIDDEN, "Only buyers can rate a listing");
        }
        long now = System.currentTimeMillis();
        db.inTransaction(connection -> {
            int updated = db.update(connection, "UPDATE ratings SET rating = ?, review = ?, created_at = ? WHERE listing_id = ? AND user_id = ?",
                    rating, text, now, listingId, userId);
            if (updated == 0) {
                db.update(connection, "INSERT INTO ratings(listing_id, user_id, rating, review, created_at) VALUES (?,?,?,?,?)",
                        listingId, userId, rating, text, now);
            }
            int sum = db.queryOne(connection, "SELECT COALESCE(SUM(rating),0) FROM ratings WHERE listing_id = ?", rs -> rs.getInt(1), listingId);
            int count = db.queryOne(connection, "SELECT COUNT(*) FROM ratings WHERE listing_id = ?", rs -> rs.getInt(1), listingId);
            db.update(connection, "UPDATE listings SET rating_sum = ?, rating_count = ? WHERE id = ?", sum, count, listingId);
            return null;
        });
        return requireListing(listingId);
    }

    public List<Review> reviews(long listingId) {
        requireListing(listingId);
        return db.query("""
                SELECT r.listing_id, r.user_id, u.username, r.rating, r.review, r.created_at
                FROM ratings r JOIN users u ON u.id = r.user_id WHERE r.listing_id = ? ORDER BY r.created_at DESC, r.user_id
                """, rs -> new Review(rs.getLong(1), rs.getLong(2), rs.getString(3), rs.getInt(4), rs.getString(5), rs.getLong(6)), listingId);
    }

    public Listing recordDownload(long listingId) {
        requireListing(listingId);
        db.update("UPDATE listings SET downloads = downloads + 1 WHERE id = ?", listingId);
        return requireListing(listingId);
    }

    /** Content-based-ish recommendations from purchase categories and tags, rating and popularity. */
    public List<Listing> recommendations(long userId, int limit) {
        Set<Long> purchased = new HashSet<>(purchasedListingIds(userId));
        Map<String, Integer> categoryAffinity = new HashMap<>();
        Set<String> tagAffinity = new HashSet<>();
        for (long id : purchased) {
            Listing listing = findListing(id);
            if (listing == null) continue;
            categoryAffinity.merge(listing.category(), 1, Integer::sum);
            for (String tag : listing.tags().split(",")) if (!tag.isBlank()) tagAffinity.add(tag);
        }
        List<Listing> candidates = new ArrayList<>();
        for (Listing listing : search(new ListingQuery(null, null, null, null, null, "newest", 100))) {
            if (!purchased.contains(listing.id())) candidates.add(listing);
        }
        Map<Long, Double> scores = new HashMap<>();
        for (Listing listing : candidates) {
            double score = listing.ratingAverage() * 2.5 + Math.log1p(listing.downloads()) * 0.8
                    + categoryAffinity.getOrDefault(listing.category(), 0) * 1.5;
            for (String tag : listing.tags().split(",")) if (tagAffinity.contains(tag)) score += 0.9;
            scores.put(listing.id(), score);
        }
        candidates.sort(Comparator.comparingDouble((Listing l) -> scores.get(l.id())).reversed().thenComparing(Listing::id));
        int capped = Math.max(1, Math.min(50, limit));
        return List.copyOf(candidates.subList(0, Math.min(capped, candidates.size())));
    }

    public CreatorDashboard creatorDashboard(long creatorId) {
        Long[] stats = db.queryOne("""
                SELECT COUNT(*), COALESCE(SUM(downloads),0) FROM listings WHERE creator_id = ?
                """, rs -> new Long[]{rs.getLong(1), rs.getLong(2)}, creatorId);
        int[] sales = db.queryOne("""
                SELECT COUNT(p.id), COALESCE(SUM(p.price),0), COALESCE(SUM(p.creator_share),0)
                FROM purchases p JOIN listings l ON l.id = p.listing_id WHERE l.creator_id = ?
                """, rs -> new int[]{rs.getInt(1), rs.getInt(2), rs.getInt(3)}, creatorId);
        if (stats == null || sales == null) throw new MarketplaceException(MarketplaceException.Code.NOT_FOUND, "Creator not found");
        return new CreatorDashboard(stats[0] == null ? 0 : stats[0], stats[1] == null ? 0 : stats[1], sales[0], sales[1], sales[2]);
    }

    /** Searches within a moderation-sensitive scope; used by ModerationService for listing text. */
    Listing listingForModeration(long listingId) {
        return requireListing(listingId);
    }

    private static Listing mapListing(ResultSet rs) throws SQLException {
        int ratingCount = rs.getInt(10);
        long ratingSum = rs.getLong(9);
        double average = ratingCount == 0 ? 0.0 : (double) ratingSum / ratingCount;
        return new Listing(rs.getLong(1), rs.getLong(2), rs.getString(3), rs.getString(4), rs.getString(5),
                rs.getString(6), rs.getInt(7), rs.getString(8), average, ratingCount, rs.getLong(11), rs.getString(12), rs.getLong(13));
    }
}
