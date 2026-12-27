package com.javablocks.editor;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.javablocks.core.node.Node;
import com.javablocks.core.render.MaterialLibrary;
import com.javablocks.core.render.MeshData;
import com.javablocks.core.render.PbrMaterial;
import com.javablocks.core.render.ProceduralMeshLibrary;
import com.javablocks.modelcreator.format.MaterialPresets;
import com.javablocks.modelcreator.format.MaterialSpec;
import com.javablocks.modelcreator.format.ModelRecipe;
import com.javablocks.modelcreator.mesh.MeshGroup;
import com.javablocks.modelcreator.mesh.ModelMesh;

/**
 * Bridges ModelCreator output into JavaBlocks Studio's renderer and scene graph.
 *
 * <ul>
 *   <li>Registers every compiled material group as a procedural mesh ({@code <slug>__<material>})
 *       using {@code MeshData.of(interleaved position/normal/uv)} and registers the resolved PBR
 *       material values in the renderer's {@link MaterialLibrary}.</li>
 *   <li>Builds a node tree (one root plus one child per material group) whose properties point at
 *       those mesh ids/material names so the existing renderer draws the generated model.</li>
 *   <li>Loads exported {@code .jbmodel.json} bundles on Studio startup so saved scenes that
 *       reference previously generated models render again.</li>
 * </ul>
 */
public final class ModelSceneInstaller {
    public static final String MODEL_SOURCE_PROPERTY = "modelSource";
    public static final String MODEL_SLUG_PROPERTY = "modelSlug";
    public static final String MODEL_SOURCE_VALUE = "modelcreator";
    public static final String MODEL_FILE_PROPERTY = "modelFile";

    private ModelSceneInstaller() {
    }

    /** Renderer mesh id for a material group of a generated model. */
    public static String meshId(String slug, String material) {
        return slug + "__" + material;
    }

    /** Human-friendly child node name for a material key ("brushed_steel" -> "Brushed Steel"). */
    public static String materialDisplayName(String material) {
        if (material == null || material.isBlank()) return "Material";
        StringBuilder sb = new StringBuilder();
        for (String part : material.trim().split("[_\\-\\s]+")) {
            if (part.isEmpty()) continue;
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(Character.toUpperCase(part.charAt(0)));
            if (part.length() > 1) sb.append(part.substring(1));
        }
        return sb.isEmpty() ? material : sb.toString();
    }

    /** Registers every material group's vertices as a procedural mesh in the renderer. */
    public static void registerMeshes(ProceduralMeshLibrary meshes, String slug, ModelMesh mesh) {
        if (meshes == null || mesh == null) throw new IllegalArgumentException("meshes and mesh required");
        String safeSlug = slug == null || slug.isBlank() ? "model" : slug;
        for (MeshGroup group : mesh.groups()) {
            meshes.register(meshId(safeSlug, group.material()), MeshData.of(group.vertices()));
        }
    }

    /** Registers the resolved PBR materials (presets and recipe custom materials) into the renderer. */
    public static void registerMaterials(MaterialLibrary materials, ModelRecipe recipe, ModelMesh mesh) {
        if (materials == null || recipe == null || mesh == null) throw new IllegalArgumentException("materials, recipe and mesh required");
        for (MeshGroup group : mesh.groups()) {
            MaterialSpec spec = MaterialPresets.resolve(group.material(), recipe.materials());
            materials.register(toPbrMaterial(group.material(), spec));
        }
    }

    /** Converts a ModelCreator material spec into a validated JavaBlocks PBR material. */
    public static PbrMaterial toPbrMaterial(String name, MaterialSpec spec) {
        PbrMaterial material = new PbrMaterial(name)
                .baseColor(spec.baseColor().r(), spec.baseColor().g(), spec.baseColor().b())
                .metallic(spec.metallic())
                .roughness(spec.roughness())
                .reflectance(spec.reflectance())
                .clearcoat(spec.clearcoat(), 0.03f)
                .transmission(spec.transmission())
                .emissive(spec.emissive().r(), spec.emissive().g(), spec.emissive().b(), spec.emissiveIntensity())
                .alpha(spec.opacity());
        if (spec.isTransparent()) material.alphaMode(PbrMaterial.AlphaMode.BLEND);
        return material.validate();
    }

    /**
     * Builds a detached node tree for a generated model: a root node carrying provenance
     * properties and one mesh child per material group. Add the root through
     * {@code EditorModel.addNode(root)} for an undoable insertion.
     */
    public static Node buildModelNode(String slug, ModelRecipe recipe, ModelMesh mesh, String rootName) {
        if (recipe == null || mesh == null) throw new IllegalArgumentException("recipe and mesh required");
        String safeSlug = slug == null || slug.isBlank() ? "model" : slug;
        Node root = new Node(rootName == null || rootName.isBlank() ? recipe.name() : rootName);
        root.setProperty(MODEL_SOURCE_PROPERTY, MODEL_SOURCE_VALUE);
        root.setProperty(MODEL_SLUG_PROPERTY, safeSlug);
        root.setProperty("modelParts", recipe.parts().size());
        Set<String> usedNames = new LinkedHashSet<>();
        for (MeshGroup group : mesh.groups()) {
            String base = materialDisplayName(group.material());
            String name = base;
            int suffix = 2;
            while (!usedNames.add(name)) name = base + " " + suffix++;
            Node child = new Node(name);
            child.setProperty("mesh", meshId(safeSlug, group.material()));
            child.setProperty("material", group.material());
            child.setProperty("triangles", group.triangleCount());
            root.addChild(child);
        }
        return root;
    }

    /** One material group parsed from an exported {@code .jbmodel.json} bundle. */
    public record BundleGroup(String material, String meshId, float[] vertices) {
    }

    /** Parsed exported model bundle (pure data; no GL objects). */
    public record ModelBundle(String slug, String name, List<BundleGroup> groups, Map<String, PbrMaterial> materials) {
        public ModelBundle {
            groups = List.copyOf(groups);
            materials = Map.copyOf(materials);
        }
    }

    /** Loads every exported {@code exports/<slug>/<slug>.jbmodel.json} bundle under {@code exportsDir}. */
    public static List<ModelBundle> loadExportedBundles(Path exportsDir) {
        List<ModelBundle> bundles = new ArrayList<>();
        if (exportsDir == null || !Files.isDirectory(exportsDir)) return bundles;
        try (Stream<Path> dirs = Files.list(exportsDir)) {
            List<Path> sorted = dirs.filter(Files::isDirectory).sorted().toList();
            for (Path dir : sorted) {
                try (Stream<Path> files = Files.list(dir)) {
                    List<Path> models = files.filter(Files::isRegularFile)
                            .filter(p -> p.getFileName().toString().endsWith(".jbmodel.json"))
                            .sorted().toList();
                    for (Path file : models) {
                        try {
                            bundles.add(parseBundle(file));
                        } catch (RuntimeException | IOException ignored) {
                            // Ignore malformed bundles so one bad export never blocks Studio startup.
                        }
                    }
                } catch (IOException ignored) {
                }
            }
        } catch (IOException ignored) {
        }
        return bundles;
    }

    /** Parses one {@code .jbmodel.json} file into renderer-ready groups and PBR materials. */
    public static ModelBundle parseBundle(Path file) throws IOException {
        JsonValue root = new JsonReader().parse(Files.readString(file, StandardCharsets.UTF_8));
        if (root == null || !root.isObject()) throw new IllegalArgumentException("Invalid model bundle: " + file);
        String slug = root.getString("slug", "");
        if (slug.isBlank()) slug = file.getParent() == null ? "model" : file.getParent().getFileName().toString();
        String name = root.getString("name", slug);
        Map<String, PbrMaterial> materials = new LinkedHashMap<>();
        JsonValue mats = root.get("materials");
        if (mats != null && mats.isObject()) {
            for (JsonValue mat = mats.child; mat != null; mat = mat.next) {
                String materialName = mat.getString("name", mat.name == null ? "" : mat.name);
                if (materialName.isBlank()) continue;
                materials.put(materialName, parseMaterial(materialName, mat));
            }
        }
        List<BundleGroup> groups = new ArrayList<>();
        JsonValue mesh = root.get("mesh");
        JsonValue groupArray = mesh != null ? mesh.get("groups") : null;
        if (groupArray != null && groupArray.isArray()) {
            for (JsonValue group = groupArray.child; group != null; group = group.next) {
                String material = group.getString("material", "default");
                String meshId = group.getString("meshId", meshId(slug, material));
                float[] vertices = group.get("vertices") == null ? new float[0] : group.get("vertices").asFloatArray();
                if (vertices.length % (8 * 3) != 0) throw new IllegalArgumentException("Invalid vertex data for " + meshId);
                if (!materials.containsKey(material)) materials.put(material, new PbrMaterial(material));
                groups.add(new BundleGroup(material, meshId, vertices));
            }
        }
        return new ModelBundle(slug, name, groups, materials);
    }

    private static PbrMaterial parseMaterial(String name, JsonValue mat) {
        float[] base = color(mat, "baseColor", 0.8f, 0.8f, 0.8f);
        float[] emissive = color(mat, "emissive", 0f, 0f, 0f);
        PbrMaterial material = new PbrMaterial(name)
                .baseColor(base[0], base[1], base[2])
                .metallic(clamp01(mat.getFloat("metallic", 0f)))
                .roughness(clamp01(mat.getFloat("roughness", 0.65f)))
                .emissive(emissive[0], emissive[1], emissive[2], Math.max(0f, mat.getFloat("emissiveIntensity", 0f)))
                .alpha(clamp01(mat.getFloat("opacity", 1f)))
                .reflectance(clamp01(mat.getFloat("reflectance", 0.5f)))
                .clearcoat(clamp01(mat.getFloat("clearcoat", 0f)), 0.03f)
                .transmission(clamp01(mat.getFloat("transmission", 0f)));
        boolean transparent = mat.getBoolean("transparent", false) || material.baseColor.a < 1f || material.transmission > 0f;
        if (transparent) material.alphaMode(PbrMaterial.AlphaMode.BLEND);
        return material.validate();
    }

    private static float[] color(JsonValue mat, String key, float defaultR, float defaultG, float defaultB) {
        JsonValue value = mat.get(key);
        if (value == null || !value.isArray() || value.size < 3) return new float[]{defaultR, defaultG, defaultB};
        return new float[]{clamp01(value.get(0).asFloat()), clamp01(value.get(1).asFloat()), clamp01(value.get(2).asFloat())};
    }

    private static float clamp01(float value) {
        return Math.max(0f, Math.min(1f, value));
    }

    /** Registers a parsed exported bundle into the renderer (meshes require an active GL context). */
    public static void registerBundle(ProceduralMeshLibrary meshes, MaterialLibrary materials, ModelBundle bundle) {
        if (bundle == null) return;
        for (PbrMaterial material : bundle.materials().values()) materials.register(material);
        if (meshes == null) return;
        for (BundleGroup group : bundle.groups()) {
            meshes.register(group.meshId(), MeshData.of(group.vertices()));
        }
    }

    /**
     * Registers every exported bundle found under {@code exportsDir}; returns the loaded bundles.
     * Call after the renderer (GL context) exists so meshes can be uploaded.
     */
    public static List<ModelBundle> registerExportedBundles(ProceduralMeshLibrary meshes, MaterialLibrary materials, Path exportsDir) {
        List<ModelBundle> bundles = loadExportedBundles(exportsDir);
        for (ModelBundle bundle : bundles) {
            try {
                registerBundle(meshes, materials, bundle);
            } catch (RuntimeException ignored) {
                // Ignore individual bundle failures; valid models still register.
            }
        }
        return bundles;
    }

    /** Convenience for tests/tools: hex string of a PBR material base colour. */
    public static String baseColorHex(PbrMaterial material) {
        return String.format(Locale.ROOT, "#%02X%02X%02X", Math.round(material.baseColor.r * 255f),
                Math.round(material.baseColor.g * 255f), Math.round(material.baseColor.b * 255f));
    }

    /** Convenience for tests/tools: transparent colour helper kept for API completeness. */
    public static Color colorOf(float r, float g, float b, float a) {
        return new Color(r, g, b, a);
    }
}
