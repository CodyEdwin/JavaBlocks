package com.javablocks.modelcreator.mcp;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.JsonWriter;
import com.javablocks.modelcreator.format.ModelRecipe;
import com.javablocks.modelcreator.format.ModelRecipeJson;
import com.javablocks.modelcreator.format.RecipeException;
import com.javablocks.modelcreator.format.RecipeSchema;
import com.javablocks.modelcreator.javablocks.ExportResult;
import com.javablocks.modelcreator.mesh.QualityReport;
import com.javablocks.modelcreator.workspace.ModelBuild;
import com.javablocks.modelcreator.workspace.ModelEntry;
import com.javablocks.modelcreator.workspace.ModelWorkspace;

/** Tool implementations exposed by the pure-Java ModelCreator MCP stdio server. */
public final class McpTools {
    public static final List<String> TOOL_NAMES = List.of("recipe_schema", "list_models", "get_model", "create_model", "export_model");
    private final ModelWorkspace workspace;

    public McpTools(ModelWorkspace workspace) {
        if (workspace == null) throw new IllegalArgumentException("workspace required");
        this.workspace = workspace;
    }

    public ModelWorkspace workspace() {
        return workspace;
    }

    public JsonValue toolsArray() {
        JsonValue tools = new JsonValue(JsonValue.ValueType.array);
        tools.addChild(tool("recipe_schema",
                "Return the complete ModelCreator recipe DSL reference, AAA quality rules, JSON schema and example. Call this first before authoring a recipe.",
                "{\"type\":\"object\",\"properties\":{},\"additionalProperties\":false}"));
        tools.addChild(tool("list_models",
                "List model recipes in the workspace models/ directory with validity and part counts.",
                "{\"type\":\"object\",\"properties\":{},\"additionalProperties\":false}"));
        tools.addChild(tool("get_model",
                "Read a saved model recipe and its current geometry/quality report. `name` may be a slug or recipe name.",
                "{\"type\":\"object\",\"properties\":{\"name\":{\"type\":\"string\",\"description\":\"Model slug or recipe name.\"}},\"required\":[\"name\"],\"additionalProperties\":false}"));
        tools.addChild(tool("create_model",
                "Validate, save (models/<slug>.model.json), compile and AAA-quality-score a complete recipe, and by default export the JavaBlocks bundle (OBJ/MTL, .jbmodel.json, .jbs) to exports/<slug>/. `recipe` is the full ModelRecipe JSON object (or a JSON string). Returns quality score, grade, aaaReady and actionable warnings; iterate on the recipe until warnings are resolved and quality is high.",
                "{\"type\":\"object\",\"properties\":{\"recipe\":{\"type\":[\"object\",\"string\"],\"description\":\"Complete ModelRecipe JSON object matching recipe_schema.\"},\"name\":{\"type\":\"string\",\"description\":\"Optional filename slug/name override; defaults to recipe.name.\"},\"export\":{\"type\":\"boolean\",\"description\":\"Export JavaBlocks bundle to exports/<slug>/ (default true).\"}},\"required\":[\"recipe\"],\"additionalProperties\":false}"));
        tools.addChild(tool("export_model",
                "Build and export an existing model recipe as a JavaBlocks bundle in exports/<slug>/ (OBJ, MTL, .jbmodel.json, .jbs).",
                "{\"type\":\"object\",\"properties\":{\"name\":{\"type\":\"string\",\"description\":\"Model slug or recipe name.\"}},\"required\":[\"name\"],\"additionalProperties\":false}"));
        return tools;
    }

    private static JsonValue tool(String name, String description, String schemaJson) {
        JsonValue tool = new JsonValue(JsonValue.ValueType.object);
        tool.addChild("name", new JsonValue(name));
        tool.addChild("description", new JsonValue(description));
        tool.addChild("inputSchema", new JsonReader().parse(schemaJson));
        return tool;
    }

    public McpToolResult call(String name, JsonValue arguments) {
        JsonValue args = arguments != null && arguments.isObject() ? arguments : new JsonValue(JsonValue.ValueType.object);
        try {
            return switch (name == null ? "" : name) {
                case "recipe_schema" -> McpToolResult.ok(RecipeSchema.documentation()
                        + "\n\n--- JSON SCHEMA (draft 2020-12) ---\n" + RecipeSchema.jsonSchema());
                case "list_models" -> listModels();
                case "get_model" -> getModel(args);
                case "create_model" -> createModel(args);
                case "export_model" -> exportModel(args);
                default -> McpToolResult.error("Unknown tool: " + name);
            };
        } catch (RecipeException e) {
            return McpToolResult.error(e.getMessage());
        } catch (IllegalArgumentException e) {
            return McpToolResult.error(e.getMessage());
        } catch (IOException e) {
            return McpToolResult.error("Workspace I/O error: " + e.getMessage());
        }
    }

    private McpToolResult listModels() throws IOException {
        JsonValue result = new JsonValue(JsonValue.ValueType.object);
        result.addChild("workspace", new JsonValue(workspace.root().toString()));
        JsonValue models = new JsonValue(JsonValue.ValueType.array);
        for (ModelEntry entry : workspace.listModels()) {
            JsonValue item = new JsonValue(JsonValue.ValueType.object);
            item.addChild("slug", new JsonValue(entry.slug()));
            item.addChild("name", new JsonValue(entry.name()));
            item.addChild("description", new JsonValue(entry.description()));
            item.addChild("parts", new JsonValue(entry.partCount()));
            item.addChild("valid", new JsonValue(entry.valid()));
            item.addChild("file", new JsonValue("models/" + entry.slug() + ModelWorkspace.RECIPE_SUFFIX));
            if (entry.error() != null) item.addChild("error", new JsonValue(entry.error()));
            models.addChild(item);
        }
        result.addChild("models", models);
        return McpToolResult.ok(result.prettyPrint(JsonWriter.OutputType.json, 100));
    }

    private McpToolResult getModel(JsonValue args) throws IOException {
        String requested = requireString(args, "name");
        String slug = resolveSlug(requested);
        ModelBuild build = workspace.build(slug);
        JsonValue result = new JsonValue(JsonValue.ValueType.object);
        result.addChild("slug", new JsonValue(slug));
        result.addChild("recipePath", new JsonValue("models/" + slug + ModelWorkspace.RECIPE_SUFFIX));
        result.addChild("recipe", ModelRecipeJson.toJsonValue(build.recipe()));
        result.addChild("quality", qualityJson(build.quality()));
        return McpToolResult.ok(result.prettyPrint(JsonWriter.OutputType.json, 100));
    }

    private McpToolResult createModel(JsonValue args) throws IOException {
        JsonValue recipeValue = args.get("recipe");
        if (recipeValue == null) throw new IllegalArgumentException("create_model requires 'recipe' (ModelRecipe JSON object or string)");
        ModelRecipe recipe;
        if (recipeValue.isString()) {
            recipe = ModelRecipeJson.parse(recipeValue.asString());
        } else if (recipeValue.isObject()) {
            recipe = ModelRecipeJson.fromJsonValue(recipeValue);
        } else {
            throw new IllegalArgumentException("'recipe' must be a JSON object or a JSON string");
        }
        String explicitName = optString(args, "name");
        String slug = explicitName == null || explicitName.isBlank() ? ModelWorkspace.slugify(recipe.name()) : ModelWorkspace.slugify(explicitName);
        if (args.has("export") && !args.get("export").isBoolean()) {
            throw new IllegalArgumentException("'export' must be a boolean");
        }
        boolean shouldExport = !args.has("export") || args.get("export").asBoolean();
        Path saved = workspace.saveRecipe(slug, recipe);
        ModelBuild build = workspace.build(slug);
        ExportResult export = shouldExport ? workspace.exportBuild(build) : null;

        JsonValue result = new JsonValue(JsonValue.ValueType.object);
        result.addChild("ok", new JsonValue(true));
        result.addChild("slug", new JsonValue(slug));
        result.addChild("recipePath", new JsonValue("models/" + slug + ModelWorkspace.RECIPE_SUFFIX));
        result.addChild("stats", statsJson(build));
        result.addChild("quality", qualityJson(build.quality()));
        result.addChild("exported", new JsonValue(shouldExport));
        if (export != null) result.addChild("export", exportJson(export));
        if (!build.quality().aaaReady()) {
            result.addChild("nextStep", new JsonValue("Not yet AAA-ready. Address every warning and call create_model again with the improved full recipe."));
        }
        return McpToolResult.ok(result.prettyPrint(JsonWriter.OutputType.json, 100));
    }

    private McpToolResult exportModel(JsonValue args) throws IOException {
        String requested = requireString(args, "name");
        String slug = resolveSlug(requested);
        ModelBuild build = workspace.build(slug);
        ExportResult export = workspace.exportBuild(build);
        JsonValue result = new JsonValue(JsonValue.ValueType.object);
        result.addChild("ok", new JsonValue(true));
        result.addChild("slug", new JsonValue(slug));
        result.addChild("stats", statsJson(build));
        result.addChild("quality", qualityJson(build.quality()));
        result.addChild("export", exportJson(export));
        return McpToolResult.ok(result.prettyPrint(JsonWriter.OutputType.json, 100));
    }

    private String resolveSlug(String requested) throws IOException {
        String trimmed = requested.trim();
        if (trimmed.endsWith(ModelWorkspace.RECIPE_SUFFIX)) trimmed = trimmed.substring(0, trimmed.length() - ModelWorkspace.RECIPE_SUFFIX.length());
        List<String> tried = new ArrayList<>();
        List<String> candidates = new ArrayList<>();
        String slug = ModelWorkspace.slugify(trimmed);
        candidates.add(slug);
        if (!candidates.contains(trimmed) && trimmed.matches("[a-z0-9][a-z0-9_-]{0,63}")) candidates.add(0, trimmed);
        for (String candidate : candidates) {
            tried.add(candidate);
            if (java.nio.file.Files.isRegularFile(workspace.recipePath(candidate))) return candidate;
        }
        for (ModelEntry entry : workspace.listModels()) {
            if (entry.name().equalsIgnoreCase(trimmed) || entry.slug().equalsIgnoreCase(slug)) return entry.slug();
        }
        throw new IllegalArgumentException("Model not found: '" + requested + "' in " + workspace.modelsDir() + " (tried slugs: " + tried + ")");
    }

    private static JsonValue statsJson(ModelBuild build) {
        JsonValue stats = new JsonValue(JsonValue.ValueType.object);
        stats.addChild("parts", new JsonValue(build.recipe().parts().size()));
        stats.addChild("materials", new JsonValue(build.mesh().materialCount()));
        stats.addChild("vertices", new JsonValue(build.mesh().vertexCount()));
        stats.addChild("triangles", new JsonValue(build.mesh().triangleCount()));
        return stats;
    }

    private static JsonValue qualityJson(QualityReport quality) {
        JsonValue q = new JsonValue(JsonValue.ValueType.object);
        q.addChild("score", new JsonValue(quality.score()));
        q.addChild("grade", new JsonValue(quality.grade()));
        q.addChild("aaaReady", new JsonValue(quality.aaaReady()));
        q.addChild("summary", new JsonValue(quality.summary()));
        q.addChild("parts", new JsonValue(quality.parts()));
        q.addChild("materials", new JsonValue(quality.materials()));
        q.addChild("triangles", new JsonValue(quality.triangles()));
        q.addChild("distinctShapes", new JsonValue(quality.distinctShapes()));
        JsonValue strengths = new JsonValue(JsonValue.ValueType.array);
        for (String s : quality.strengths()) strengths.addChild(new JsonValue(s));
        q.addChild("strengths", strengths);
        JsonValue warnings = new JsonValue(JsonValue.ValueType.array);
        for (String w : quality.warnings()) warnings.addChild(new JsonValue(w));
        q.addChild("warnings", warnings);
        return q;
    }

    private static JsonValue exportJson(ExportResult export) {
        JsonValue e = new JsonValue(JsonValue.ValueType.object);
        e.addChild("directory", new JsonValue(export.directory().toString()));
        e.addChild("obj", new JsonValue(export.objFile().toString()));
        e.addChild("mtl", new JsonValue(export.mtlFile().toString()));
        e.addChild("jbmodel", new JsonValue(export.jbmodelFile().toString()));
        e.addChild("scene", new JsonValue(export.sceneFile().toString()));
        e.addChild("sceneIncludedParts", new JsonValue(export.sceneIncludedParts()));
        e.addChild("sceneSkippedParts", new JsonValue(export.sceneSkippedParts()));
        return e;
    }

    private static String requireString(JsonValue args, String key) {
        JsonValue value = args.get(key);
        if (value == null || !value.isString() || value.asString().isBlank()) {
            throw new IllegalArgumentException("Missing required string argument '" + key + "'");
        }
        return value.asString();
    }

    private static String optString(JsonValue args, String key) {
        JsonValue value = args.get(key);
        if (value == null || value.isNull()) return null;
        if (!value.isString()) throw new IllegalArgumentException("'" + key + "' must be a string");
        return value.asString();
    }
}
