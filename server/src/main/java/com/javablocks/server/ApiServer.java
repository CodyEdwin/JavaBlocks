package com.javablocks.server;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.JsonWriter;
import com.javablocks.marketplace.AnalyticsService;
import com.javablocks.marketplace.AuthResult;
import com.javablocks.marketplace.AuthService;
import com.javablocks.marketplace.CloudSaveService;
import com.javablocks.marketplace.Database;
import com.javablocks.marketplace.EconomyService;
import com.javablocks.marketplace.MarketplaceException;
import com.javablocks.marketplace.MarketplaceService;
import com.javablocks.marketplace.ModerationService;
import com.javablocks.marketplace.PasswordHasher;
import com.javablocks.marketplace.SocialService;
import com.javablocks.marketplace.User;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * Local REST backend for JavaBlocks using the JDK HttpServer and the marketplace/auth/social/
 * moderation/cloud-save/analytics services on embedded H2. All responses are JSON; requests are
 * authenticated with bearer session tokens.
 */
public final class ApiServer implements AutoCloseable {
    private final Database db;
    private final AuthService auth;
    private final EconomyService economy;
    private final MarketplaceService marketplace;
    private final ModerationService moderation;
    private final SocialService social;
    private final CloudSaveService cloud;
    private final AnalyticsService analytics;
    private HttpServer http;
    private ExecutorService executor;
    private int port = -1;

    public ApiServer(Database db) {
        this(db, "javablocks-local-development-cloud-secret");
    }

    public ApiServer(Database db, String cloudSecret) {
        if (db == null) throw new IllegalArgumentException("db required");
        this.db = db.migrate();
        this.auth = new AuthService(db, new PasswordHasher(2_000));
        this.economy = new EconomyService(db);
        this.marketplace = new MarketplaceService(db, economy);
        this.moderation = new ModerationService(db, marketplace);
        this.social = new SocialService(db, auth);
        this.cloud = new CloudSaveService(db, cloudSecret);
        this.analytics = new AnalyticsService(db);
    }

    public synchronized void start(int requestedPort) throws IOException {
        if (http != null) throw new IllegalStateException("API server already running");
        http = HttpServer.create(new InetSocketAddress("127.0.0.1", requestedPort), 0);
        AtomicInteger counter = new AtomicInteger();
        executor = Executors.newFixedThreadPool(4, runnable -> {
            Thread thread = new Thread(runnable, "javablocks-api-" + counter.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        });
        http.setExecutor(executor);
        http.createContext("/api", this::handle);
        http.start();
        port = http.getAddress().getPort();
    }

    public int port() {
        return port;
    }

    public AuthService auth() {
        return auth;
    }

    public EconomyService economy() {
        return economy;
    }

    public MarketplaceService marketplace() {
        return marketplace;
    }

    public ModerationService moderation() {
        return moderation;
    }

    public SocialService social() {
        return social;
    }

    public CloudSaveService cloud() {
        return cloud;
    }

    public AnalyticsService analytics() {
        return analytics;
    }

    public Database database() {
        return db;
    }

    @Override
    public synchronized void close() {
        if (http != null) {
            http.stop(0);
            http = null;
        }
        if (executor != null) {
            executor.shutdownNow();
            executor = null;
        }
        port = -1;
    }

    // ---------------------------------------------------------------------------------------------
    // Routing
    // ---------------------------------------------------------------------------------------------

    private void handle(HttpExchange exchange) throws IOException {
        try {
            String method = exchange.getRequestMethod();
            if ("OPTIONS".equals(method)) {
                exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
                exchange.getResponseHeaders().set("Access-Control-Allow-Headers", "Authorization, Content-Type");
                exchange.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, POST, PUT, DELETE, OPTIONS");
                exchange.sendResponseHeaders(204, -1);
                exchange.close();
                return;
            }
            String path = exchange.getRequestURI().getPath();
            if (path.length() > 4 && path.endsWith("/")) path = path.substring(0, path.length() - 1);
            if (!path.startsWith("/api")) throw new ApiException(404, "Not found");
            String[] s = path.substring(4).isEmpty() ? new String[0] : path.substring(5).split("/");
            Map<String, String> query = parseQuery(exchange.getRequestURI().getRawQuery());
            route(exchange, method, s, query);
        } catch (ApiException e) {
            sendError(exchange, e.status(), e.getMessage());
        } catch (MarketplaceException e) {
            sendError(exchange, mapStatus(e.code()), e.getMessage());
        } catch (IllegalArgumentException e) {
            sendError(exchange, 400, e.getMessage() == null ? "Bad request" : e.getMessage());
        } catch (Exception e) {
            sendError(exchange, 500, "Internal server error");
        }
    }

    private void route(HttpExchange exchange, String method, String[] s, Map<String, String> query) throws IOException {
        if (s.length == 1 && s[0].equals("health") && method.equals("GET")) {
            send(exchange, 200, obj("status", "ok", "service", "javablocks", "version", "0.1.0", "database", "h2"));
            return;
        }
        if (s.length >= 2 && s[0].equals("auth")) {
            switch (s[1]) {
                case "register" -> {
                    requireMethod(method, "POST");
                    JsonValue body = parseBody(exchange);
                    AuthResult result = auth.register(reqString(body, "username"), reqString(body, "password"), optString(body, "displayName", null));
                    send(exchange, 201, sessionJson(result));
                    return;
                }
                case "login" -> {
                    requireMethod(method, "POST");
                    JsonValue body = parseBody(exchange);
                    AuthResult result = auth.login(reqString(body, "username"), reqString(body, "password"));
                    send(exchange, 200, sessionJson(result));
                    return;
                }
                case "logout" -> {
                    requireMethod(method, "POST");
                    auth.logout(bearer(exchange));
                    send(exchange, 200, obj("ok", true));
                    return;
                }
            }
        }
        if (s.length == 1 && s[0].equals("me") && method.equals("GET")) {
            User user = requireUser(exchange);
            send(exchange, 200, obj("user", userJson(user), "balance", economy.balance(user.id())));
            return;
        }
        if (s.length >= 2 && s[0].equals("wallet") && s[1].equals("history") && method.equals("GET")) {
            User user = requireUser(exchange);
            List<JsonValue> transactions = new ArrayList<>();
            for (EconomyService.Transaction t : economy.history(user.id(), 50)) {
                transactions.add(obj("id", t.id(), "amount", t.amount(), "reason", t.reason(), "reference", t.reference(), "createdAt", t.createdAt()));
            }
            send(exchange, 200, obj("balance", economy.balance(user.id()), "transactions", transactions));
            return;
        }
        if (s.length >= 2 && s[0].equals("marketplace")) {
            routeMarketplace(exchange, method, s, query);
            return;
        }
        if (s.length >= 2 && s[0].equals("moderation")) {
            routeModeration(exchange, method, s);
            return;
        }
        if (s.length >= 2 && s[0].equals("social")) {
            routeSocial(exchange, method, s, query);
            return;
        }
        if (s.length >= 2 && s[0].equals("cloud") && s[1].equals("saves")) {
            routeCloud(exchange, method, s);
            return;
        }
        if (s.length >= 2 && s[0].equals("analytics")) {
            routeAnalytics(exchange, method, s);
            return;
        }
        throw new ApiException(404, "Not found");
    }

    private void routeMarketplace(HttpExchange exchange, String method, String[] s, Map<String, String> query) throws IOException {
        if (s.length == 2 && s[1].equals("listings")) {
            if (method.equals("GET")) {
                MarketplaceService.ListingQuery q = new MarketplaceService.ListingQuery(
                        query.get("q"), query.get("category"), query.get("type"),
                        query.containsKey("maxPrice") ? parseInt(query.get("maxPrice"), "maxPrice") : null,
                        query.containsKey("minRating") ? parseDouble(query.get("minRating"), "minRating") : null,
                        query.getOrDefault("sort", "newest"),
                        query.containsKey("limit") ? parseInt(query.get("limit"), "limit") : 50);
                send(exchange, 200, obj("listings", listingsJson(marketplace.search(q))));
                return;
            }
            if (method.equals("POST")) {
                User user = requireUser(exchange);
                JsonValue body = parseBody(exchange);
                MarketplaceService.Listing listing = marketplace.createListing(user.id(), reqString(body, "title"),
                        optString(body, "description", ""), reqString(body, "category"), reqString(body, "type"),
                        reqInt(body, "price"), optString(body, "tags", ""));
                moderation.submitListing(listing.id(), user.id());
                send(exchange, 201, obj("listing", listingJson(marketplace.requireListing(listing.id()))));
                return;
            }
        }
        if (s.length == 2 && s[1].equals("recommendations") && method.equals("GET")) {
            User user = requireUser(exchange);
            int limit = query.containsKey("limit") ? parseInt(query.get("limit"), "limit") : 10;
            send(exchange, 200, obj("listings", listingsJson(marketplace.recommendations(user.id(), limit))));
            return;
        }
        if (s.length >= 3) {
            long listingId = parseLong(s[2], "listingId");
            if (s.length == 3 && method.equals("GET")) {
                MarketplaceService.Listing listing = marketplace.requireListing(listingId);
                if (!MarketplaceService.STATUS_APPROVED.equals(listing.status())) throw new ApiException(404, "Listing not available");
                send(exchange, 200, obj("listing", listingJson(listing)));
                return;
            }
            if (s.length == 4 && s[3].equals("purchase") && method.equals("POST")) {
                User user = requireUser(exchange);
                MarketplaceService.PurchaseResult result = marketplace.purchase(listingId, user.id());
                send(exchange, 200, obj("purchase", obj("purchaseId", result.purchaseId(), "listingId", result.listingId(),
                        "buyerId", result.buyerId(), "price", result.price(), "creatorShare", result.creatorShare(),
                        "platformShare", result.platformShare(), "buyerBalanceAfter", result.buyerBalanceAfter()),
                        "balance", economy.balance(user.id())));
                return;
            }
            if (s.length == 4 && s[3].equals("ratings")) {
                if (method.equals("GET")) {
                    List<JsonValue> reviews = new ArrayList<>();
                    for (MarketplaceService.Review r : marketplace.reviews(listingId)) {
                        reviews.add(obj("listingId", r.listingId(), "userId", r.userId(), "username", r.username(),
                                "rating", r.rating(), "text", r.text(), "createdAt", r.createdAt()));
                    }
                    send(exchange, 200, obj("reviews", reviews));
                    return;
                }
                if (method.equals("POST")) {
                    User user = requireUser(exchange);
                    JsonValue body = parseBody(exchange);
                    MarketplaceService.Listing updated = marketplace.rateListing(listingId, user.id(), reqInt(body, "rating"), optString(body, "review", ""));
                    send(exchange, 201, obj("listing", listingJson(updated)));
                    return;
                }
            }
        }
        throw new ApiException(404, "Not found");
    }

    private void routeModeration(HttpExchange exchange, String method, String[] s) throws IOException {
        if (s.length == 2 && s[1].equals("queue") && method.equals("GET")) {
            auth.requireRole(bearer(exchange), AuthService.ROLE_MODERATOR, AuthService.ROLE_ADMIN);
            List<JsonValue> items = new ArrayList<>();
            for (ModerationService.ModerationItem item : moderation.queue()) items.add(moderationJson(item));
            send(exchange, 200, obj("items", items));
            return;
        }
        if (s.length == 4 && s[1].equals("items") && (s[3].equals("approve") || s[3].equals("reject")) && method.equals("POST")) {
            User moderator = auth.requireRole(bearer(exchange), AuthService.ROLE_MODERATOR, AuthService.ROLE_ADMIN);
            long itemId = parseLong(s[2], "itemId");
            JsonValue body = parseOptionalBody(exchange);
            boolean approve = s[3].equals("approve");
            ModerationService.ModerationItem item = moderation.moderate(itemId, moderator.id(), approve, optString(body, "notes", ""));
            send(exchange, 200, obj("item", moderationJson(item)));
            return;
        }
        throw new ApiException(404, "Not found");
    }

    private void routeSocial(HttpExchange exchange, String method, String[] s, Map<String, String> query) throws IOException {
        if (s.length == 2 && s[1].equals("friends") && method.equals("GET")) {
            User user = requireUser(exchange);
            send(exchange, 200, obj("friends", social.friends(user.id())));
            return;
        }
        if (s.length == 2 && s[1].equals("friend-requests") && method.equals("POST")) {
            User user = requireUser(exchange);
            JsonValue body = parseBody(exchange);
            SocialService.FriendRequest request = social.sendFriendRequest(user.id(), reqLong(body, "toUserId"));
            send(exchange, 201, obj("request", requestJson(request)));
            return;
        }
        if (s.length == 4 && s[1].equals("friend-requests") && s[3].equals("accept") && method.equals("POST")) {
            User user = requireUser(exchange);
            long fromId = parseLong(s[2], "fromUserId");
            SocialService.FriendRequest request = social.acceptFriendRequest(fromId, user.id());
            send(exchange, 200, obj("request", requestJson(request)));
            return;
        }
        if (s.length == 2 && s[1].equals("messages")) {
            User user = requireUser(exchange);
            if (method.equals("POST")) {
                JsonValue body = parseBody(exchange);
                SocialService.SocialMessage message = social.sendMessage(user.id(), reqLong(body, "toUserId"), reqString(body, "text"));
                send(exchange, 201, obj("message", messageJson(message)));
                return;
            }
            if (method.equals("GET")) {
                long withUserId = parseLong(query.get("withUserId"), "withUserId");
                List<JsonValue> messages = new ArrayList<>();
                for (SocialService.SocialMessage message : social.messagesBetween(user.id(), withUserId)) messages.add(messageJson(message));
                send(exchange, 200, obj("messages", messages));
                return;
            }
        }
        if (s.length >= 2 && s[1].equals("parties")) {
            User user = requireUser(exchange);
            if (s.length == 2 && method.equals("POST")) {
                send(exchange, 201, obj("party", partyJson(social.createParty(user.id()))));
                return;
            }
            if (s.length >= 3) {
                long partyId = parseLong(s[2], "partyId");
                if (s.length == 3 && method.equals("GET")) {
                    send(exchange, 200, obj("party", partyJson(social.party(partyId))));
                    return;
                }
                if (s.length == 4 && s[3].equals("join") && method.equals("POST")) {
                    send(exchange, 200, obj("party", partyJson(social.joinParty(partyId, user.id()))));
                    return;
                }
                if (s.length == 4 && s[3].equals("leave") && method.equals("POST")) {
                    SocialService.Party party = social.leaveParty(partyId, user.id());
                    send(exchange, 200, obj("party", party == null ? new JsonValue(JsonValue.ValueType.nullValue) : partyJson(party)));
                    return;
                }
            }
        }
        throw new ApiException(404, "Not found");
    }

    private void routeCloud(HttpExchange exchange, String method, String[] s) throws IOException {
        User user = requireUser(exchange);
        if (s.length == 2 && method.equals("GET")) {
            List<JsonValue> saves = new ArrayList<>();
            for (CloudSaveService.CloudSave save : cloud.listSaves(user.id())) saves.add(saveJson(save));
            send(exchange, 200, obj("saves", saves));
            return;
        }
        if (s.length == 3) {
            String slot = s[2];
            if (method.equals("GET")) {
                CloudSaveService.CloudSave save = cloud.getSave(user.id(), slot);
                if (save == null) throw new ApiException(404, "No save in slot " + slot);
                send(exchange, 200, obj("save", saveJson(save)));
                return;
            }
            if (method.equals("PUT")) {
                JsonValue body = parseBody(exchange);
                CloudSaveService.CloudSave save = cloud.putSave(user.id(), slot, reqString(body, "payload"));
                send(exchange, 200, obj("save", saveJson(save)));
                return;
            }
            if (method.equals("DELETE")) {
                boolean deleted = cloud.deleteSave(user.id(), slot);
                send(exchange, deleted ? 200 : 404, obj("deleted", deleted));
                return;
            }
        }
        throw new ApiException(404, "Not found");
    }

    private void routeAnalytics(HttpExchange exchange, String method, String[] s) throws IOException {
        if (s.length == 2 && s[1].equals("events") && method.equals("POST")) {
            User user = requireUser(exchange);
            JsonValue body = parseBody(exchange);
            long gameId = reqLong(body, "gameId");
            String eventType = reqString(body, "type");
            String payload = optString(body, "payload", "");
            long id = analytics.recordEvent(gameId, user.id(), eventType, payload);
            send(exchange, 201, obj("id", id));
            return;
        }
        if (s.length == 4 && s[1].equals("games") && s[3].equals("summary") && method.equals("GET")) {
            requireUser(exchange);
            AnalyticsService.AnalyticsSummary summary = analytics.summary(parseLong(s[2], "gameId"));
            send(exchange, 200, obj("summary", summaryJson(summary)));
            return;
        }
        throw new ApiException(404, "Not found");
    }

    // ---------------------------------------------------------------------------------------------
    // Request helpers
    // ---------------------------------------------------------------------------------------------

    private User requireUser(HttpExchange exchange) {
        return auth.authenticate(bearer(exchange));
    }

    private static String bearer(HttpExchange exchange) {
        String header = exchange.getRequestHeaders().getFirst("Authorization");
        if (header == null || !header.startsWith("Bearer ") || header.substring(7).isBlank()) {
            throw new ApiException(401, "Missing bearer token");
        }
        return header.substring(7).trim();
    }

    private static void requireMethod(String method, String expected) {
        if (!method.equals(expected)) throw new ApiException(405, "Method not allowed");
    }

    private static JsonValue parseBody(HttpExchange exchange) throws IOException {
        byte[] bytes = readBody(exchange);
        if (bytes.length == 0) throw new ApiException(400, "JSON body required");
        return parseJson(bytes);
    }

    private static JsonValue parseOptionalBody(HttpExchange exchange) throws IOException {
        byte[] bytes = readBody(exchange);
        if (bytes.length == 0) return new JsonValue(JsonValue.ValueType.object);
        return parseJson(bytes);
    }

    private static byte[] readBody(HttpExchange exchange) throws IOException {
        try (InputStream input = exchange.getRequestBody()) {
            return input.readAllBytes();
        }
    }

    private static JsonValue parseJson(byte[] bytes) {
        try {
            JsonValue value = new JsonReader().parse(new String(bytes, StandardCharsets.UTF_8));
            if (value == null || !value.isObject()) throw new ApiException(400, "JSON object required");
            return value;
        } catch (ApiException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new ApiException(400, "Malformed JSON body");
        }
    }

    private static String reqString(JsonValue object, String key) {
        JsonValue value = object.get(key);
        if (value == null || !value.isString()) throw new ApiException(400, "Missing string field: " + key);
        return value.asString();
    }

    private static String optString(JsonValue object, String key, String defaultValue) {
        JsonValue value = object.get(key);
        return value != null && value.isString() ? value.asString() : defaultValue;
    }

    private static long reqLong(JsonValue object, String key) {
        JsonValue value = object.get(key);
        if (value == null || !value.isNumber()) throw new ApiException(400, "Missing numeric field: " + key);
        return value.asLong();
    }

    private static int reqInt(JsonValue object, String key) {
        JsonValue value = object.get(key);
        if (value == null || !value.isNumber()) throw new ApiException(400, "Missing numeric field: " + key);
        return value.asInt();
    }

    private static int parseInt(String raw, String label) {
        try {
            return Integer.parseInt(raw);
        } catch (RuntimeException e) {
            throw new ApiException(400, "Invalid integer: " + label);
        }
    }

    private static long parseLong(String raw, String label) {
        if (raw == null) throw new ApiException(400, "Missing " + label);
        try {
            return Long.parseLong(raw);
        } catch (RuntimeException e) {
            throw new ApiException(400, "Invalid integer: " + label);
        }
    }

    private static double parseDouble(String raw, String label) {
        try {
            return Double.parseDouble(raw);
        } catch (RuntimeException e) {
            throw new ApiException(400, "Invalid number: " + label);
        }
    }

    private static Map<String, String> parseQuery(String rawQuery) {
        Map<String, String> result = new LinkedHashMap<>();
        if (rawQuery == null || rawQuery.isEmpty()) return result;
        for (String pair : rawQuery.split("&")) {
            int eq = pair.indexOf('=');
            String key = URLDecoder.decode(eq < 0 ? pair : pair.substring(0, eq), StandardCharsets.UTF_8);
            String value = eq < 0 ? "" : URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8);
            result.put(key, value);
        }
        return result;
    }

    private static int mapStatus(MarketplaceException.Code code) {
        return switch (code) {
            case VALIDATION -> 400;
            case UNAUTHORIZED -> 401;
            case FORBIDDEN -> 403;
            case NOT_FOUND -> 404;
            case CONFLICT -> 409;
            case INSUFFICIENT_FUNDS -> 402;
        };
    }

    // ---------------------------------------------------------------------------------------------
    // JSON serialization
    // ---------------------------------------------------------------------------------------------

    private static void sendError(HttpExchange exchange, int status, String message) throws IOException {
        send(exchange, status, obj("error", message == null ? "Error" : message));
    }

    private static void send(HttpExchange exchange, int status, JsonValue body) throws IOException {
        byte[] bytes = body.toJson(JsonWriter.OutputType.json).getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        exchange.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(bytes);
        }
    }

    private static JsonValue obj(Object... keyValues) {
        JsonValue object = new JsonValue(JsonValue.ValueType.object);
        for (int i = 0; i + 1 < keyValues.length; i += 2) object.addChild((String) keyValues[i], convert(keyValues[i + 1]));
        return object;
    }

    private static JsonValue convert(Object value) {
        if (value == null) return new JsonValue(JsonValue.ValueType.nullValue);
        if (value instanceof JsonValue json) return json;
        if (value instanceof String s) return new JsonValue(s);
        if (value instanceof Boolean b) return new JsonValue(b);
        if (value instanceof Integer || value instanceof Long || value instanceof Short || value instanceof Byte) {
            return new JsonValue(((Number) value).longValue());
        }
        if (value instanceof Number n) return new JsonValue(n.doubleValue());
        if (value instanceof Map<?, ?> map) {
            JsonValue object = new JsonValue(JsonValue.ValueType.object);
            for (Map.Entry<?, ?> entry : map.entrySet()) object.addChild(String.valueOf(entry.getKey()), convert(entry.getValue()));
            return object;
        }
        if (value instanceof Iterable<?> iterable) {
            JsonValue array = new JsonValue(JsonValue.ValueType.array);
            for (Object item : iterable) array.addChild(convert(item));
            return array;
        }
        return new JsonValue(String.valueOf(value));
    }

    private static JsonValue sessionJson(AuthResult result) {
        return obj("token", result.token(), "expiresAt", result.expiresAt(), "user", userJson(result.user()));
    }

    private static JsonValue userJson(User user) {
        return obj("id", user.id(), "username", user.username(), "displayName", user.displayName(),
                "role", user.role(), "createdAt", user.createdAt());
    }

    private static JsonValue listingJson(MarketplaceService.Listing l) {
        return obj("id", l.id(), "creatorId", l.creatorId(), "title", l.title(), "description", l.description(),
                "category", l.category(), "assetType", l.assetType(), "price", l.price(), "status", l.status(),
                "ratingAverage", l.ratingAverage(), "ratingCount", l.ratingCount(), "downloads", l.downloads(),
                "tags", l.tags(), "createdAt", l.createdAt());
    }

    private static List<JsonValue> listingsJson(List<MarketplaceService.Listing> listings) {
        List<JsonValue> result = new ArrayList<>(listings.size());
        for (MarketplaceService.Listing listing : listings) result.add(listingJson(listing));
        return result;
    }

    private static JsonValue moderationJson(ModerationService.ModerationItem item) {
        return obj("id", item.id(), "contentType", item.contentType(), "contentId", item.contentId(),
                "reporterId", item.reporterId(), "reason", item.reason(), "status", item.status(), "createdAt", item.createdAt());
    }

    private static JsonValue requestJson(SocialService.FriendRequest request) {
        return obj("fromUserId", request.fromUserId(), "toUserId", request.toUserId(), "status", request.status(), "createdAt", request.createdAt());
    }

    private static JsonValue messageJson(SocialService.SocialMessage message) {
        return obj("id", message.id(), "senderId", message.senderId(), "recipientId", message.recipientId(),
                "body", message.body(), "createdAt", message.createdAt());
    }

    private static JsonValue partyJson(SocialService.Party party) {
        return obj("id", party.id(), "leaderId", party.leaderId(), "members", party.members(), "createdAt", party.createdAt());
    }

    private static JsonValue saveJson(CloudSaveService.CloudSave save) {
        return obj("playerId", save.playerId(), "slot", save.slot(), "payload", save.payload(),
                "version", save.version(), "updatedAt", save.updatedAt());
    }

    private static JsonValue summaryJson(AnalyticsService.AnalyticsSummary summary) {
        return obj("gameId", summary.gameId(), "totalEvents", summary.totalEvents(), "uniquePlayers", summary.uniquePlayers(),
                "sessions", summary.sessions(), "crashes", summary.crashes(),
                "averageSessionSeconds", summary.averageSessionSeconds(), "eventCounts", summary.eventCounts());
    }
}
