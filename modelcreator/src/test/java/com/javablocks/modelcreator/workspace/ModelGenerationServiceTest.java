package com.javablocks.modelcreator.workspace;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.javablocks.modelcreator.format.ModelRecipe;
import com.javablocks.modelcreator.format.ModelRecipeJson;
import com.javablocks.modelcreator.format.Part;
import com.javablocks.modelcreator.format.Shape;
import com.javablocks.modelcreator.format.StarterRecipes;
import com.javablocks.modelcreator.opencode.ModelGenerationResult;
import com.javablocks.modelcreator.opencode.OpenCodeClient;
import com.javablocks.modelcreator.opencode.OpenCodeResult;

class ModelGenerationServiceTest {
    @TempDir
    Path tempDir;

    @Test
    void promptToModelRunsDraftAndRefineAndRenamesToRecipeSlug() throws Exception {
        ModelRecipe draft = simple("Arcane Crystal Blade", "draft");
        ModelRecipe refined = StarterRecipes.starter("Arcane Crystal Blade");
        ScriptedClient client = new ScriptedClient(List.of(recipeReply(draft), recipeReply(refined)));
        ModelWorkspace workspace = new ModelWorkspace(tempDir);
        ModelGenerationService service = new ModelGenerationService(workspace, client, true);
        ModelGenerationResult result = service.generate("build a detailed arcane crystal blade with glowing runes", null);
        assertTrue(result.success(), result.error());
        assertTrue(result.refined());
        assertEquals(2, client.prompts.size());
        assertTrue(client.prompts.get(0).contains("AAA QUALITY MANDATE"));
        assertTrue(client.prompts.get(0).contains("arcane crystal blade"));
        assertTrue(client.prompts.get(1).contains("AAA art director"));
        assertTrue(client.prompts.get(1).contains("AUTOMATED QUALITY REPORT"));
        assertEquals(workspace.recipePath("arcane-crystal-blade"), result.recipeFile());
        assertTrue(Files.isRegularFile(result.recipeFile()));
        assertFalse(Files.exists(workspace.recipePath(ModelWorkspace.suggestSlugFromPrompt("build a detailed arcane crystal blade with glowing runes"))),
                "temporary prompt-derived file should be cleaned up after rename");
        assertTrue(result.finalQuality().score() > result.draftQuality().score());
        assertTrue(result.finalQuality().aaaReady());
        ModelRecipe saved = workspace.loadRecipe("arcane-crystal-blade");
        assertEquals(refined.parts().size(), saved.parts().size());
    }

    @Test
    void autoNamesAvoidOverwritingExistingModelsWhileNameHintOverwrites() throws Exception {
        ModelRecipe recipe = StarterRecipes.starter("Golden Golem");
        ModelWorkspace workspace = new ModelWorkspace(tempDir);
        ModelGenerationService service = new ModelGenerationService(workspace,
                new ScriptedClient(List.of(recipeReply(recipe), recipeReply(recipe), recipeReply(recipe))), false);
        ModelGenerationResult first = service.generate("a golden golem guardian", null, false);
        assertTrue(first.success(), first.error());
        assertEquals(workspace.recipePath("golden-golem"), first.recipeFile());
        assertTrue(Files.size(first.recipeFile()) > 0);

        ModelGenerationResult second = service.generate("another golden golem guardian", null, false);
        assertTrue(second.success(), second.error());
        assertEquals(workspace.recipePath("golden-golem-2"), second.recipeFile());
        assertTrue(Files.isRegularFile(workspace.recipePath("golden-golem")));
        assertTrue(Files.isRegularFile(workspace.recipePath("golden-golem-2")));

        ModelRecipe hinted = StarterRecipes.starter("Renamed Internally");
        ModelGenerationService hintedService = new ModelGenerationService(workspace, new ScriptedClient(List.of(recipeReply(hinted))), false);
        ModelGenerationResult hintedResult = hintedService.generate("a custom hero prop", "Hero Prop", false);
        assertTrue(hintedResult.success(), hintedResult.error());
        assertEquals(workspace.recipePath("hero-prop"), hintedResult.recipeFile());
        assertEquals("Renamed Internally", workspace.loadRecipe("hero-prop").name());
    }

    @Test
    void failuresLeaveExistingModelsIntact() throws Exception {
        ModelWorkspace workspace = new ModelWorkspace(tempDir);
        ModelRecipe existing = StarterRecipes.starter("Existing Model");
        Path file = workspace.saveRecipe("existing-model", existing);
        String before = Files.readString(file);
        ScriptedClient failing = new ScriptedClient(List.of(new OpenCodeResult(false, "", "", null, "not logged in", 5, 0, 1)));
        ModelGenerationResult result = new ModelGenerationService(workspace, failing, true).generate("change it", "Existing Model");
        assertFalse(result.success());
        assertEquals("not logged in", result.error());
        assertEquals(before, Files.readString(file));
    }

    private static ModelRecipe simple(String name, String description) {
        return new ModelRecipe(name, description, Map.of(), List.of(
                Part.of("block", new Shape.Box(1f, 1f, 1f), "gold").at(0f, 0.5f, 0f)));
    }

    private static OpenCodeResult recipeReply(ModelRecipe recipe) {
        return new OpenCodeResult(true, "Done:\n```json\n" + ModelRecipeJson.writePretty(recipe) + "\n```", "", "ses_stub", null, 10, 0.0, 0);
    }

    private static final class ScriptedClient implements OpenCodeClient {
        private final List<OpenCodeResult> replies;
        final List<String> prompts = new ArrayList<>();
        private int index;

        ScriptedClient(List<OpenCodeResult> replies) {
            this.replies = replies;
        }

        @Override
        public boolean isAvailable() {
            return true;
        }

        @Override
        public OpenCodeResult ask(String prompt) {
            prompts.add(prompt);
            OpenCodeResult reply = replies.get(Math.min(index, replies.size() - 1));
            index++;
            return reply;
        }

        @Override
        public void resetSession() {
        }

        @Override
        public String sessionId() {
            return index > 0 ? "ses_stub" : null;
        }
    }
}
