package com.javablocks.modelcreator.format;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Semantic validation beyond constructor range checks (polygons, material refs, budget limits). */
public final class RecipeValidator {
    public static final int MAX_PARTS = 200;
    public static final int MAX_TRIANGLES = 300_000;
    public static final int MAX_POLYGON_POINTS = 128;
    public static final int MAX_PROFILE_POINTS = 64;

    private RecipeValidator() {
    }

    public static List<String> validate(ModelRecipe recipe) {
        List<String> errors = new ArrayList<>();
        if (recipe == null) {
            errors.add("recipe is null");
            return errors;
        }
        if (recipe.name().isBlank()) errors.add("name must not be blank");
        if (recipe.name().length() > 120) errors.add("name must be at most 120 characters");
        if (recipe.description().length() > 4000) errors.add("description must be at most 4000 characters");
        for (Map.Entry<String, MaterialSpec> entry : recipe.materials().entrySet()) {
            String key = entry.getKey();
            String path = "materials." + key;
            if (key == null || key.isBlank()) errors.add("material names must not be blank");
            else if (key.length() > 64) errors.add(path + ": material name must be at most 64 characters");
            else if (!key.matches("[A-Za-z0-9_.-]+")) errors.add(path + ": material names may only contain letters, digits, '_', '-' and '.'");
            MaterialSpec m = entry.getValue();
            if (m == null) {
                errors.add(path + " is null");
                continue;
            }
            checkUnit(errors, path + ".baseColor", m.baseColor().r(), m.baseColor().g(), m.baseColor().b());
            checkUnit(errors, path + ".emissive", m.emissive().r(), m.emissive().g(), m.emissive().b());
            checkRange(errors, path + ".metallic", m.metallic(), 0f, 1f);
            checkRange(errors, path + ".roughness", m.roughness(), 0f, 1f);
            checkRange(errors, path + ".opacity", m.opacity(), 0f, 1f);
            checkRange(errors, path + ".reflectance", m.reflectance(), 0f, 1f);
            checkRange(errors, path + ".clearcoat", m.clearcoat(), 0f, 1f);
            checkRange(errors, path + ".transmission", m.transmission(), 0f, 1f);
            if (!Float.isFinite(m.emissiveIntensity()) || m.emissiveIntensity() < 0f) {
                errors.add(path + ".emissiveIntensity must be >= 0");
            }
        }
        if (recipe.parts().isEmpty()) errors.add("parts must contain at least one part");
        if (recipe.parts().size() > MAX_PARTS) errors.add("parts must contain at most " + MAX_PARTS + " parts");
        long triangles = 0;
        for (int i = 0; i < recipe.parts().size(); i++) {
            Part part = recipe.parts().get(i);
            String path = "parts[" + i + "]";
            if (part == null) {
                errors.add(path + " is null");
                continue;
            }
            if (part.name().length() > 80) errors.add(path + ".name must be at most 80 characters");
            if (!MaterialPresets.isKnown(part.material(), recipe.materials())) {
                errors.add(path + ".material: unknown material '" + part.material() + "'. Define it in materials or use one of "
                        + MaterialPresets.names());
            }
            if (part.scale().x() == 0f || part.scale().y() == 0f || part.scale().z() == 0f) {
                errors.add(path + ".scale components cannot be zero");
            }
            if (part.shape() instanceof Shape.Extrude extrude) {
                validatePolygon(errors, path + ".polygon", extrude.polygon());
            } else if (part.shape() instanceof Shape.Lathe lathe) {
                validateProfile(errors, path + ".profile", lathe.profile());
            }
            triangles += estimateTriangles(part.shape());
        }
        if (triangles > MAX_TRIANGLES) {
            errors.add("estimated triangle count " + triangles + " exceeds limit " + MAX_TRIANGLES
                    + " (reduce segments/stacks/slices or part count)");
        }
        return errors;
    }

    public static void requireValid(ModelRecipe recipe) {
        List<String> errors = validate(recipe);
        if (!errors.isEmpty()) {
            throw new RecipeException("Invalid model recipe:\n - " + String.join("\n - ", errors));
        }
    }

    public static long estimateTriangles(Shape shape) {
        return switch (shape) {
            case Shape.Box ignored -> 12L;
            case Shape.Sphere s -> 2L * s.stacks() * s.slices();
            case Shape.Cylinder c -> 4L * c.segments();
            case Shape.Cone c -> 2L * c.segments();
            case Shape.Torus t -> 2L * t.majorSegments() * t.minorSegments();
            case Shape.Capsule c -> 2L * c.segments() * 9L;
            case Shape.Plane ignored -> 2L;
            case Shape.Extrude e -> 2L * (e.polygon().size() - 2) + 2L * e.polygon().size();
            case Shape.Lathe l -> 2L * (l.profile().size() - 1) * l.segments();
        };
    }

    private static void validatePolygon(List<String> errors, String path, List<Vec2> polygon) {
        int n = polygon.size();
        if (n < 3) {
            errors.add(path + " needs at least 3 points");
            return;
        }
        if (n > MAX_POLYGON_POINTS) {
            errors.add(path + " has " + n + " points; limit is " + MAX_POLYGON_POINTS);
            return;
        }
        for (int i = 0; i < n; i++) {
            Vec2 a = polygon.get(i);
            Vec2 b = polygon.get((i + 1) % n);
            if (Math.abs(a.x() - b.x()) < 1.0e-7f && Math.abs(a.y() - b.y()) < 1.0e-7f) {
                errors.add(path + " has duplicate consecutive points at index " + i);
                return;
            }
        }
        for (int i = 0; i < n; i++) {
            Vec2 a = polygon.get(i);
            Vec2 b = polygon.get((i + 1) % n);
            for (int j = i + 1; j < n; j++) {
                if (j == i + 1 || (i == 0 && j == n - 1)) continue;
                Vec2 c = polygon.get(j);
                Vec2 d = polygon.get((j + 1) % n);
                if (segmentsIntersect(a, b, c, d)) {
                    errors.add(path + " is self-intersecting (edges " + i + " and " + j + ")");
                    return;
                }
            }
        }
        double area = signedArea(polygon);
        if (Math.abs(area) < 1.0e-9) {
            errors.add(path + " has zero area (points are collinear)");
        }
    }

    private static void validateProfile(List<String> errors, String path, List<Vec2> profile) {
        if (profile.size() > MAX_PROFILE_POINTS) {
            errors.add(path + " has " + profile.size() + " points; limit is " + MAX_PROFILE_POINTS);
            return;
        }
        boolean anyPositiveRadius = false;
        for (int i = 0; i < profile.size(); i++) {
            Vec2 p = profile.get(i);
            if (p.x() < 0f) errors.add(path + "[" + i + "].radius must be >= 0");
            if (p.x() > 0f) anyPositiveRadius = true;
        }
        if (!anyPositiveRadius) errors.add(path + " must have at least one point with radius > 0");
        boolean distinct = false;
        for (int i = 1; i < profile.size(); i++) {
            Vec2 a = profile.get(i - 1);
            Vec2 b = profile.get(i);
            if (Math.abs(a.x() - b.x()) > 1.0e-7f || Math.abs(a.y() - b.y()) > 1.0e-7f) distinct = true;
        }
        if (!distinct) errors.add(path + " points must not all be identical");
    }

    public static double signedArea(List<Vec2> polygon) {
        double sum = 0;
        int n = polygon.size();
        for (int i = 0; i < n; i++) {
            Vec2 a = polygon.get(i);
            Vec2 b = polygon.get((i + 1) % n);
            sum += (double) a.x() * b.y() - (double) b.x() * a.y();
        }
        return sum * 0.5;
    }

    /** Normalizes a simple polygon to counter-clockwise winding. */
    public static List<Vec2> counterClockwise(List<Vec2> polygon) {
        if (signedArea(polygon) >= 0) return List.copyOf(polygon);
        List<Vec2> reversed = new ArrayList<>(polygon);
        java.util.Collections.reverse(reversed);
        return List.copyOf(reversed);
    }

    private static boolean segmentsIntersect(Vec2 a, Vec2 b, Vec2 c, Vec2 d) {
        double o1 = orient(a, b, c);
        double o2 = orient(a, b, d);
        double o3 = orient(c, d, a);
        double o4 = orient(c, d, b);
        double eps = 1.0e-9;
        if (((o1 > eps && o2 < -eps) || (o1 < -eps && o2 > eps))
                && ((o3 > eps && o4 < -eps) || (o3 < -eps && o4 > eps))) return true;
        return Math.abs(o1) <= eps && onSegment(a, b, c)
                || Math.abs(o2) <= eps && onSegment(a, b, d)
                || Math.abs(o3) <= eps && onSegment(c, d, a)
                || Math.abs(o4) <= eps && onSegment(c, d, b);
    }

    private static double orient(Vec2 a, Vec2 b, Vec2 c) {
        return ((double) b.x() - a.x()) * ((double) c.y() - a.y()) - ((double) b.y() - a.y()) * ((double) c.x() - a.x());
    }

    private static boolean onSegment(Vec2 a, Vec2 b, Vec2 p) {
        return p.x() >= Math.min(a.x(), b.x()) - 1e-9 && p.x() <= Math.max(a.x(), b.x()) + 1e-9
                && p.y() >= Math.min(a.y(), b.y()) - 1e-9 && p.y() <= Math.max(a.y(), b.y()) + 1e-9;
    }

    private static void checkUnit(List<String> errors, String path, float r, float g, float b) {
        if (!inUnit(r) || !inUnit(g) || !inUnit(b)) errors.add(path + " components must be in [0,1]");
    }

    private static boolean inUnit(float value) {
        return Float.isFinite(value) && value >= 0f && value <= 1f;
    }

    private static void checkRange(List<String> errors, String path, float value, float min, float max) {
        if (!Float.isFinite(value) || value < min || value > max) errors.add(path + " must be in [" + min + "," + max + "]");
    }
}
