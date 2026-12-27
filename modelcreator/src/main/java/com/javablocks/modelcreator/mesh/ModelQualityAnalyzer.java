package com.javablocks.modelcreator.mesh;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.javablocks.modelcreator.format.MaterialPresets;
import com.javablocks.modelcreator.format.MaterialSpec;
import com.javablocks.modelcreator.format.ModelRecipe;
import com.javablocks.modelcreator.format.Part;
import com.javablocks.modelcreator.format.Shape;

/**
 * Deterministic heuristic that scores how close a procedural model is to a detailed, AAA-style
 * hero asset. It is intentionally guidance-oriented, not a claim of film-grade quality.
 */
public final class ModelQualityAnalyzer {
    public static QualityReport analyze(ModelRecipe recipe) {
        return analyze(recipe, new MeshBuilder().build(recipe));
    }

    public static QualityReport analyze(ModelRecipe recipe, ModelMesh mesh) {
        int parts = recipe.parts().size();
        int materials = mesh.materialCount();
        int triangles = mesh.triangleCount();
        Set<String> shapes = new LinkedHashSet<>();
        Set<String> distinctMaterials = new LinkedHashSet<>();
        Set<Integer> layers = new HashSet<>();
        for (Part part : recipe.parts()) {
            shapes.add(part.shape().type());
            distinctMaterials.add(part.material());
            layers.add(Math.round(part.position().y() * 20f));
        }
        int distinctShapes = shapes.size();
        List<String> strengths = new ArrayList<>();
        List<String> warnings = new ArrayList<>();

        int partScore;
        if (parts >= 24) { partScore = 25; strengths.add("Rich part count (" + parts + ") for layered hero-asset detail"); }
        else if (parts >= 16) partScore = 22;
        else if (parts >= 10) partScore = 18;
        else if (parts >= 6) partScore = 13;
        else if (parts >= 3) partScore = 7;
        else partScore = 2;
        if (parts < 3) warnings.add("Only " + parts + " part(s): build the object from layered parts, not a single primitive.");
        else if (parts < 6) warnings.add("Part count " + parts + " is low: add panels, trims, collars, bolts, vents, insets and greebles.");
        else if (parts < 16) warnings.add("Part count " + parts + " can go higher for AAA density (target 20-80 parts for hero assets).");

        int materialScore;
        if (materials >= 4) { materialScore = 15; strengths.add("Coordinated material palette (" + materials + " materials)"); }
        else if (materials == 3) materialScore = 14;
        else if (materials == 2) materialScore = 10;
        else materialScore = 3;
        if (materials < 2) warnings.add("Only one material is used: add secondary materials, trim metals, accent colors and contrast roughness/metalness.");
        else if (materials < 3) warnings.add("Use at least 3 materials (primary body, secondary trim, accent/emissive) for visual definition.");

        int shapeScore;
        if (distinctShapes >= 5) { shapeScore = 15; strengths.add("Strong shape vocabulary (" + distinctShapes + " shape families)"); }
        else if (distinctShapes == 4) shapeScore = 13;
        else if (distinctShapes == 3) shapeScore = 10;
        else if (distinctShapes == 2) shapeScore = 6;
        else shapeScore = 2;
        if (distinctShapes < 3) warnings.add("Use at least 3 shape families (boxes + cylinders + spheres/tori/extrudes/lathes) to avoid a blocky placeholder look.");

        int detailScore;
        if (triangles > 280_000) { detailScore = 4; warnings.add("Triangle count " + triangles + " is near the 300k budget; reduce tiny greeble segments."); }
        else if (triangles >= 5_000) { detailScore = 15; strengths.add("Healthy geometry budget (" + triangles + " triangles)"); }
        else if (triangles >= 1_500) detailScore = 12;
        else if (triangles >= 500) detailScore = 9;
        else if (triangles >= 150) detailScore = 5;
        else detailScore = 2;
        if (triangles < 500) warnings.add("Geometry budget is low (" + triangles + " triangles): raise segments on silhouette-critical curves and add detail parts.");

        float[] min = mesh.boundsMin();
        float[] max = mesh.boundsMax();
        int groundScore;
        if (min[1] >= -0.02f && min[1] <= 0.25f) { groundScore = 10; strengths.add("Model is grounded near y=0"); }
        else if (min[1] >= -0.05f && min[1] <= 0.5f) groundScore = 7;
        else groundScore = 2;
        if (min[1] < -0.05f) warnings.add("Geometry extends below y=0 (min y=" + fmt(min[1]) + "); re-ground the base to y=0.");
        else if (min[1] > 0.5f) warnings.add("Geometry floats above the ground (min y=" + fmt(min[1]) + "); move the base to y=0.");

        boolean emissiveAccent = false;
        boolean customMaterial = false;
        for (String material : distinctMaterials) {
            MaterialSpec spec;
            try {
                spec = MaterialPresets.resolve(material, recipe.materials());
            } catch (IllegalArgumentException e) {
                continue;
            }
            if (spec.emissiveIntensity() > 0f && (spec.emissive().r() > 0.01f || spec.emissive().g() > 0.01f || spec.emissive().b() > 0.01f)) {
                emissiveAccent = true;
            }
            if (recipe.materials().containsKey(material)) customMaterial = true;
        }
        int materialDepthScore = (emissiveAccent || customMaterial) ? 10 : 3;
        if (!emissiveAccent && !customMaterial) {
            warnings.add("No custom material or emissive accent: define 1-2 custom PBR materials and a restrained emissive accent for focal points.");
        } else if (emissiveAccent) {
            strengths.add("Emissive accent present");
        }

        int layerScore;
        if (layers.size() >= 5) { layerScore = 10; strengths.add("Multi-level vertical composition (" + layers.size() + " layers)"); }
        else if (layers.size() >= 3) layerScore = 7;
        else if (layers.size() == 2) layerScore = 4;
        else layerScore = 1;
        if (layers.size() < 3 && parts >= 3) warnings.add("Most parts share one height: stack silhouettes, overhangs, collars and recessed layers.");

        int score = partScore + materialScore + shapeScore + detailScore + groundScore + materialDepthScore + layerScore;
        score = Math.max(0, Math.min(100, score));
        boolean aaaReady = score >= 75 && parts >= 12 && materials >= 3 && distinctShapes >= 3
                && min[1] >= -0.05f && triangles >= 500;
        String grade = score >= 85 ? "S" : score >= 75 ? "A" : score >= 60 ? "B" : score >= 40 ? "C" : "D";
        // A sparse model cannot earn the top grades even if variety pushes its numeric score high.
        if (!aaaReady && (grade.equals("S") || grade.equals("A"))) grade = "B";
        if (!aaaReady && warnings.isEmpty()) warnings.add("Add more layered details and material variation to reach the AAA-ready threshold.");
        float height = max[1] - min[1];
        if (height > 0f && (max[0] - min[0]) > height * 8f && (max[2] - min[2]) > height * 8f) {
            warnings.add("Model is extremely flat; add vertical structure and silhouette height.");
        }
        return new QualityReport(score, grade, aaaReady, parts, materials, triangles, distinctShapes, strengths, warnings);
    }

    private static String fmt(float value) {
        return String.format(java.util.Locale.ROOT, "%.3f", value);
    }
}
