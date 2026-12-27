package com.javablocks.modelcreator.workspace;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.javablocks.modelcreator.format.ModelRecipe;
import com.javablocks.modelcreator.format.StarterRecipes;
import com.javablocks.modelcreator.javablocks.ExportResult;

class ModelWorkspaceTest {
    @TempDir
    Path tempDir;

    @Test
    void slugifyAndPromptSlugAreSafeAndBounded() {
        assertEquals("crystal-sword", ModelWorkspace.slugify("Crystal Sword!"));
        assertEquals("hello-world-2", ModelWorkspace.slugify("  Hello   World--2  "));
        assertEquals("model", ModelWorkspace.slugify("!!!"));
        assertEquals("model", ModelWorkspace.slugify(null));
        String longSlug = ModelWorkspace.slugify("A".repeat(200));
        assertTrue(longSlug.length() <= 64);
        assertEquals("sleek-orbital-beacon-glowing", ModelWorkspace.suggestSlugFromPrompt("a sleek orbital beacon with a glowing core"));
        assertEquals("model", ModelWorkspace.suggestSlugFromPrompt("the a of"));
        assertThrows(IllegalArgumentException.class, () -> ModelWorkspace.validateSlug("Bad Slug"));
        assertThrows(IllegalArgumentException.class, () -> ModelWorkspace.validateSlug("../escape"));
        assertThrows(IllegalArgumentException.class, () -> ModelWorkspace.validateSlug(""));
        assertEquals("ok-slug_2", ModelWorkspace.validateSlug("ok-slug_2"));
    }

    @Test
    void saveListLoadBuildExportAndDelete() throws Exception {
        ModelWorkspace workspace = new ModelWorkspace(tempDir);
        assertTrue(workspace.listModels().isEmpty());
        ModelRecipe recipe = StarterRecipes.starter("Field Beacon");
        Path file = workspace.saveRecipe("field-beacon", recipe);
        assertEquals(workspace.modelsDir().resolve("field-beacon.model.json"), file);
        assertTrue(Files.isRegularFile(file));

        Path second = workspace.saveRecipe("showcase", StarterRecipes.showcase("Showcase"));
        assertTrue(Files.isRegularFile(second));
        List<ModelEntry> entries = workspace.listModels();
        assertEquals(2, entries.size());
        assertEquals("field-beacon", entries.get(0).slug());
        assertEquals("Field Beacon", entries.get(0).name());
        assertTrue(entries.get(0).valid());
        assertNotNull(entries.get(0).file());
        assertEquals(recipe.parts().size(), entries.get(0).partCount());

        ModelRecipe loaded = workspace.loadRecipe("field-beacon");
        assertEquals(recipe.name(), loaded.name());
        ModelBuild build = workspace.build("field-beacon");
        assertEquals("field-beacon", build.slug());
        assertTrue(build.mesh().triangleCount() > 0);
        assertTrue(build.quality().score() >= 75);
        assertTrue(build.quality().aaaReady());
        assertEquals(recipe.name(), build.recipe().name());

        ExportResult export = workspace.export("field-beacon");
        assertEquals(workspace.exportsDir().resolve("field-beacon"), export.directory());
        assertTrue(Files.isRegularFile(export.objFile()));
        assertTrue(Files.isRegularFile(export.mtlFile()));
        assertTrue(Files.isRegularFile(export.jbmodelFile()));
        assertTrue(Files.isRegularFile(export.sceneFile()));
        assertTrue(export.mesh().triangleCount() > 0);

        ExportResult recipeExport = workspace.exportBuild(workspace.buildRecipe("inline", recipe));
        assertTrue(Files.isRegularFile(recipeExport.objFile()));
        assertEquals(workspace.exportsDir().resolve("inline"), recipeExport.directory());

        assertTrue(workspace.deleteRecipe("showcase"));
        assertFalse(workspace.deleteRecipe("showcase"));
        assertThrows(java.io.IOException.class, () -> workspace.loadRecipe("showcase"));
        assertThrows(IllegalArgumentException.class, () -> workspace.recipePath("Bad Slug"));
    }

    @Test
    void listModelsReportsBrokenRecipesWithoutFailing() throws Exception {
        ModelWorkspace workspace = new ModelWorkspace(tempDir);
        Files.createDirectories(workspace.modelsDir());
        workspace.saveRecipe("good", StarterRecipes.starter("Good"));
        Files.writeString(workspace.modelsDir().resolve("broken.model.json"), "{not valid");
        Files.writeString(workspace.modelsDir().resolve("ignored.txt"), "hello");
        List<ModelEntry> entries = workspace.listModels();
        assertEquals(2, entries.size());
        assertFalse(entries.get(0).valid());
        assertEquals("broken", entries.get(0).slug());
        assertNotNull(entries.get(0).error());
        assertTrue(entries.get(1).valid());
        assertEquals("good", entries.get(1).slug());
    }

    @Test
    void scaffolderWritesCompleteWorkspaceAndRespectsOverwrite() throws Exception {
        Path project = tempDir.resolve("my-models");
        ModelWorkspaceScaffolder scaffolder = new ModelWorkspaceScaffolder();
        ScaffoldResult first = scaffolder.scaffold(project, "My Models", List.of("/opt/modelcreator/bin/modelcreator", "mcp"), false);
        assertEquals(project.toAbsolutePath().normalize(), first.root());
        assertEquals(5, first.created().size());
        assertTrue(first.skipped().isEmpty());
        for (Path expected : List.of(project.resolve("opencode.json"), project.resolve("AGENTS.md"),
                project.resolve("README.md"), project.resolve(".opencode/skills/model-creator/SKILL.md"),
                project.resolve("models/starter.model.json"))) {
            assertTrue(Files.isRegularFile(expected), expected.toString());
        }
        assertTrue(Files.isDirectory(project.resolve("exports")));
        assertEquals(project.resolve("models/starter.model.json"), first.starterRecipe());
        String opencode = Files.readString(project.resolve("opencode.json"));
        assertTrue(opencode.contains("\"$schema\""));
        assertTrue(opencode.contains("\"modelcreator\""));
        assertTrue(opencode.contains("\"type\": \"local\"") || opencode.contains("\"type\":\"local\""));
        assertTrue(opencode.contains("protocol"));
        assertTrue(opencode.contains("legacy"));
        assertTrue(opencode.contains("/opt/modelcreator/bin/modelcreator"));
        assertTrue(Files.readString(project.resolve("AGENTS.md")).contains("AAA"));
        assertTrue(Files.readString(project.resolve("AGENTS.md")).contains("create_model"));
        assertTrue(Files.readString(project.resolve("README.md")).contains("modelcreator ai"));
        String skill = Files.readString(project.resolve(".opencode/skills/model-creator/SKILL.md"));
        assertTrue(skill.startsWith("---\nname: model-creator"));
        assertTrue(skill.contains("AAA quality"));
        ModelWorkspace workspace = new ModelWorkspace(project);
        ModelEntry entry = workspace.listModels().get(0);
        assertTrue(entry.valid(), entry.error());
        assertTrue(entry.name().contains("My Models"));

        Files.writeString(project.resolve("README.md"), "custom");
        ScaffoldResult second = scaffolder.scaffold(project, "My Models", null, false);
        assertTrue(second.created().isEmpty());
        assertEquals(5, second.skipped().size());
        assertEquals("custom", Files.readString(project.resolve("README.md")));
        ScaffoldResult overwrite = scaffolder.scaffold(project, "My Models", null, true);
        assertEquals(5, overwrite.created().size());
        assertTrue(Files.readString(project.resolve("README.md")).contains("ModelCreator workspace"));
        assertTrue(Files.readString(project.resolve("opencode.json")).contains("\"modelcreator\","));
    }
}
