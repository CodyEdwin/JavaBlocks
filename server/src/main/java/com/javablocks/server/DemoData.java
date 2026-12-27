package com.javablocks.server;

import java.util.List;

import com.javablocks.marketplace.AuthResult;
import com.javablocks.marketplace.MarketplaceService;
import com.javablocks.marketplace.ModerationService;
import com.javablocks.marketplace.User;

/** Seeds a local demo account set, approved listings and sample analytics for first-run exploration. */
public final class DemoData {
    public static final String ADMIN_USER = "admin";
    public static final String CREATOR_USER = "creator";
    public static final String PLAYER_USER = "player";
    public static final String DEMO_PASSWORD = "javablocks123";

    private DemoData() {
    }

    public static void seed(ApiServer server) {
        AuthResult admin = server.auth().findByUsername(ADMIN_USER) != null
                ? null : server.auth().registerBootstrapAdmin(ADMIN_USER, DEMO_PASSWORD, "JavaBlocks Admin");
        AuthResult creator = existingOrRegister(server, CREATOR_USER, "Maya Creator", "CREATOR");
        AuthResult player = existingOrRegister(server, PLAYER_USER, "Alex Player", "PLAYER");
        if (server.marketplace().search(new MarketplaceService.ListingQuery()).isEmpty()) {
            User creatorUser = creator.user();
            long[] ids = {
                    publish(server, creatorUser, "Neon Blade Pack", "Five PBR-ready glowing swords with emissive material variants.", "Weapons", "MODEL", 120, "neon,sword,pbr,weapons", adminId(admin, server)),
                    publish(server, creatorUser, "Skyline City Kit", "Modular low-poly buildings, roads, lamps and signage for creator worlds.", "Building", "MODEL", 250, "city,building,modular", adminId(admin, server)),
                    publish(server, creatorUser, "Double Jump Script", "Reusable JB Script movement ability with configurable air jumps.", "Movement", "SCRIPT", 40, "movement,jump,script", adminId(admin, server)),
                    publish(server, creatorUser, "Sunset Skybox HDRI", "Warm sunset sky environment with matching horizon fog preset.", "Environment", "MODEL", 75, "sky,skybox,sunset", adminId(admin, server)),
                    publish(server, creatorUser, "Retro Jump SFX", "Twenty chiptune jump, coin and power-up sound effects.", "Audio", "AUDIO", 25, "retro,sfx,jump", adminId(admin, server))
            };
            if (player != null) {
                server.analytics().recordEvent(1001, player.user().id(), "session_start", "");
                server.analytics().recordEvent(1001, player.user().id(), "session_end", "seconds=420");
                server.analytics().recordEvent(1001, creatorUser.id(), "session_start", "");
                server.analytics().recordEvent(1001, creatorUser.id(), "session_end", "seconds=840");
            }
        }
    }

    private static long adminId(AuthResult admin, ApiServer server) {
        if (admin != null) return admin.user().id();
        User existing = server.auth().findByUsername(ADMIN_USER);
        if (existing != null) return existing.id();
        throw new IllegalStateException("No admin exists for moderation");
    }

    private static AuthResult existingOrRegister(ApiServer server, String username, String displayName, String role) {
        if (server.auth().findByUsername(username) != null) return null;
        return server.auth().register(username, DEMO_PASSWORD, displayName, role, System.currentTimeMillis());
    }

    private static long publish(ApiServer server, User creator, String title, String description, String category,
                                String type, int price, String tags, long moderatorId) {
        MarketplaceService.Listing listing = server.marketplace().createListing(creator.id(), title, description, category, type, price, tags);
        ModerationService.ModerationItem item = server.moderation().submitListing(listing.id(), creator.id());
        server.moderation().moderate(item.id(), moderatorId, true, "seed");
        return listing.id();
    }

    public static List<String> demoUsernames() {
        return List.of(ADMIN_USER, CREATOR_USER, PLAYER_USER);
    }
}
