package com.javablocks.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.javablocks.core.node.Node;
import com.javablocks.core.render.MaterialLibrary;
import com.javablocks.core.render.PbrMaterial;
import com.javablocks.modelcreator.format.MaterialSpec;
import com.javablocks.modelcreator.format.ModelRecipe;
import com.javablocks.modelcreator.format.Part;
import com.javablocks.modelcreator.format.Rgb;
import com.javablocks.modelcreator.format.Shape;
import com.javablocks.modelcreator.format.StarterRecipes;
import com.javablocks.modelcreator.javablocks.ExportResult;
import com.javablocks.modelcreator.mesh.MeshBuilder;
import com.javablocks.modelcreator.mesh.ModelMesh;
import com.javablocks.modelcreator.workspace.ModelBuild;
import com.javablocks.modelcreator.workspace.ModelWorkspace;

class ModelSceneInstallerTest {
    @TempDir
    Path tempDir;

    @Test
    void materialDisplayNamesAndMeshIdsAreStable() {
        assertEquals("Brushed Steel", ModelSceneInstaller.materialDisplayName("brushed_steel"));
        assertEquals("Neon Cyan", ModelSceneInstaller.materialDisplayName("neon-cyan"));
        assertEquals("Gold", ModelSceneInstaller.materialDisplayName("gold"));
        assertEquals("Material", ModelSceneInstaller.materialDisplayName("  "));
        assertEquals("arcane-sword__brushed_steel", ModelSceneInstaller.meshId("arcane-sword", "brushed_steel"));
    }

    @Test
    void buildsDetachedModelNodeTreeWithUniqueChildrenMeshAndMaterialProperties() {
        ModelRecipe recipe = StarterRecipes.showcase("Compat Showcase");
        MeshBuilder builder = new MeshBuilder();
        ModelMesh mesh = builder.build(recipe);
        assertTrue(mesh.materialCount() >= 5);
        Node root = ModelSceneInstaller.buildModelNode("compat-showcase", recipe, mesh, "Compat Showcase");
        assertEquals("Compat Showcase", root.getName());
        assertFalse(root.isInsideTree());
        assertEquals("modelcreator", root.getString(ModelSceneInstaller.MODEL_SOURCE_PROPERTY, ""));
        assertEquals("compat-showcase", root.getString(ModelSceneInstaller.MODEL_SLUG_PROPERTY, ""));
        assertEquals(recipe.parts().size(), root.getInt("modelParts", -1));
        assertEquals(mesh.materialCount(), root.getChildCount());
        Set<String> names = new HashSet<>();
        Set<String> meshIds = new HashSet<>();
        for (int i = 0; i < root.getChildCount(); i++) {
            Node child = root.getChild(i);
            assertTrue(names.add(child.getName()), "duplicate child name: " + child.getName());
            String material = child.getString("material", "");
            assertFalse(material.isBlank());
            assertEquals(ModelSceneInstaller.meshId("compat-showcase", material), child.getString("mesh", ""));
            assertTrue(meshIds.add(child.getString("mesh", "")));
            assertEquals(ModelSceneInstaller.materialDisplayName(material), child.getName());
            assertTrue(child.getInt("triangles", -1) > 0);
            assertFalse(child.isInsideTree());
        }
        // Custom root name (used by Studio to avoid sibling collisions) is respected.
        assertEquals("Compat Showcase 2", ModelSceneInstaller.buildModelNode("slug", recipe, mesh, "Compat Showcase 2").getName());
    }

    @Test
    void registersResolvedPbrMaterialsIncludingCustomAndTransparentMaterials() {
        ModelRecipe recipe = new ModelRecipe("Material Probe", "probe", Map.of(
                "mystic_glass", new MaterialSpec(new Rgb(0.2f, 0.5f, 0.9f), 0.1f, 0.05f, new Rgb(0.1f, 0.3f, 0.8f),
                        2.5f, 0.4f, 0.8f, 0.5f, 0.7f)),
                List.of(
                        Part.of("base", new Shape.Box(1f, 1f, 1f), "gold").at(0f, 0.5f, 0f),
                        Part.of("lens", new Shape.Sphere(0.4f, 12, 16), "mystic_glass").at(0f, 1.4f, 0f)));
        ModelMesh mesh = new MeshBuilder().build(recipe);
        MaterialLibrary library = MaterialLibrary.withDefaults();
        ModelSceneInstaller.registerMaterials(library, recipe, mesh);

        PbrMaterial gold = library.find("gold");
        assertNotNull(gold);
        assertEquals("gold", gold.name);
        assertEquals(1f, gold.metallic, 1e-5f);
        assertEquals(0.18f, gold.roughness, 1e-5f);
        assertFalse(gold.isTransparent());

        PbrMaterial custom = library.find("mystic_glass");
        assertNotNull(custom);
        assertEquals(0.2f, custom.baseColor.r, 1e-5f);
        assertEquals(0.5f, custom.baseColor.g, 1e-5f);
        assertEquals(0.9f, custom.baseColor.b, 1e-5f);
        assertEquals(0.4f, custom.baseColor.a, 1e-5f);
        assertEquals(0.1f, custom.metallic, 1e-5f);
        assertEquals(0.05f, custom.roughness, 1e-5f);
        assertEquals(2.5f, custom.emissiveIntensity, 1e-5f);
        assertEquals(0.5f, custom.clearcoat, 1e-5f);
        assertEquals(0.7f, custom.transmission, 1e-5f);
        assertEquals(PbrMaterial.AlphaMode.BLEND, custom.alphaMode);
        assertTrue(custom.isTransparent());
    }

    @Test
    void exportedBundleRoundTripsThroughBundleLoader() throws Exception {
        ModelRecipe recipe = StarterRecipes.showcase("Compat Showcase");
        ModelWorkspace workspace = new ModelWorkspace(tempDir.resolve("ws"));
        ModelBuild build = workspace.buildRecipe("compat-showcase", recipe);
        ExportResult export = workspace.exportBuild(build);
        assertTrue(export.jbmodelFile().toFile().isFile());
        assertTrue(export.objFile().toFile().isFile());

        List<ModelSceneInstaller.ModelBundle> bundles = ModelSceneInstaller.loadExportedBundles(workspace.exportsDir());
        assertEquals(1, bundles.size());
        ModelSceneInstaller.ModelBundle bundle = bundles.get(0);
        assertEquals("compat-showcase", bundle.slug());
        assertEquals("Compat Showcase", bundle.name());
        assertEquals(build.mesh().groups().size(), bundle.groups().size());
        long vertices = 0;
        for (ModelSceneInstaller.BundleGroup group : bundle.groups()) {
            assertEquals(ModelSceneInstaller.meshId("compat-showcase", group.material()), group.meshId());
            assertEquals(0, group.vertices().length % 24, "8 floats per vertex * 3 vertices per triangle");
            assertTrue(group.vertices().length > 0);
            vertices += group.vertices().length / 8;
            assertNotNull(bundle.materials().get(group.material()));
        }
        assertEquals(build.mesh().vertexCount(), vertices);

        PbrMaterial gold = bundle.materials().get("gold");
        assertNotNull(gold);
        assertEquals(1f, gold.metallic, 1e-5f);
        assertEquals(0.18f, gold.roughness, 1e-5f);
        PbrMaterial glass = bundle.materials().get("glass");
        assertNotNull(glass);
        assertTrue(glass.isTransparent());
        assertTrue(glass.baseColor.a < 1f);

        // Materials can be registered from a parsed bundle without GL (mesh upload is tested at runtime).
        MaterialLibrary library = new MaterialLibrary();
        ModelSceneInstaller.registerBundle(null, library, bundle);
        assertNotNull(library.find("glass"));
        assertTrue(library.find("glass").isTransparent());
    }

    @Test
    void malformedOrMissingExportsAreIgnoredSafely() throws Exception {
        assertTrue(ModelSceneInstaller.loadExportedBundles(tempDir.resolve("missing")).isEmpty());
        Path badDir = tempDir.resolve("exports/broken");
        java.nio.file.Files.createDirectories(badDir);
        java.nio.file.Files.writeString(badDir.resolve("broken.jbmodel.json"), "{ not valid json");
        assertTrue(ModelSceneInstaller.loadExportedBundles(tempDir.resolve("exports")).isEmpty());
        // A valid neighbor still loads.
        ModelWorkspace workspace = new ModelWorkspace(tempDir);
        ModelBuild build = workspace.buildRecipe("probe", StarterRecipes.starter("Probe"));
        workspace.exportBuild(build);
        List<ModelSceneInstaller.ModelBundle> bundles = ModelSceneInstaller.loadExportedBundles(workspace.exportsDir());
        assertEquals(1, bundles.size());
        assertEquals("probe", bundles.get(0).slug());
    }
}
