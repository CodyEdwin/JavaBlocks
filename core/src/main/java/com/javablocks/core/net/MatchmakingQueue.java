package com.javablocks.core.net;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.badlogic.gdx.utils.Array;

/**
 * Region- and skill-aware matchmaking queue. Skill tolerance widens with wait time up to a cap, and
 * teams are formed by alternating sorted players for balanced average skill.
 */
public final class MatchmakingQueue {
    public record Ticket(int playerId, String name, float skill, String region, double enqueuedAtSeconds) {
    }

    public record Match(int id, String region, List<Integer> teamA, List<Integer> teamB, float averageSkill,
                        double createdAtSeconds) {
    }

    private final Array<Ticket> queue = new Array<>(true, 32);
    private final int teamSize;
    private final float baseSkillGap;
    private final float gapGrowthPerSecond;
    private final float maxSkillGap;
    private int nextMatchId = 1;

    public MatchmakingQueue(int teamSize, float baseSkillGap, float gapGrowthPerSecond, float maxSkillGap) {
        if (teamSize < 1) throw new IllegalArgumentException("teamSize must be >= 1");
        if (baseSkillGap < 0f || gapGrowthPerSecond < 0f || maxSkillGap < baseSkillGap) {
            throw new IllegalArgumentException("invalid skill gap parameters");
        }
        this.teamSize = teamSize;
        this.baseSkillGap = baseSkillGap;
        this.gapGrowthPerSecond = gapGrowthPerSecond;
        this.maxSkillGap = maxSkillGap;
    }

    public int enqueue(int playerId, String name, float skill, String region, double nowSeconds) {
        if (!Float.isFinite(skill) || !Float.isFinite((float) nowSeconds) || nowSeconds < 0) {
            throw new IllegalArgumentException("invalid skill or time");
        }
        if (region == null || region.isBlank()) throw new IllegalArgumentException("region required");
        for (int i = 0; i < queue.size; i++) {
            if (queue.get(i).playerId() == playerId) throw new IllegalArgumentException("player already queued: " + playerId);
        }
        queue.add(new Ticket(playerId, name == null ? "Player" + playerId : name, skill, region, nowSeconds));
        return queue.size;
    }

    public boolean cancel(int playerId) {
        for (int i = 0; i < queue.size; i++) {
            if (queue.get(i).playerId() == playerId) {
                queue.removeIndex(i);
                return true;
            }
        }
        return false;
    }

    public int size() {
        return queue.size;
    }

    public boolean contains(int playerId) {
        for (int i = 0; i < queue.size; i++) if (queue.get(i).playerId() == playerId) return true;
        return false;
    }

    public List<Ticket> snapshot() {
        List<Ticket> copy = new ArrayList<>(queue.size);
        for (int i = 0; i < queue.size; i++) copy.add(queue.get(i));
        return List.copyOf(copy);
    }

    /** Finds and removes all currently matchable groups. Safe to call repeatedly. */
    public List<Match> findMatches(double nowSeconds) {
        List<Match> matches = new ArrayList<>();
        Map<String, List<Ticket>> byRegion = new LinkedHashMap<>();
        for (Ticket ticket : queue) byRegion.computeIfAbsent(ticket.region(), key -> new ArrayList<>()).add(ticket);
        List<Ticket> matched = new ArrayList<>();
        int needed = teamSize * 2;
        for (Map.Entry<String, List<Ticket>> entry : byRegion.entrySet()) {
            List<Ticket> region = new ArrayList<>(entry.getValue());
            region.sort(Comparator.comparingDouble(Ticket::skill).thenComparingDouble(Ticket::enqueuedAtSeconds)
                    .thenComparingInt(Ticket::playerId));
            boolean progress = true;
            while (progress && region.size() >= needed) {
                progress = false;
                for (int start = 0; start + needed <= region.size(); start++) {
                    Ticket first = region.get(start);
                    Ticket last = region.get(start + needed - 1);
                    double waited = Math.max(0.0, nowSeconds - first.enqueuedAtSeconds());
                    float allowedGap = Math.min(maxSkillGap, baseSkillGap + gapGrowthPerSecond * (float) waited);
                    if (last.skill() - first.skill() <= allowedGap + 1.0e-4f) {
                        List<Ticket> window = new ArrayList<>(region.subList(start, start + needed));
                        List<Integer> teamA = new ArrayList<>(teamSize);
                        List<Integer> teamB = new ArrayList<>(teamSize);
                        float sum = 0f;
                        for (int i = 0; i < window.size(); i++) {
                            Ticket ticket = window.get(i);
                            sum += ticket.skill();
                            if ((i & 1) == 0) teamA.add(ticket.playerId());
                            else teamB.add(ticket.playerId());
                        }
                        matches.add(new Match(nextMatchId++, entry.getKey(), List.copyOf(teamA), List.copyOf(teamB),
                                sum / window.size(), nowSeconds));
                        matched.addAll(window);
                        region.subList(start, start + needed).clear();
                        progress = true;
                        break;
                    }
                }
            }
        }
        if (!matched.isEmpty()) {
            for (int i = queue.size - 1; i >= 0; i--) {
                if (matched.contains(queue.get(i))) queue.removeIndex(i);
            }
        }
        return matches;
    }

    public int teamSize() {
        return teamSize;
    }
}
