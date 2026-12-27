package com.javablocks.core.ai;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.PriorityQueue;

/**
 * A* pathfinder on a {@link NavigationGrid} with 8-way movement, octile heuristic and no corner
 * cutting through blocked orthogonal neighbors. Returns an empty list when no route exists.
 */
public final class AStarPathfinder {
    private static final double SQRT2 = Math.sqrt(2.0);
    private static final int[][] DIRECTIONS = {
            {1, 0}, {-1, 0}, {0, 1}, {0, -1},
            {1, 1}, {1, -1}, {-1, 1}, {-1, -1}
    };
    private static final double[] COSTS = {1, 1, 1, 1, SQRT2, SQRT2, SQRT2, SQRT2};

    private static final class OpenNode implements Comparable<OpenNode> {
        final int index;
        final double f;

        OpenNode(int index, double f) {
            this.index = index;
            this.f = f;
        }

        @Override
        public int compareTo(OpenNode other) {
            return Double.compare(f, other.f);
        }
    }

    public List<GridPos> findPath(NavigationGrid grid, GridPos start, GridPos goal) {
        if (grid == null || start == null || goal == null) throw new IllegalArgumentException("grid, start and goal required");
        if (!grid.inBounds(start.x(), start.y()) || !grid.inBounds(goal.x(), goal.y())) return List.of();
        if (grid.isBlocked(start.x(), start.y()) || grid.isBlocked(goal.x(), goal.y())) return List.of();
        if (start.equals(goal)) return List.of(start);

        int width = grid.width();
        int height = grid.height();
        int total = width * height;
        int startIndex = start.y() * width + start.x();
        int goalIndex = goal.y() * width + goal.x();
        double[] gScore = new double[total];
        Arrays.fill(gScore, Double.POSITIVE_INFINITY);
        int[] cameFrom = new int[total];
        Arrays.fill(cameFrom, -1);
        boolean[] closed = new boolean[total];
        gScore[startIndex] = 0.0;

        PriorityQueue<OpenNode> open = new PriorityQueue<>();
        open.add(new OpenNode(startIndex, heuristic(start.x(), start.y(), goal.x(), goal.y())));
        boolean found = false;
        while (!open.isEmpty()) {
            OpenNode current = open.poll();
            if (closed[current.index]) continue;
            closed[current.index] = true;
            if (current.index == goalIndex) {
                found = true;
                break;
            }
            int cx = current.index % width;
            int cy = current.index / width;
            for (int d = 0; d < DIRECTIONS.length; d++) {
                int nx = cx + DIRECTIONS[d][0];
                int ny = cy + DIRECTIONS[d][1];
                if (!grid.inBounds(nx, ny) || grid.isBlocked(nx, ny)) continue;
                boolean diagonal = d >= 4;
                if (diagonal && (grid.isBlocked(cx + DIRECTIONS[d][0], cy) || grid.isBlocked(cx, cy + DIRECTIONS[d][1]))) {
                    continue;
                }
                int neighbor = ny * width + nx;
                if (closed[neighbor]) continue;
                double tentative = gScore[current.index] + COSTS[d];
                if (tentative + 1.0e-9 < gScore[neighbor]) {
                    gScore[neighbor] = tentative;
                    cameFrom[neighbor] = current.index;
                    open.add(new OpenNode(neighbor, tentative + heuristic(nx, ny, goal.x(), goal.y())));
                }
            }
        }
        if (!found) return List.of();
        List<GridPos> path = new ArrayList<>();
        for (int index = goalIndex; index != -1; index = cameFrom[index]) {
            path.add(new GridPos(index % width, index / width));
            if (index == startIndex) break;
        }
        Collections.reverse(path);
        return path;
    }

    private static double heuristic(int x, int y, int gx, int gy) {
        int dx = Math.abs(x - gx);
        int dy = Math.abs(y - gy);
        return (dx + dy) + (SQRT2 - 2.0) * Math.min(dx, dy);
    }
}
