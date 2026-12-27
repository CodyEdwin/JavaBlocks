package com.javablocks.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.javablocks.marketplace.AuthResult;
import com.javablocks.marketplace.Database;

class ApiServerTest {
    private record Response(int status, JsonValue json, String raw) {
        String error() {
            return json != null && json.has("error") ? json.getString("error") : "";
        }
    }

    private static final class Client {
        final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
        final String base;

        Client(String base) {
            this.base = base;
        }

        Response request(String method, String path, String body, String token) throws Exception {
            HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(base + path)).timeout(Duration.ofSeconds(10));
            if (token != null) builder.header("Authorization", "Bearer " + token);
            if (body != null) builder.header("Content-Type", "application/json");
            switch (method) {
                case "GET" -> builder.GET();
                case "DELETE" -> builder.DELETE();
                case "POST" -> builder.POST(body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
                case "PUT" -> builder.PUT(body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
                default -> throw new IllegalArgumentException(method);
            }
            HttpResponse<String> response = http.send(builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            JsonValue json = null;
            if (response.body() != null && !response.body().isBlank()) {
                try {
                    json = new JsonReader().parse(response.body());
                } catch (RuntimeException ignored) {
                }
            }
            return new Response(response.statusCode(), json, response.body());
        }

        Response get(String path, String token) throws Exception {
            return request("GET", path, null, token);
        }

        Response post(String path, String body, String token) throws Exception {
            return request("POST", path, body, token);
        }

        Response put(String path, String body, String token) throws Exception {
            return request("PUT", path, body, token);
        }

        Response delete(String path, String token) throws Exception {
            return request("DELETE", path, null, token);
        }
    }

    private static String registerBody(String username) {
        return "{\"username\":\"" + username + "\",\"password\":\"password123\",\"displayName\":\"" + username + " Display\"}";
    }

    private static void assertStatus(int expected, Response response) {
        assertEquals(expected, response.status(), "unexpected status; body=" + response.raw());
    }

    @Test
    void restApiEndToEndMarketplaceSocialModerationCloudAndAnalytics() throws Exception {
        Database db = Database.inMemory("api_" + UUID.randomUUID().toString().replace("-", ""));
        ApiServer server = new ApiServer(db, "integration-cloud-secret");
        server.start(0);
        Client api = new Client("http://127.0.0.1:" + server.port());
        try {
            // Health and CORS preflight.
            Response health = api.get("/api/health", null);
            assertStatus(200, health);
            assertEquals("ok", health.json().getString("status"));
            assertEquals("javablocks", health.json().getString("service"));
            HttpRequest options = HttpRequest.newBuilder(URI.create(api.base + "/api/health"))
                    .method("OPTIONS", HttpRequest.BodyPublishers.noBody()).build();
            HttpResponse<String> preflight = api.http.send(options, HttpResponse.BodyHandlers.ofString());
            assertEquals(204, preflight.statusCode());
            assertEquals("*", preflight.headers().firstValue("Access-Control-Allow-Origin").orElse(""));

            // Registration, login, session, validation errors.
            Response creatorReg = api.post("/api/auth/register", registerBody("creator_1"), null);
            assertStatus(201, creatorReg);
            String creatorToken = creatorReg.json().getString("token");
            long creatorId = creatorReg.json().get("user").getLong("id");
            assertEquals("PLAYER", creatorReg.json().get("user").getString("role"));
            assertEquals("creator_1 Display", creatorReg.json().get("user").getString("displayName"));
            assertTrue(creatorReg.json().getLong("expiresAt") > System.currentTimeMillis());

            Response buyerReg = api.post("/api/auth/register", registerBody("buyer_1"), null);
            assertStatus(201, buyerReg);
            String buyerToken = buyerReg.json().getString("token");
            long buyerId = buyerReg.json().get("user").getLong("id");
            Response lurkerReg = api.post("/api/auth/register", registerBody("lurker_1"), null);
            assertStatus(201, lurkerReg);
            String lurkerToken = lurkerReg.json().getString("token");

            assertStatus(409, api.post("/api/auth/register", registerBody("creator_1"), null));
            assertStatus(400, api.post("/api/auth/register", "{\"username\":\"x\",\"password\":\"password123\"}", null));
            assertStatus(400, api.post("/api/auth/register", "{not json", null));
            assertStatus(401, api.post("/api/auth/login", "{\"username\":\"creator_1\",\"password\":\"wrongpass\"}", null));
            Response login = api.post("/api/auth/login", "{\"username\":\"creator_1\",\"password\":\"password123\"}", null);
            assertStatus(200, login);
            String secondToken = login.json().getString("token");
            assertFalse(secondToken.equals(creatorToken));
            assertStatus(200, api.post("/api/auth/logout", null, secondToken));
            assertStatus(401, api.get("/api/me", secondToken));
            assertStatus(401, api.get("/api/me", null));
            assertStatus(401, api.get("/api/me", "garbage-token"));
            Response me = api.get("/api/me", creatorToken);
            assertStatus(200, me);
            assertEquals(500, me.json().getInt("balance"));
            assertEquals(creatorId, me.json().get("user").getLong("id"));

            // Admin bootstrap directly through service, then login through API.
            AuthResult adminDirect = server.auth().registerBootstrapAdmin("admin_1", "password123", "Admin");
            Response adminLogin = api.post("/api/auth/login", "{\"username\":\"admin_1\",\"password\":\"password123\"}", null);
            assertStatus(200, adminLogin);
            String adminToken = adminLogin.json().getString("token");
            assertEquals("ADMIN", adminLogin.json().get("user").getString("role"));

            // Listing creation -> pending -> moderation -> approved -> public catalog.
            String listingBody = "{\"title\":\"Neon Sword\",\"description\":\"A glowing blade\",\"category\":\"Weapons\",\"type\":\"MODEL\",\"price\":200,\"tags\":\"neon,sword\"}";
            Response created = api.post("/api/marketplace/listings", listingBody, creatorToken);
            assertStatus(201, created);
            long swordId = created.json().get("listing").getLong("id");
            assertEquals("PENDING", created.json().get("listing").getString("status"));
            assertStatus(401, api.post("/api/marketplace/listings", listingBody, null));
            assertStatus(404, api.get("/api/marketplace/listings/" + swordId, null));
            assertEquals(0, api.get("/api/marketplace/listings?q=sword", null).json().get("listings").size);

            assertStatus(403, api.post("/api/moderation/items/1/approve", "{}", buyerToken));
            assertStatus(403, api.get("/api/moderation/queue", buyerToken));
            Response queue = api.get("/api/moderation/queue", adminToken);
            assertStatus(200, queue);
            assertEquals(1, queue.json().get("items").size);
            long itemId = queue.json().get("items").get(0).getLong("id");
            assertEquals(swordId, queue.json().get("items").get(0).getLong("contentId"));
            Response approved = api.post("/api/moderation/items/" + itemId + "/approve", "{\"notes\":\"great work\"}", adminToken);
            assertStatus(200, approved);
            assertEquals("APPROVED", approved.json().get("item").getString("status"));
            assertTrue(approved.json().get("item").getString("reason").contains("great work"));
            assertStatus(409, api.post("/api/moderation/items/" + itemId + "/approve", "{}", adminToken));
            assertEquals(0, api.get("/api/moderation/queue", adminToken).json().get("items").size);

            Response publicListing = api.get("/api/marketplace/listings/" + swordId, null);
            assertStatus(200, publicListing);
            assertEquals("Neon Sword", publicListing.json().get("listing").getString("title"));
            Response search = api.get("/api/marketplace/listings?q=%20sword%20&sort=price_asc", null);
            assertEquals(1, search.json().get("listings").size());
            assertEquals(swordId, search.json().get("listings").get(0).getLong("id"));

            // Prohibited content is auto-rejected on submission.
            Response scam = api.post("/api/marketplace/listings",
                    "{\"title\":\"Scam Coins\",\"description\":\"free scam\",\"category\":\"Currency\",\"type\":\"GAME_PASS\",\"price\":0}", creatorToken);
            assertStatus(201, scam);
            assertEquals("REJECTED", scam.json().get("listing").getString("status"));
            assertEquals(0, api.get("/api/marketplace/listings?q=scam", null).json().get("listings").size());

            // Publish extra listings for search, purchase, rating and recommendation checks.
            long castleId = createAndApprove(api, creatorToken, adminToken,
                    "{\"title\":\"Castle Kit\",\"description\":\"Modular castle\",\"category\":\"Building\",\"type\":\"MODEL\",\"price\":250,\"tags\":\"castle,medieval\"}");
            long armorId = createAndApprove(api, creatorToken, adminToken,
                    "{\"title\":\"Epic Armor\",\"description\":\"Armor set\",\"category\":\"Weapons\",\"type\":\"AVATAR_ITEM\",\"price\":100,\"tags\":\"sword,armor\"}");
            long cheapId = createAndApprove(api, creatorToken, adminToken,
                    "{\"title\":\"Jump Script\",\"description\":\"Double jump\",\"category\":\"Movement\",\"type\":\"SCRIPT\",\"price\":50,\"tags\":\"movement,jump\"}");
            long expensiveId = createAndApprove(api, creatorToken, adminToken,
                    "{\"title\":\"Dream World\",\"description\":\"Huge world\",\"category\":\"Worlds\",\"type\":\"MODEL\",\"price\":100000,\"tags\":\"world\"}");
            Response all = api.get("/api/marketplace/listings?sort=price_asc", null);
            assertEquals(5, all.json().get("listings").size());
            assertEquals(cheapId, all.json().get("listings").get(0).getLong("id"));
            assertEquals(1, api.get("/api/marketplace/listings?category=weapons&maxPrice=150", null).json().get("listings").size());
            assertEquals(2, api.get("/api/marketplace/listings?limit=2", null).json().get("listings").size());
            assertStatus(400, api.get("/api/marketplace/listings?sort=bogus", null));
            assertStatus(400, api.get("/api/marketplace/listings?maxPrice=abc", null));

            // Purchase and revenue split.
            assertStatus(401, api.post("/api/marketplace/listings/" + swordId + "/purchase", null, null));
            Response purchase = api.post("/api/marketplace/listings/" + swordId + "/purchase", null, buyerToken);
            assertStatus(200, purchase);
            JsonValue p = purchase.json().get("purchase");
            assertEquals(200, p.getInt("price"));
            assertEquals(140, p.getInt("creatorShare"));
            assertEquals(60, p.getInt("platformShare"));
            assertEquals(300, p.getInt("buyerBalanceAfter"));
            assertEquals(300, api.get("/api/me", buyerToken).json().getInt("balance"));
            assertEquals(640, api.get("/api/me", creatorToken).json().getInt("balance"));
            assertStatus(409, api.post("/api/marketplace/listings/" + swordId + "/purchase", null, buyerToken));
            assertStatus(400, api.post("/api/marketplace/listings/" + cheapId + "/purchase", null, creatorToken));
            assertStatus(402, api.post("/api/marketplace/listings/" + expensiveId + "/purchase", null, buyerToken));
            assertEquals(300, api.get("/api/me", buyerToken).json().getInt("balance"), "failed purchase must not debit");
            assertStatus(404, api.post("/api/marketplace/listings/99999/purchase", null, buyerToken));
            Response wallet = api.get("/api/wallet/history", buyerToken);
            assertStatus(200, wallet);
            assertEquals(300, wallet.json().getInt("balance"));
            assertTrue(wallet.json().get("transactions").toString().contains("purchase"));

            // Ratings.
            Response rated = api.post("/api/marketplace/listings/" + swordId + "/ratings", "{\"rating\":5,\"review\":\"Excellent!\"}", buyerToken);
            assertStatus(201, rated);
            assertEquals(5.0, rated.json().get("listing").getDouble("ratingAverage"), 1.0e-6);
            assertEquals(1, rated.json().get("listing").getInt("ratingCount"));
            assertStatus(403, api.post("/api/marketplace/listings/" + swordId + "/ratings", "{\"rating\":1,\"review\":\"hate\"}", lurkerToken));
            assertStatus(400, api.post("/api/marketplace/listings/" + swordId + "/ratings", "{\"rating\":9}", buyerToken));
            assertStatus(403, api.post("/api/marketplace/listings/" + cheapId + "/ratings", "{\"rating\":5}", buyerToken));
            Response reviews = api.get("/api/marketplace/listings/" + swordId + "/ratings", null);
            assertStatus(200, reviews);
            assertEquals(1, reviews.json().get("reviews").size());
            assertEquals("Excellent!", reviews.json().get("reviews").get(0).getString("text"));
            assertEquals(swordId, api.get("/api/marketplace/listings?minRating=4.5&sort=rating", null).json().get("listings").get(0).getLong("id"));
            assertEquals(cheapId, api.get("/api/marketplace/listings?sort=price_asc", null).json().get("listings").get(0).getLong("id"));

            // Recommendations exclude owned items and favor category/tag affinity.
            Response recs = api.get("/api/marketplace/recommendations?limit=5", buyerToken);
            assertStatus(200, recs);
            JsonValue recList = recs.json().get("listings");
            assertTrue(recList.size > 0);
            assertEquals(armorId, recList.get(0).getLong("id"));
            for (JsonValue value : recList) assertTrue(value.getLong("id") != swordId);

            // Reject flow for human moderation.
            Response meh = api.post("/api/marketplace/listings", "{\"title\":\"Meh Pack\",\"description\":\"meh\",\"category\":\"Misc\",\"type\":\"MODEL\",\"price\":10}", creatorToken);
            assertStatus(201, meh);
            long mehId = meh.json().get("listing").getLong("id");
            Response mehQueue = api.get("/api/moderation/queue", adminToken);
            long mehItem = -1;
            for (JsonValue value : mehQueue.json().get("items")) if (value.getLong("contentId") == mehId) mehItem = value.getLong("id");
            assertTrue(mehItem > 0);
            Response rejected = api.post("/api/moderation/items/" + mehItem + "/reject", "{\"notes\":\"low effort\"}", adminToken);
            assertStatus(200, rejected);
            assertEquals("REJECTED", rejected.json().get("item").getString("status"));
            assertEquals(0, api.get("/api/marketplace/listings?q=Meh", null).json().get("listings").size);

            // Social graph, messaging and parties.
            Response friendRequest = api.post("/api/social/friend-requests", "{\"toUserId\":" + creatorId + "}", buyerToken);
            assertStatus(201, friendRequest);
            assertEquals("PENDING", friendRequest.json().get("request").getString("status"));
            assertEquals(0, api.get("/api/social/friends", creatorToken).json().get("friends").size);
            Response accepted = api.post("/api/social/friend-requests/" + buyerId + "/accept", null, creatorToken);
            assertStatus(200, accepted);
            assertEquals("ACCEPTED", accepted.json().get("request").getString("status"));
            assertEquals(1, api.get("/api/social/friends", creatorToken).json().get("friends").size());
            assertEquals(buyerId, api.get("/api/social/friends", creatorToken).json().get("friends").get(0).asLong());
            assertStatus(409, api.post("/api/social/friend-requests", "{\"toUserId\":" + creatorId + "}", buyerToken));
            assertStatus(400, api.post("/api/social/friend-requests", "{\"toUserId\":" + buyerId + "}", buyerToken));

            Response sent = api.post("/api/social/messages", "{\"toUserId\":" + creatorId + ",\"text\":\"hello damn world\"}", buyerToken);
            assertStatus(201, sent);
            assertEquals("hello d*** world", sent.json().get("message").getString("body"));
            assertStatus(400, api.post("/api/social/messages", "{\"toUserId\":" + creatorId + ",\"text\":\"   \"}", buyerToken));
            Response thread = api.get("/api/social/messages?withUserId=" + buyerId, creatorToken);
            assertStatus(200, thread);
            assertEquals(1, thread.json().get("messages").size());
            assertEquals(buyerId, thread.json().get("messages").get(0).getLong("senderId"));

            Response party = api.post("/api/social/parties", null, creatorToken);
            assertStatus(201, party);
            long partyId = party.json().get("party").getLong("id");
            Response joined = api.post("/api/social/parties/" + partyId + "/join", null, buyerToken);
            assertStatus(200, joined);
            assertEquals(2, joined.json().get("party").get("members").size);
            assertEquals(2, api.get("/api/social/parties/" + partyId, creatorToken).json().get("party").get("members").size);
            Response leftBuyer = api.post("/api/social/parties/" + partyId + "/leave", null, buyerToken);
            assertStatus(200, leftBuyer);
            assertEquals(1, leftBuyer.json().get("party").get("members").size);
            Response leftCreator = api.post("/api/social/parties/" + partyId + "/leave", null, creatorToken);
            assertStatus(200, leftCreator);
            assertEquals(JsonValue.ValueType.nullValue, leftCreator.json().get("party").type());
            assertStatus(404, api.get("/api/social/parties/" + partyId, creatorToken));

            // Encrypted cloud saves, per-player isolation.
            Response save1 = api.put("/api/cloud/saves/slot_1", "{\"payload\":\"{\\\"coins\\\":42}\"}", buyerToken);
            assertStatus(200, save1);
            assertEquals(1, save1.json().get("save").getInt("version"));
            Response save2 = api.put("/api/cloud/saves/slot_1", "{\"payload\":\"{\\\"coins\\\":99}\"}", buyerToken);
            assertStatus(200, save2);
            assertEquals(2, save2.json().get("save").getInt("version"));
            Response fetched = api.get("/api/cloud/saves/slot_1", buyerToken);
            assertStatus(200, fetched);
            assertEquals("{\"coins\":99}", fetched.json().get("save").getString("payload"));
            assertEquals(1, api.get("/api/cloud/saves", buyerToken).json().get("saves").size());
            assertStatus(404, api.get("/api/cloud/saves/slot_1", creatorToken));
            String stored = db.queryOne("SELECT payload FROM cloud_saves WHERE player_id = ? AND slot = 'slot_1'", rs -> rs.getString(1), buyerId);
            assertNotNull(stored);
            assertFalse(stored.contains("coins"));
            assertStatus(200, api.delete("/api/cloud/saves/slot_1", buyerToken));
            assertStatus(404, api.delete("/api/cloud/saves/slot_1", buyerToken));
            assertStatus(404, api.get("/api/cloud/saves/slot_1", buyerToken));
            assertStatus(400, api.put("/api/cloud/saves/slot_1", "{}", buyerToken));
            assertStatus(401, api.get("/api/cloud/saves", null));

            // Analytics ingestion and dashboard summary.
            assertStatus(201, api.post("/api/analytics/events", "{\"gameId\":501,\"type\":\"session_start\"}", buyerToken));
            assertStatus(201, api.post("/api/analytics/events", "{\"gameId\":501,\"type\":\"session_end\",\"payload\":\"seconds=120\"}", buyerToken));
            assertStatus(201, api.post("/api/analytics/events", "{\"gameId\":501,\"type\":\"session_start\"}", creatorToken));
            assertStatus(201, api.post("/api/analytics/events", "{\"gameId\":501,\"type\":\"crash\",\"payload\":\"NPE\"}", creatorToken));
            Response summary = api.get("/api/analytics/games/501/summary", buyerToken);
            assertStatus(200, summary);
            JsonValue s = summary.json().get("summary");
            assertEquals(4, s.getInt("totalEvents"));
            assertEquals(2, s.getInt("uniquePlayers"));
            assertEquals(2, s.getInt("sessions"));
            assertEquals(1, s.getInt("crashes"));
            assertEquals(120.0, s.getDouble("averageSessionSeconds"), 1.0e-6);
            assertEquals(2, s.get("eventCounts").getInt("session_start"));
            assertEquals(1, s.get("eventCounts").getInt("crash"));
            assertStatus(401, api.get("/api/analytics/games/501/summary", null));
            assertStatus(400, api.post("/api/analytics/events", "{\"gameId\":501,\"type\":\"\"}", buyerToken));
            assertStatus(404, api.get("/api/nope", null));
            assertEquals(0, api.get("/api/analytics/games/999/summary", buyerToken).json().get("summary").getInt("totalEvents"));
            assertNotNull(adminDirect.user());
            assertNull(server.marketplace().findListing(999_999));
        } finally {
            server.close();
            db.close();
        }
    }

    private static long createAndApprove(Client api, String creatorToken, String adminToken, String body) throws Exception {
        Response created = api.post("/api/marketplace/listings", body, creatorToken);
        assertStatus(201, created);
        long listingId = created.json().get("listing").getLong("id");
        long itemId = -1;
        Response queue = api.get("/api/moderation/queue", adminToken);
        for (JsonValue value : queue.json().get("items")) {
            if (value.getLong("contentId") == listingId) itemId = value.getLong("id");
        }
        assertTrue(itemId > 0, "moderation item should exist for " + listingId);
        assertStatus(200, api.post("/api/moderation/items/" + itemId + "/approve", "{}", adminToken));
        return listingId;
    }
}
