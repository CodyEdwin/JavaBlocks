package com.javablocks.marketplace;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Gameplay analytics ingestion and developer dashboard summaries (retention, sessions, crashes). */
public final class AnalyticsService {
    public record AnalyticsSummary(long gameId, int totalEvents, int uniquePlayers, int sessions, int crashes,
                                   double averageSessionSeconds, Map<String, Integer> eventCounts) {
        public AnalyticsSummary {
            eventCounts = Map.copyOf(eventCounts);
        }
    }

    private final Database db;

    public AnalyticsService(Database db) {
        if (db == null) throw new IllegalArgumentException("db required");
        this.db = db.migrate();
    }

    public long recordEvent(long gameId, long playerId, String eventType, String payload) {
        return recordEvent(gameId, playerId, eventType, payload, System.currentTimeMillis());
    }

    public long recordEvent(long gameId, long playerId, String eventType, String payload, long timestampMillis) {
        if (gameId < 0 || playerId < 0) throw new MarketplaceException(MarketplaceException.Code.VALIDATION, "gameId/playerId must be >= 0");
        if (eventType == null || eventType.isBlank() || eventType.length() > 64) {
            throw new MarketplaceException(MarketplaceException.Code.VALIDATION, "invalid event type");
        }
        String safePayload = payload == null ? "" : payload;
        if (safePayload.length() > 2000) throw new MarketplaceException(MarketplaceException.Code.VALIDATION, "payload too long");
        return db.inTransaction(connection -> db.insert(connection,
                "INSERT INTO analytics_events(game_id, player_id, event_type, payload, created_at) VALUES (?,?,?,?,?)",
                gameId, playerId, eventType, safePayload, timestampMillis));
    }

    public AnalyticsSummary summary(long gameId) {
        Map<String, Object> totals = db.queryOne("""
                SELECT COUNT(*), COUNT(DISTINCT player_id),
                  SUM(CASE WHEN event_type = 'session_start' THEN 1 ELSE 0 END),
                  SUM(CASE WHEN event_type = 'crash' THEN 1 ELSE 0 END)
                FROM analytics_events WHERE game_id = ?
                """, rs -> {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("total", rs.getInt(1));
            map.put("players", rs.getInt(2));
            map.put("sessions", rs.getInt(3));
            map.put("crashes", rs.getInt(4));
            return map;
        }, gameId);
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (Object[] row : db.query("SELECT event_type, COUNT(*) FROM analytics_events WHERE game_id = ? GROUP BY event_type ORDER BY event_type",
                rs -> new Object[]{rs.getString(1), rs.getInt(2)}, gameId)) {
            counts.put((String) row[0], (Integer) row[1]);
        }
        double avgSessionSeconds = 0.0;
        List<String> payloads = db.query("SELECT payload FROM analytics_events WHERE game_id = ? AND event_type = 'session_end'", rs -> rs.getString(1), gameId);
        int parsed = 0;
        double totalSeconds = 0.0;
        for (String payload : payloads) {
            if (payload == null) continue;
            for (String token : payload.split("[;&,]")) {
                String trimmed = token.trim();
                if (trimmed.startsWith("seconds=")) {
                    try {
                        double seconds = Double.parseDouble(trimmed.substring("seconds=".length()));
                        if (Double.isFinite(seconds) && seconds >= 0) {
                            totalSeconds += seconds;
                            parsed++;
                        }
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
        }
        if (parsed > 0) avgSessionSeconds = totalSeconds / parsed;
        return new AnalyticsSummary(gameId,
                totals == null ? 0 : (Integer) totals.get("total"),
                totals == null ? 0 : (Integer) totals.get("players"),
                totals == null ? 0 : ((Number) totals.get("sessions")).intValue(),
                totals == null ? 0 : ((Number) totals.get("crashes")).intValue(),
                avgSessionSeconds, counts);
    }

    public List<String> recentEventTypes(long gameId, int limit) {
        int capped = Math.max(1, Math.min(200, limit));
        return db.query("SELECT event_type FROM analytics_events WHERE game_id = ? ORDER BY id DESC LIMIT ?", rs -> rs.getString(1), gameId, capped);
    }
}
