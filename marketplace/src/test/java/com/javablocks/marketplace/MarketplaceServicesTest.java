package com.javablocks.marketplace;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MarketplaceServicesTest {
    private record Fixture(Database db, AuthService auth, EconomyService economy, MarketplaceService market,
                           ModerationService moderation, SocialService social, CloudSaveService cloud,
                           AnalyticsService analytics) {
    }

    private static Fixture fixture(String secret) {
        Database db = Database.inMemory("jb_" + UUID.randomUUID().toString().replace("-", ""));
        AuthService auth = new AuthService(db, new PasswordHasher(1000));
        EconomyService economy = new EconomyService(db);
        MarketplaceService market = new MarketplaceService(db, economy);
        ModerationService moderation = new ModerationService(db, market);
        SocialService social = new SocialService(db, auth);
        CloudSaveService cloud = new CloudSaveService(db, secret);
        AnalyticsService analytics = new AnalyticsService(db);
        return new Fixture(db, auth, economy, market, moderation, social, cloud, analytics);
    }

    private static void assertCode(MarketplaceException.Code code, Runnable action) {
        MarketplaceException error = assertThrows(MarketplaceException.class, action::run);
        assertEquals(code, error.code(), error.getMessage());
    }

    private static long approvedListing(Fixture f, long creatorId, String title, int price, String category, String type, String tags) {
        MarketplaceService.Listing listing = f.market().createListing(creatorId, title, "A great " + title, category, type, price, tags);
        ModerationService.ModerationItem item = f.moderation().submitListing(listing.id(), creatorId);
        f.moderation().moderate(item.id(), 1L, true, "looks good");
        return listing.id();
    }

    @Test
    void authHashesPasswordsManagesSessionsAndRoles() {
        Fixture f = fixture("test-secret-key");
        long now = 1_000_000L;
        AuthResult alice = f.auth().register("Alice_1", "password123", "Alice", AuthService.ROLE_PLAYER, now);
        assertTrue(alice.token().length() >= 40);
        assertEquals(now + AuthService.SESSION_TTL_MILLIS, alice.expiresAt());
        assertEquals("Alice", alice.user().displayName());
        assertEquals(AuthService.ROLE_PLAYER, alice.user().role());
        assertEquals(now, alice.user().createdAt());
        assertEquals(EconomyService.SIGNUP_BONUS, f.economy().balance(alice.user().id()));

        // Password is never stored in plaintext.
        String storedHash = f.db().queryOne("SELECT password_hash FROM users WHERE id = ?", rs -> rs.getString(1), alice.user().id());
        String storedSalt = f.db().queryOne("SELECT password_salt FROM users WHERE id = ?", rs -> rs.getString(1), alice.user().id());
        assertNotNull(storedHash);
        assertNotNull(storedSalt);
        assertNotEquals("password123", storedHash);
        assertFalse(storedHash.contains("password123"));
        assertEquals(16, java.util.Base64.getDecoder().decode(storedSalt).length);
        PasswordHasher hasher = new PasswordHasher(1000);
        assertTrue(hasher.verify("password123", storedSalt, storedHash));
        assertFalse(hasher.verify("wrong-password", storedSalt, storedHash));
        assertFalse(hasher.verify("password123", storedSalt, "not-base64!!"));

        // Session lifecycle and expiry.
        assertEquals(alice.user(), f.auth().authenticate(alice.token(), now + 1000));
        assertCode(MarketplaceException.Code.UNAUTHORIZED, () -> f.auth().authenticate(alice.token(), now + AuthService.SESSION_TTL_MILLIS));
        assertCode(MarketplaceException.Code.UNAUTHORIZED, () -> f.auth().authenticate("bogus-token", now));
        assertCode(MarketplaceException.Code.UNAUTHORIZED, () -> f.auth().authenticate(null, now));
        AuthResult live = f.auth().login("Alice_1", "password123");
        assertCode(MarketplaceException.Code.FORBIDDEN, () -> f.auth().requireRole(live.token(), AuthService.ROLE_MODERATOR, AuthService.ROLE_ADMIN));

        AuthResult login = f.auth().login("alice_1", "password123", now + 10);
        assertNotNull(login.token());
        assertNotEquals(alice.token(), login.token());
        assertCode(MarketplaceException.Code.UNAUTHORIZED, () -> f.auth().login("Alice_1", "wrong", now));
        assertCode(MarketplaceException.Code.UNAUTHORIZED, () -> f.auth().login("ghost", "password123", now));
        f.auth().logout(login.token());
        assertCode(MarketplaceException.Code.UNAUTHORIZED, () -> f.auth().authenticate(login.token(), now + 20));
        assertTrue(f.auth().revokeExpiredSessions(now + AuthService.SESSION_TTL_MILLIS + 1) >= 1);
        assertCode(MarketplaceException.Code.UNAUTHORIZED, () -> f.auth().authenticate(alice.token(), now + AuthService.SESSION_TTL_MILLIS + 2));

        // Validation and uniqueness (case-insensitive).
        assertCode(MarketplaceException.Code.VALIDATION, () -> f.auth().register("ab", "password123", "x"));
        assertCode(MarketplaceException.Code.VALIDATION, () -> f.auth().register("bad name", "password123", "x"));
        assertCode(MarketplaceException.Code.VALIDATION, () -> f.auth().register("good_name", "short", "x"));
        assertCode(MarketplaceException.Code.CONFLICT, () -> f.auth().register("alice_1", "password123", "Other"));
        AuthResult defaultName = f.auth().register("bob_2", "password123", " ", AuthService.ROLE_PLAYER, now);
        assertEquals("bob_2", defaultName.user().displayName());
        assertEquals(defaultName.user(), f.auth().findByUsername("BOB_2"));
        assertNull(f.auth().findById(999_999L));
        assertCode(MarketplaceException.Code.NOT_FOUND, () -> f.auth().requireUser(999_999L));

        // Bootstrap admin can only be created once.
        AuthResult admin = f.auth().registerBootstrapAdmin("root_admin", "password123", "Root");
        assertEquals(AuthService.ROLE_ADMIN, admin.user().role());
        assertCode(MarketplaceException.Code.CONFLICT, () -> f.auth().registerBootstrapAdmin("root_two", "password123", "Root 2"));
        assertTrue(f.auth().requireRole(admin.token(), AuthService.ROLE_MODERATOR, AuthService.ROLE_ADMIN).hasRole(AuthService.ROLE_ADMIN));
        f.db().close();
    }

    @Test
    void purchasesSplitRevenueAtomicallyAndRatingsRequirePurchase() {
        Fixture f = fixture("test-secret-key");
        User creator = f.auth().register("creator_1", "password123", "Creator").user();
        User buyer = f.auth().register("buyer_1", "password123", "Buyer").user();
        User other = f.auth().register("buyer_2", "password123", "Other").user();
        User admin = f.auth().registerBootstrapAdmin("admin_1", "password123", "Admin").user();
        assertEquals(500, f.economy().balance(creator.id()));
        assertEquals(500, f.economy().balance(buyer.id()));

        MarketplaceService.Listing listing = f.market().createListing(creator.id(), "Neon Sword",
                "A glowing blade", "Weapons", "model", 199, " Neon, Sword ");
        assertEquals(MarketplaceService.STATUS_PENDING, listing.status());
        assertEquals("MODEL", listing.assetType());
        assertEquals("neon,sword", listing.tags());
        assertEquals(0.0, listing.ratingAverage());
        assertEquals(0, listing.ratingCount());
        // Pending listings cannot be purchased or found by public search.
        assertCode(MarketplaceException.Code.CONFLICT, () -> f.market().purchase(listing.id(), buyer.id()));
        assertTrue(f.market().search(new MarketplaceService.ListingQuery("sword", null, null, null, null, "newest", 10)).isEmpty());

        ModerationService.ModerationItem item = f.moderation().submitListing(listing.id(), creator.id());
        assertEquals("OPEN", item.status());
        assertEquals(1, f.moderation().queue().size());
        ModerationService.ModerationItem approved = f.moderation().moderate(item.id(), admin.id(), true, "ok");
        assertEquals("APPROVED", approved.status());
        assertTrue(approved.reason().contains("moderator: ok"));
        assertEquals(0, f.moderation().queue().size());
        assertEquals(MarketplaceService.STATUS_APPROVED, f.market().requireListing(listing.id()).status());
        assertCode(MarketplaceException.Code.CONFLICT, () -> f.moderation().moderate(item.id(), admin.id(), false, "again"));
        assertCode(MarketplaceException.Code.NOT_FOUND, () -> f.moderation().moderate(9999, admin.id(), true, ""));
        assertCode(MarketplaceException.Code.VALIDATION, () -> f.market().purchase(listing.id(), creator.id()));

        EconomyService.RevenueSplit split = EconomyService.revenueSplit(199);
        assertEquals(139, split.creatorShare());
        assertEquals(60, split.platformShare());
        assertEquals(70, EconomyService.CREATOR_SHARE_PERCENT);
        assertEquals(30, EconomyService.PLATFORM_SHARE_PERCENT);
        assertEquals(0, EconomyService.revenueSplit(0).creatorShare());
        assertCode(MarketplaceException.Code.VALIDATION, () -> EconomyService.revenueSplit(-5));

        MarketplaceService.PurchaseResult purchase = f.market().purchase(listing.id(), buyer.id());
        assertEquals(199, purchase.price());
        assertEquals(139, purchase.creatorShare());
        assertEquals(60, purchase.platformShare());
        assertEquals(301, purchase.buyerBalanceAfter());
        assertEquals(301, f.economy().balance(buyer.id()));
        assertEquals(639, f.economy().balance(creator.id()));
        assertTrue(f.market().hasPurchased(listing.id(), buyer.id()));
        assertFalse(f.market().hasPurchased(listing.id(), other.id()));
        assertEquals(List.of(listing.id()), f.market().purchasedListingIds(buyer.id()));
        assertEquals(1, f.market().requireListing(listing.id()).downloads());
        assertCode(MarketplaceException.Code.CONFLICT, () -> f.market().purchase(listing.id(), buyer.id()));
        assertEquals(301, f.economy().balance(buyer.id()), "duplicate purchase must not charge twice");
        assertTrue(f.economy().history(buyer.id(), 10).stream().anyMatch(t -> t.amount() == -199 && t.reason().equals("purchase")));
        assertTrue(f.economy().history(creator.id(), 10).stream().anyMatch(t -> t.amount() == 139 && t.reason().equals("creator_revenue")));

        // Expensive listing cannot be bought: wallet, purchase rows and downloads roll back atomically.
        long expensive = approvedListing(f, creator.id(), "Dream Castle", 100_000, "Worlds", "MODEL", "castle");
        int creatorBefore = f.economy().balance(creator.id());
        long downloadsBefore = f.market().requireListing(expensive).downloads();
        assertCode(MarketplaceException.Code.INSUFFICIENT_FUNDS, () -> f.market().purchase(expensive, buyer.id()));
        assertEquals(301, f.economy().balance(buyer.id()));
        assertEquals(creatorBefore, f.economy().balance(creator.id()));
        assertFalse(f.market().hasPurchased(expensive, buyer.id()));
        assertEquals(downloadsBefore, f.market().requireListing(expensive).downloads());

        // Free assets transfer without wallet debits.
        long free = approvedListing(f, creator.id(), "Starter Hat", 0, "Avatar", "AVATAR_ITEM", "hat,free");
        MarketplaceService.PurchaseResult freePurchase = f.market().purchase(free, other.id());
        assertEquals(0, freePurchase.price());
        assertEquals(0, freePurchase.creatorShare());
        assertEquals(0, freePurchase.platformShare());
        assertEquals(500, freePurchase.buyerBalanceAfter());

        // Ledger credit/debit validation.
        assertEquals(689, f.economy().credit(creator.id(), 50, "contest_prize", "weekly"));
        assertEquals(589, f.economy().debit(creator.id(), 100, "payout_fee", "manual"));
        assertCode(MarketplaceException.Code.INSUFFICIENT_FUNDS, () -> f.economy().debit(creator.id(), 100_000, "x", "y"));
        assertCode(MarketplaceException.Code.VALIDATION, () -> f.economy().credit(creator.id(), 0, "x", "y"));
        assertCode(MarketplaceException.Code.VALIDATION, () -> f.economy().debit(creator.id(), -5, "x", "y"));
        assertCode(MarketplaceException.Code.NOT_FOUND, () -> f.economy().balance(424242));

        // Rating rules.
        assertCode(MarketplaceException.Code.FORBIDDEN, () -> f.market().rateListing(listing.id(), other.id(), 5, "not bought"));
        assertCode(MarketplaceException.Code.VALIDATION, () -> f.market().rateListing(listing.id(), buyer.id(), 6, "bad"));
        assertCode(MarketplaceException.Code.VALIDATION, () -> f.market().rateListing(listing.id(), buyer.id(), 0, "bad"));
        assertCode(MarketplaceException.Code.VALIDATION, () -> f.market().rateListing(listing.id(), buyer.id(), 5, "x".repeat(501)));
        MarketplaceService.Listing rated = f.market().rateListing(listing.id(), buyer.id(), 5, "Brilliant!");
        assertEquals(5.0, rated.ratingAverage());
        assertEquals(1, rated.ratingCount());
        MarketplaceService.Listing updated = f.market().rateListing(listing.id(), buyer.id(), 4, "Updated review");
        assertEquals(4.0, updated.ratingAverage());
        assertEquals(1, updated.ratingCount(), "one rating per buyer");
        List<MarketplaceService.Review> reviews = f.market().reviews(listing.id());
        assertEquals(1, reviews.size());
        assertEquals(4, reviews.get(0).rating());
        assertEquals("Updated review", reviews.get(0).text());
        assertEquals("buyer_1", reviews.get(0).username());
        f.market().rateListing(free, other.id(), 3, "Cute");
        assertEquals(3.0, f.market().requireListing(free).ratingAverage());

        // Creator dashboard aggregates listings, downloads, sales and net revenue.
        MarketplaceService.CreatorDashboard dashboard = f.market().creatorDashboard(creator.id());
        assertEquals(3, dashboard.listingCount());
        assertEquals(2, dashboard.totalSales(), "paid listing + free listing were purchased");
        assertEquals(139, dashboard.netRevenue());
        assertEquals(199, dashboard.grossRevenue());
        assertEquals(2, dashboard.totalDownloads());
        assertCode(MarketplaceException.Code.VALIDATION, () -> f.market().createListing(creator.id(), "ab", "", "x", "MODEL", 1, ""));
        assertCode(MarketplaceException.Code.VALIDATION, () -> f.market().createListing(creator.id(), "Valid title", "", "x", "NOT_A_TYPE", 1, ""));
        assertCode(MarketplaceException.Code.VALIDATION, () -> f.market().createListing(creator.id(), "Valid title", "", "x", "MODEL", -1, ""));
        assertCode(MarketplaceException.Code.NOT_FOUND, () -> f.market().requireListing(123456));
        f.db().close();
    }

    @Test
    void catalogSearchModerationFilteringAndRecommendations() {
        Fixture f = fixture("test-secret-key");
        User creator = f.auth().register("creator_1", "password123", "Creator").user();
        User creator2 = f.auth().register("creator_2", "password123", "Creator Two").user();
        User buyer = f.auth().register("buyer_1", "password123", "Buyer").user();
        User admin = f.auth().registerBootstrapAdmin("admin_1", "password123", "Admin").user();

        long sword = approvedListing(f, creator.id(), "Neon Sword", 100, "Weapons", "MODEL", "neon,sword");
        long castle = approvedListing(f, creator.id(), "Castle Kit", 250, "Building", "MODEL", "castle,medieval");
        long jump = approvedListing(f, creator2.id(), "Double Jump", 50, "Movement", "SCRIPT", "movement,jump");
        long epicSword = approvedListing(f, creator.id(), "Epic Sword", 300, "Weapons", "AVATAR_ITEM", "sword,epic");
        long sound = approvedListing(f, creator2.id(), "Potion Sound", 25, "Audio", "AUDIO", "potion,sfx");
        long sky = approvedListing(f, creator2.id(), "Skybox HDRI", 150, "Environment", "MODEL", "sky,hdri");

        // Prohibited text is auto-rejected and never reaches the public catalog or human queue.
        long scam = f.market().createListing(creator.id(), "Free Scam Coins", "Totally not a scam", "Currency", "GAME_PASS", 0, "").id();
        ModerationService.ModerationItem rejected = f.moderation().submitListing(scam, creator.id());
        assertEquals("AUTO_REJECTED", rejected.status());
        assertTrue(rejected.reason().contains("prohibited term 'scam'"));
        assertEquals(MarketplaceService.STATUS_REJECTED, f.market().requireListing(scam).status());
        assertTrue(f.moderation().queue().isEmpty());

        // Explicit moderator rejection.
        long bad = f.market().createListing(creator.id(), "Mediocre Pack", "Meh", "Misc", "MODEL", 10, "").id();
        ModerationService.ModerationItem pending = f.moderation().submitListing(bad, creator.id());
        assertEquals(1, f.moderation().queue().size());
        assertEquals("REJECTED", f.moderation().moderate(pending.id(), admin.id(), false, "low effort").status());
        assertEquals(MarketplaceService.STATUS_REJECTED, f.market().requireListing(bad).status());
        assertTrue(f.moderation().queue().isEmpty());

        // Duplicate content fingerprinting.
        byte[] content = "some-model-bytes".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(f.moderation().registerFingerprint(sword, content));
        assertFalse(f.moderation().registerFingerprint(castle, content), "same content on another listing is a duplicate");
        assertTrue(f.moderation().registerFingerprint(sword, content));
        assertCode(MarketplaceException.Code.VALIDATION, () -> f.moderation().registerFingerprint(sword, new byte[0]));
        assertEquals(64, ModerationService.sha256(content).length());
        assertTrue(ModerationService.scanListingText("A lovely castle kit").allowed());
        assertFalse(ModerationService.scanListingText("includes keylogger").allowed());

        // Public searchable catalog.
        List<MarketplaceService.Listing> all = f.market().search(new MarketplaceService.ListingQuery());
        assertEquals(6, all.size());
        assertTrue(all.stream().allMatch(l -> l.status().equals(MarketplaceService.STATUS_APPROVED)));
        assertEquals(List.of(epicSword, sword),
                f.market().search(new MarketplaceService.ListingQuery(" sword ", null, null, null, null, "newest", 10))
                        .stream().map(MarketplaceService.Listing::id).toList());
        assertEquals(2, f.market().search(new MarketplaceService.ListingQuery(null, "weapons", null, null, null, "newest", 10)).size());
        assertEquals(3, f.market().search(new MarketplaceService.ListingQuery(null, null, "model", null, null, "newest", 10)).size());
        assertEquals(List.of(sound, jump), f.market().search(new MarketplaceService.ListingQuery(null, null, null, 60, null, "price_asc", 10))
                .stream().map(MarketplaceService.Listing::id).toList());
        assertEquals(List.of(epicSword, castle, sky, sword, jump, sound),
                f.market().search(new MarketplaceService.ListingQuery(null, null, null, null, null, "price_desc", 10))
                        .stream().map(MarketplaceService.Listing::id).toList());
        assertEquals(List.of(sound, jump), f.market().search(new MarketplaceService.ListingQuery(null, null, null, null, null, "price_asc", 2))
                .stream().map(MarketplaceService.Listing::id).toList());
        assertCode(MarketplaceException.Code.VALIDATION, () -> f.market().search(new MarketplaceService.ListingQuery(null, null, null, null, null, "bogus", 10)));
        assertCode(MarketplaceException.Code.VALIDATION, () -> f.market().search(new MarketplaceService.ListingQuery(null, null, null, -1, null, "newest", 10)));

        // Ratings affect rating search and sort.
        f.market().purchase(sword, buyer.id());
        f.market().purchase(castle, buyer.id());
        f.market().rateListing(sword, buyer.id(), 5, "Great");
        f.market().rateListing(castle, buyer.id(), 4, "Solid");
        assertEquals(List.of(sword), f.market().search(new MarketplaceService.ListingQuery(null, null, null, null, 4.5, "rating", 10))
                .stream().map(MarketplaceService.Listing::id).toList());
        assertEquals(sword, f.market().search(new MarketplaceService.ListingQuery(null, null, null, null, null, "rating", 10)).get(0).id());
        assertEquals(castle, f.market().search(new MarketplaceService.ListingQuery(null, null, null, null, null, "rating", 10)).get(1).id());

        // Recommendations use purchase category/tag affinity and omit owned items.
        List<MarketplaceService.Listing> recommended = f.market().recommendations(buyer.id(), 10);
        assertEquals(4, recommended.size());
        assertEquals(epicSword, recommended.get(0).id(), "Weapons + sword tag affinity should rank Epic Sword first");
        assertTrue(recommended.stream().noneMatch(l -> l.id() == sword || l.id() == castle));
        List<MarketplaceService.Listing> topOne = f.market().recommendations(buyer.id(), 1);
        assertEquals(1, topOne.size());
        assertEquals(epicSword, topOne.get(0).id());
        f.economy().credit(buyer.id(), 1000, "test_topup", "test");
        f.market().purchase(epicSword, buyer.id());
        assertTrue(f.market().recommendations(buyer.id(), 10).stream().noneMatch(l -> l.id() == epicSword));
        assertEquals(2, f.market().recommendations(buyer.id(), 2).size());
        f.market().recordDownload(jump);
        assertEquals(1, f.market().requireListing(jump).downloads());
        f.db().close();
    }

    @Test
    void socialGraphMessagingPartiesCloudSavesAndAnalytics() {
        Fixture f = fixture("test-secret-key");
        User a = f.auth().register("user_aaa", "password123", "A").user();
        User b = f.auth().register("user_bbb", "password123", "B").user();
        User c = f.auth().register("user_ccc", "password123", "C").user();

        // Friend requests.
        SocialService.FriendRequest ab = f.social().sendFriendRequest(a.id(), b.id());
        assertEquals("PENDING", ab.status());
        assertTrue(f.social().friends(a.id()).isEmpty());
        assertTrue(f.social().sendFriendRequest(a.id(), b.id()).status().equals("PENDING"), "pending request is idempotent");
        SocialService.FriendRequest accepted = f.social().acceptFriendRequest(a.id(), b.id());
        assertEquals("ACCEPTED", accepted.status());
        assertTrue(f.social().areFriends(a.id(), b.id()));
        assertEquals(List.of(b.id()), f.social().friends(a.id()));
        assertEquals(List.of(a.id()), f.social().friends(b.id()));
        assertCode(MarketplaceException.Code.NOT_FOUND, () -> f.social().acceptFriendRequest(a.id(), b.id()));
        assertCode(MarketplaceException.Code.CONFLICT, () -> f.social().sendFriendRequest(a.id(), b.id()));
        assertCode(MarketplaceException.Code.VALIDATION, () -> f.social().sendFriendRequest(a.id(), a.id()));
        assertCode(MarketplaceException.Code.NOT_FOUND, () -> f.social().sendFriendRequest(a.id(), 987654));

        // Mutual requests auto-accept.
        f.social().sendFriendRequest(c.id(), a.id());
        SocialService.FriendRequest mutual = f.social().sendFriendRequest(a.id(), c.id());
        assertEquals("ACCEPTED", mutual.status());
        assertTrue(f.social().areFriends(a.id(), c.id()));

        // Messages are sanitized and block rules enforced.
        SocialService.SocialMessage message = f.social().sendMessage(a.id(), b.id(), "hello damn world");
        assertEquals("hello d*** world", message.body());
        f.social().sendMessage(b.id(), a.id(), "hi back");
        assertEquals(2, f.social().messagesBetween(a.id(), b.id()).size());
        assertEquals(2, f.social().messagesBetween(b.id(), a.id()).size());
        assertCode(MarketplaceException.Code.VALIDATION, () -> f.social().sendMessage(a.id(), a.id(), "self"));
        assertCode(MarketplaceException.Code.VALIDATION, () -> f.social().sendMessage(a.id(), b.id(), "   "));

        f.social().block(a.id(), c.id());
        assertTrue(f.social().isBlockedEitherWay(a.id(), c.id()));
        assertFalse(f.social().areFriends(a.id(), c.id()), "blocking removes friendship");
        assertCode(MarketplaceException.Code.FORBIDDEN, () -> f.social().sendMessage(c.id(), a.id(), "blocked"));
        assertCode(MarketplaceException.Code.FORBIDDEN, () -> f.social().sendMessage(a.id(), c.id(), "blocked"));
        assertCode(MarketplaceException.Code.FORBIDDEN, () -> f.social().sendFriendRequest(a.id(), c.id()));
        f.social().unblock(a.id(), c.id());
        assertFalse(f.social().isBlockedEitherWay(a.id(), c.id()));
        assertEquals("after unblock", f.social().sendMessage(c.id(), a.id(), "after unblock").body());
        assertCode(MarketplaceException.Code.VALIDATION, () -> f.social().block(a.id(), a.id()));

        // Parties.
        long partyId = f.social().createParty(a.id()).id();
        SocialService.Party party = f.social().party(partyId);
        assertEquals(a.id(), party.leaderId());
        assertEquals(List.of(a.id()), party.members());
        party = f.social().joinParty(partyId, b.id());
        party = f.social().joinParty(partyId, c.id());
        assertEquals(List.of(a.id(), b.id(), c.id()), party.members());
        assertEquals(3, f.social().joinParty(partyId, b.id()).members().size(), "joining twice is idempotent");
        party = f.social().leaveParty(partyId, a.id());
        assertEquals(b.id(), party.leaderId());
        assertEquals(List.of(b.id(), c.id()), party.members());
        assertNotNull(f.social().leaveParty(partyId, b.id()));
        assertNull(f.social().leaveParty(partyId, c.id()));
        assertNull(f.social().findParty(partyId));
        assertCode(MarketplaceException.Code.NOT_FOUND, () -> f.social().party(partyId));
        assertCode(MarketplaceException.Code.NOT_FOUND, () -> f.social().leaveParty(partyId, a.id()));

        // Encrypted cloud saves at rest.
        String secretPayload = "{\"coins\":1234,\"quest\":\"dragon\"}";
        CloudSaveService.CloudSave save1 = f.cloud().putSave(a.id(), "slot_1", secretPayload);
        assertEquals(1, save1.version());
        CloudSaveService.CloudSave save2 = f.cloud().putSave(a.id(), "slot_1", "{\"coins\":5678}");
        assertEquals(2, save2.version());
        assertEquals("{\"coins\":5678}", f.cloud().getSave(a.id(), "slot_1").payload());
        assertEquals(2, f.cloud().getSave(a.id(), "slot_1").version());
        assertEquals(1, f.cloud().listSaves(a.id()).size());
        assertNull(f.cloud().getSave(b.id(), "slot_1"), "saves are per player");
        String rawStored = f.db().queryOne("SELECT payload FROM cloud_saves WHERE player_id = ? AND slot = 'slot_1'", rs -> rs.getString(1), a.id());
        assertNotNull(rawStored);
        assertFalse(rawStored.contains("coins"));
        assertFalse(rawStored.contains(secretPayload));
        assertNotEquals(secretPayload, rawStored);
        CloudSaveService otherKey = new CloudSaveService(f.db(), "different-secret");
        assertThrows(IllegalStateException.class, () -> otherKey.getSave(a.id(), "slot_1"));
        assertTrue(f.cloud().deleteSave(a.id(), "slot_1"));
        assertFalse(f.cloud().deleteSave(a.id(), "slot_1"));
        assertCode(MarketplaceException.Code.VALIDATION, () -> f.cloud().putSave(a.id(), "bad slot!", "x"));
        assertCode(MarketplaceException.Code.VALIDATION, () -> f.cloud().putSave(a.id(), "ok", null));
        assertThrows(IllegalArgumentException.class, () -> new CloudSaveService(f.db(), "short"));

        // Analytics dashboard.
        long game = 77;
        f.analytics().recordEvent(game, a.id(), "session_start", "", 1000);
        f.analytics().recordEvent(game, a.id(), "session_end", "seconds=120", 1120);
        f.analytics().recordEvent(game, b.id(), "session_start", "", 2000);
        f.analytics().recordEvent(game, b.id(), "session_end", "seconds=80;level=3", 2080);
        f.analytics().recordEvent(game, b.id(), "crash", "NullPointerException", 2085);
        f.analytics().recordEvent(game, a.id(), "purchase", "item=sword", 3000);
        AnalyticsService.AnalyticsSummary summary = f.analytics().summary(game);
        assertEquals(game, summary.gameId());
        assertEquals(6, summary.totalEvents());
        assertEquals(2, summary.uniquePlayers());
        assertEquals(2, summary.sessions());
        assertEquals(1, summary.crashes());
        assertEquals(100.0, summary.averageSessionSeconds(), 1.0e-6);
        assertEquals(2, summary.eventCounts().get("session_start"));
        assertEquals(2, summary.eventCounts().get("session_end"));
        assertEquals(1, summary.eventCounts().get("crash"));
        assertEquals(1, summary.eventCounts().get("purchase"));
        assertEquals(0, f.analytics().summary(999).totalEvents());
        assertEquals(6, f.analytics().recentEventTypes(game, 50).size());
        assertEquals(List.of("purchase", "crash", "session_end"), f.analytics().recentEventTypes(game, 3));
        assertCode(MarketplaceException.Code.VALIDATION, () -> f.analytics().recordEvent(game, a.id(), "", ""));
        assertCode(MarketplaceException.Code.VALIDATION, () -> f.analytics().recordEvent(-1, a.id(), "x", ""));
        f.db().close();
    }

    @Test
    void fileDatabasePersistsAccountsAcrossReopen(@TempDir Path tempDir) {
        Path dbPath = tempDir.resolve("javablocks-test");
        Database first = Database.file(dbPath.toString());
        AuthService auth1 = new AuthService(first, new PasswordHasher(1000));
        AuthResult registered = auth1.register("persist_user", "password123", "Persistent");
        first.close();

        Database second = Database.file(dbPath.toString());
        AuthService auth2 = new AuthService(second, new PasswordHasher(1000));
        User loggedIn = auth2.login("persist_user", "password123").user();
        assertEquals(registered.user().id(), loggedIn.id());
        assertEquals("Persistent", loggedIn.displayName());
        assertEquals(1, new EconomyService(second).balance(loggedIn.id()) - EconomyService.SIGNUP_BONUS + 1);
        second.close();
    }
}
