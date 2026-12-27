package com.javablocks.modelcreator.cli;

import java.io.IOException;
import java.io.PrintStream;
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
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.JsonWriter;
import com.javablocks.modelcreator.format.ModelRecipe;
import com.javablocks.modelcreator.format.ModelRecipeJson;
import com.javablocks.modelcreator.format.RecipeSchema;
import com.javablocks.modelcreator.format.RecipeValidator;
import com.javablocks.modelcreator.javablocks.ExportResult;
import com.javablocks.modelcreator.javablocks.JavaBlocksExporter;
import com.javablocks.modelcreator.mcp.McpServer;
import com.javablocks.modelcreator.mesh.MeshBuilder;
import com.javablocks.modelcreator.mesh.ModelMesh;
import com.javablocks.modelcreator.mesh.ModelQualityAnalyzer;
import com.javablocks.modelcreator.mesh.QualityReport;
import com.javablocks.modelcreator.opencode.AiStreamEvent;
import com.javablocks.modelcreator.opencode.ModelGenerationListener;
import com.javablocks.modelcreator.opencode.ModelGenerationResult;
import com.javablocks.modelcreator.opencode.OpenCodeCliClient;
import com.javablocks.modelcreator.opencode.OpenCodeClient;
import com.javablocks.modelcreator.opencode.OpenCodeOptions;
import com.javablocks.modelcreator.workspace.ModelBuild;
import com.javablocks.modelcreator.workspace.ModelEntry;
import com.javablocks.modelcreator.workspace.ModelGenerationService;
import com.javablocks.modelcreator.workspace.ModelWorkspace;
import com.javablocks.modelcreator.workspace.ModelWorkspaceScaffolder;
import com.javablocks.modelcreator.workspace.ScaffoldResult;
import com.javablocks.modelcreator.workspace.WorkspaceDocuments;

/** Command line implementation: new, ai, build, export, list, schema, doctor, mcp. */
public final class CliProcessor {
    public static final String VERSION = "0.1.0";

    @FunctionalInterface
    public interface ClientFactory {
        OpenCodeClient create(OpenCodeOptions options);
    }

    private final PrintStream out;
    private final PrintStream err;
    private final ClientFactory clientFactory;

    public CliProcessor(PrintStream out, PrintStream err) {
        this(out, err, OpenCodeCliClient::new);
    }

    public CliProcessor(PrintStream out, PrintStream err, ClientFactory clientFactory) {
        this.out = out;
        this.err = err;
        this.clientFactory = clientFactory;
    }

    public int run(String[] args) {
        if (args == null || args.length == 0) {
            printUsage(err);
            return 1;
        }
        String command = args[0].toLowerCase(Locale.ROOT);
        try {
            return switch (command) {
                case "help", "--help", "-h" -> { printUsage(out); yield 0; }
                case "version", "--version" -> { out.println("modelcreator " + VERSION); yield 0; }
                case "schema" -> schema(args);
                case "doctor" -> doctor(args);
                case "new" -> newWorkspace(args);
                case "list" -> list(args);
                case "build" -> build(args);
                case "export" -> export(args);
                case "ai", "create", "generate" -> ai(args);
                case "mcp" -> mcp(args);
                default -> {
                    err.println("Unknown command: " + args[0]);
                    printUsage(err);
                    yield 1;
                }
            };
        } catch (CliException e) {
            err.println("Error: " + e.getMessage());
            return e.exitCode;
        } catch (Exception e) {
            String message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            err.println("Error: " + message);
            return 1;
        }
    }

    private void printUsage(PrintStream stream) {
        stream.println("""
                ModelCreator %s - AI-powered LibGDX 3D model creator for JavaBlocks

                USAGE
                  modelcreator <command> [options]

                COMMANDS
                  new <dir> [--name <name>] [--mcp-command "<cmd>"] [--overwrite]
                      Scaffold a workspace: opencode.json (MCP server), AGENTS.md, skill, starter model, folders.
                  ai "<prompt>" [--workspace <dir>] [--name <name|slug>] [--model <provider/model>]
                      [--agent <name>] [--bin <opencode>] [--timeout <seconds>] [--no-auto]
                      [--single-pass] [--export] [--json]
                      Use the local OpenCode CLI / OpenCode Go subscription to generate a model recipe, build
                      it, run an AAA critique/refine pass (unless --single-pass) and optionally export it.
                      Progress, streamed AI text, tool calls and step tokens/cost are logged live while it runs.
                      `create` and `generate` are aliases for `ai`.
                  build <recipe> [--workspace <dir>] [--name <slug>] [--save] [--export]
                      Validate + compile a recipe, print stats and AAA quality report.
                  export <recipe> [--workspace <dir>] [--name <slug>] [--save]
                      Build and write the JavaBlocks bundle (OBJ, MTL, .jbmodel.json, .jbs) to exports/<slug>/.
                  list [--workspace <dir>] [--json]
                      List model recipes in the workspace.
                  schema [--json]
                      Print the recipe DSL documentation and (with --json) the JSON schema.
                  doctor [--workspace <dir>] [--bin <opencode>]
                      Check Java, workspace and OpenCode CLI availability. No credentials are read or stored.
                  mcp [--workspace <dir>]
                      Run the ModelCreator MCP stdio server (JSON-RPC 2.0) for OpenCode.
                  version | help

                EXAMPLES
                  modelcreator new ~/Models --name "My Models"
                  modelcreator ai "a detailed arcane crystal sword with gold filigree and glowing runes" --workspace ~/Models --export
                  modelcreator build models/starter.model.json --workspace ~/Models
                  modelcreator export models/starter.model.json --workspace ~/Models
                """.formatted(VERSION));
    }

    // ---- schema / doctor -----------------------------------------------------------------------

    private int schema(String[] args) {
        Parsed parsed = parseOptions(args, 1, Set.of(), Set.of("--json"));
        if (parsed.flag("--json")) {
            out.println(RecipeSchema.jsonSchema());
        } else {
            out.println(RecipeSchema.documentation());
        }
        return 0;
    }

    private int doctor(String[] args) {
        Parsed parsed = parseOptions(args, 1, Set.of("--workspace", "--bin"), Set.of());
        Path workspaceRoot = workspacePath(parsed.value("--workspace"));
        ModelWorkspace workspace = new ModelWorkspace(workspaceRoot);
        out.println("ModelCreator " + VERSION);
        out.println("Java: " + System.getProperty("java.version") + " (" + System.getProperty("java.vendor") + ")");
        out.println("OS: " + System.getProperty("os.name") + " " + System.getProperty("os.arch"));
        out.println("Workspace: " + workspace.root());
        try {
            int models = workspace.listModels().size();
            out.println("Models: " + models + " (" + workspace.modelsDir() + ")");
        } catch (IOException e) {
            out.println("Models: unreadable (" + e.getMessage() + ")");
        }
        OpenCodeOptions options = OpenCodeOptions.defaults(workspace.root());
        if (parsed.value("--bin") != null) options.executable(parsed.value("--bin"));
        Path resolved = OpenCodeCliClient.resolveExecutable(options.executable());
        if (resolved == null) {
            out.println("OpenCode CLI: NOT FOUND ('" + options.executable() + "'). Install OpenCode and sign in to your OpenCode Go subscription; set MODELCREATOR_OPENCODE_BIN if it is not on PATH.");
        } else {
            out.println("OpenCode CLI: " + resolved);
            String version = probeVersion(resolved);
            if (version != null && !version.isBlank()) out.println("OpenCode version: " + version.trim());
        }
        out.println("API keys: none stored (inference uses your local OpenCode login/subscription).");
        return 0;
    }

    private static String probeVersion(Path executable) {
        try {
            Process process = new ProcessBuilder(executable.toString(), "--version").redirectErrorStream(true).start();
            boolean done = process.waitFor(8, TimeUnit.SECONDS);
            if (!done) {
                process.destroyForcibly();
                return null;
            }
            return new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
        } catch (IOException | InterruptedException e) {
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            return null;
        }
    }

    // ---- new / list ----------------------------------------------------------------------------

    private int newWorkspace(String[] args) throws IOException {
        Parsed parsed = parseOptions(args, 1, Set.of("--name", "--mcp-command"), Set.of("--overwrite"));
        if (parsed.positionals.isEmpty()) throw new CliException("new requires a target directory: modelcreator new <dir>");
        if (parsed.positionals.size() > 1) throw new CliException("new accepts one directory");
        Path dir = Path.of(parsed.positionals.get(0)).toAbsolutePath().normalize();
        String name = parsed.value("--name") != null ? parsed.value("--name") : dir.getFileName().toString();
        List<String> mcpCommand = parsed.value("--mcp-command") != null
                ? splitCommand(parsed.value("--mcp-command"))
                : InstallLocator.resolveMcpCommand();
        ScaffoldResult result = new ModelWorkspaceScaffolder().scaffold(dir, name, mcpCommand, parsed.flag("--overwrite"));
        out.println("ModelCreator workspace: " + result.root());
        for (Path file : result.created()) out.println("  created " + result.root().relativize(file));
        for (Path file : result.skipped()) out.println("  kept    " + result.root().relativize(file) + " (exists; use --overwrite to replace)");
        out.println("Starter model: " + result.starterRecipe());
        out.println("MCP command: " + String.join(" ", mcpCommand));
        out.println("Next: modelcreator ai \"a detailed ...\" --workspace \"" + result.root() + "\" --export");
        return 0;
    }

    private int list(String[] args) throws IOException {
        Parsed parsed = parseOptions(args, 1, Set.of("--workspace"), Set.of("--json"));
        ModelWorkspace workspace = new ModelWorkspace(workspacePath(parsed.value("--workspace")));
        List<ModelEntry> entries = workspace.listModels();
        if (parsed.flag("--json")) {
            JsonValue root = new JsonValue(JsonValue.ValueType.object);
            root.addChild("workspace", new JsonValue(workspace.root().toString()));
            JsonValue models = new JsonValue(JsonValue.ValueType.array);
            for (ModelEntry entry : entries) {
                JsonValue item = new JsonValue(JsonValue.ValueType.object);
                item.addChild("slug", new JsonValue(entry.slug()));
                item.addChild("name", new JsonValue(entry.name()));
                item.addChild("description", new JsonValue(entry.description()));
                item.addChild("parts", new JsonValue(entry.partCount()));
                item.addChild("valid", new JsonValue(entry.valid()));
                if (entry.error() != null) item.addChild("error", new JsonValue(entry.error()));
                models.addChild(item);
            }
            root.addChild("models", models);
            out.println(root.prettyPrint(JsonWriter.OutputType.json, 100));
            return 0;
        }
        if (entries.isEmpty()) {
            out.println("No models in " + workspace.modelsDir() + " (run `modelcreator new <dir>` or `modelcreator ai ...`).");
            return 0;
        }
        out.println("Models in " + workspace.modelsDir() + ":");
        for (ModelEntry entry : entries) {
            if (entry.valid()) {
                out.printf(Locale.ROOT, "  %-28s %4d parts  %s%n", entry.slug(), entry.partCount(), entry.name());
            } else {
                out.printf(Locale.ROOT, "  %-28s INVALID     %s%n", entry.slug(), entry.error());
            }
        }
        return 0;
    }

    // ---- build / export ------------------------------------------------------------------------

    private int build(String[] args) throws IOException {
        Parsed parsed = parseOptions(args, 1, Set.of("--workspace", "--name"), Set.of("--save", "--export"));
        if (parsed.positionals.isEmpty()) throw new CliException("build requires a recipe file or workspace slug");
        if (parsed.positionals.size() > 1) throw new CliException("build accepts one recipe file");
        ModelWorkspace workspace = new ModelWorkspace(workspacePath(parsed.value("--workspace")));
        Path file = resolveRecipeArg(workspace, parsed.positionals.get(0));
        ModelRecipe recipe = ModelRecipeJson.parse(Files.readString(file, StandardCharsets.UTF_8));
        RecipeValidator.requireValid(recipe);
        String slug = parsed.value("--name") != null ? ModelWorkspace.validateSlug(ModelWorkspace.slugify(parsed.value("--name")))
                : ModelWorkspace.slugify(recipe.name());
        ModelMesh mesh = new MeshBuilder().build(recipe);
        QualityReport quality = ModelQualityAnalyzer.analyze(recipe, mesh);
        out.println("Model: " + recipe.name() + " (" + slug + ")");
        out.println("Source: " + file);
        out.println(String.format(Locale.ROOT, "Geometry: %d parts, %d materials, %d vertices, %d triangles",
                recipe.parts().size(), mesh.materialCount(), mesh.vertexCount(), mesh.triangleCount()));
        out.println("Bounds min: " + formatVec(mesh.boundsMin()) + " max: " + formatVec(mesh.boundsMax()));
        out.println(quality.detailedText());
        if (parsed.flag("--save")) {
            Path saved = workspace.saveRecipe(slug, recipe);
            out.println("Saved recipe: " + saved);
        }
        if (parsed.flag("--export")) {
            ModelBuild build = workspace.buildRecipe(slug, recipe);
            ExportResult export = workspace.exportBuild(build);
            printExport(export, out);
        }
        return 0;
    }

    private int export(String[] args) throws IOException {
        Parsed parsed = parseOptions(args, 1, Set.of("--workspace", "--name"), Set.of("--save"));
        if (parsed.positionals.isEmpty()) throw new CliException("export requires a recipe file or workspace slug");
        if (parsed.positionals.size() > 1) throw new CliException("export accepts one recipe file");
        ModelWorkspace workspace = new ModelWorkspace(workspacePath(parsed.value("--workspace")));
        Path file = resolveRecipeArg(workspace, parsed.positionals.get(0));
        ModelRecipe recipe = ModelRecipeJson.parse(Files.readString(file, StandardCharsets.UTF_8));
        RecipeValidator.requireValid(recipe);
        String slug = parsed.value("--name") != null ? ModelWorkspace.validateSlug(ModelWorkspace.slugify(parsed.value("--name")))
                : ModelWorkspace.slugify(recipe.name());
        if (parsed.flag("--save")) {
            Path saved = workspace.saveRecipe(slug, recipe);
            out.println("Saved recipe: " + saved);
        }
        ModelBuild build = workspace.buildRecipe(slug, recipe);
        ExportResult export = workspace.exportBuild(build);
        out.println("Model: " + recipe.name() + " (" + slug + ")");
        out.println(build.quality().summary());
        printExport(export, out);
        return 0;
    }

    private static void printExport(ExportResult export, PrintStream out) {
        out.println("Exported JavaBlocks bundle to " + export.directory());
        out.println("  " + export.objFile().getFileName());
        out.println("  " + export.mtlFile().getFileName());
        out.println("  " + export.jbmodelFile().getFileName());
        out.println("  " + export.sceneFile().getFileName() + " (" + export.sceneIncludedParts()
                + " primitive parts, " + export.sceneSkippedParts() + " non-primitive parts skipped in preview)");
    }

    private static Path resolveRecipeArg(ModelWorkspace workspace, String arg) throws IOException {
        Path direct = Path.of(arg);
        if (Files.isRegularFile(direct)) return direct.toAbsolutePath().normalize();
        // Relative paths like "models/foo.model.json" are also resolved against the workspace root.
        Path workspaceRelative = workspace.root().resolve(arg).normalize();
        if (workspaceRelative.startsWith(workspace.root()) && Files.isRegularFile(workspaceRelative)) return workspaceRelative;
        try {
            Path slugPath = workspace.recipePath(ModelWorkspace.validateSlug(arg));
            if (Files.isRegularFile(slugPath)) return slugPath;
        } catch (IllegalArgumentException ignored) {
        }
        try {
            Path slugPath = workspace.recipePath(ModelWorkspace.slugify(arg));
            if (Files.isRegularFile(slugPath)) return slugPath;
        } catch (IllegalArgumentException ignored) {
        }
        throw new IOException("Recipe not found: " + arg + " (checked file path and " + workspace.modelsDir() + ")");
    }

    // ---- ai ------------------------------------------------------------------------------------

    private int ai(String[] args) throws IOException {
        Parsed parsed = parseOptions(args, 1,
                Set.of("--workspace", "--name", "--model", "--agent", "--bin", "--timeout"), Set.of("--no-auto", "--single-pass", "--export", "--json"));
        if (parsed.positionals.isEmpty()) {
            throw new CliException("ai requires a prompt, e.g. modelcreator ai \"a detailed crystal sword\"");
        }
        String prompt = String.join(" ", parsed.positionals).trim();
        if (prompt.isEmpty()) throw new CliException("ai requires a non-empty prompt");
        boolean json = parsed.flag("--json");
        PrintStream log = json ? err : out;
        ModelWorkspace workspace = new ModelWorkspace(workspacePath(parsed.value("--workspace")));
        OpenCodeOptions options = OpenCodeOptions.defaults(workspace.root());
        if (parsed.value("--bin") != null) options.executable(parsed.value("--bin"));
        if (parsed.value("--model") != null) options.model(parsed.value("--model"));
        if (parsed.value("--agent") != null) options.agent(parsed.value("--agent"));
        if (parsed.value("--timeout") != null) options.timeoutSeconds(parsePositiveInt(parsed.value("--timeout"), "--timeout"));
        if (parsed.flag("--no-auto")) options.autoApprove(false);
        options.title("modelcreator-ai");
        OpenCodeClient client = clientFactory.create(options);
        if (!client.isAvailable()) {
            throw new CliException("OpenCode CLI not found ('" + options.executable() + "'). Install OpenCode and sign in to your OpenCode Go subscription (or set --bin / MODELCREATOR_OPENCODE_BIN).");
        }
        boolean refine = !parsed.flag("--single-pass");
        log.println("Asking OpenCode to build: " + prompt);
        log.println("Workspace: " + workspace.root() + (refine ? " (draft + AAA critique/refine pass)" : " (single pass)"));
        ModelGenerationService service = new ModelGenerationService(workspace, client, refine);
        ModelGenerationResult result = service.generate(prompt, parsed.value("--name"), refine, streamingLogListener(log));
        if (!result.success()) {
            err.println("Model generation failed: " + result.error());
            if (result.draftResult() != null && !result.draftResult().rawOutput().isBlank() && !json) {
                err.println("OpenCode raw output (tail): " + tail(result.draftResult().rawOutput(), 1200));
            }
            return 1;
        }
        String slug = result.recipeFile().getFileName().toString();
        slug = slug.substring(0, slug.length() - ModelWorkspace.RECIPE_SUFFIX.length());
        ExportResult export = null;
        if (parsed.flag("--export")) export = workspace.export(slug);
        if (json) {
            JsonValue root = new JsonValue(JsonValue.ValueType.object);
            root.addChild("success", new JsonValue(true));
            root.addChild("slug", new JsonValue(slug));
            root.addChild("name", new JsonValue(result.recipe().name()));
            root.addChild("recipeFile", new JsonValue(result.recipeFile().toString()));
            root.addChild("refined", new JsonValue(result.refined()));
            if (result.notice() != null) root.addChild("notice", new JsonValue(result.notice()));
            root.addChild("draftQuality", qualityJson(result.draftQuality()));
            root.addChild("finalQuality", qualityJson(result.finalQuality()));
            if (result.draftResult().sessionId() != null) root.addChild("sessionId", new JsonValue(result.draftResult().sessionId()));
            root.addChild("costUsd", new JsonValue(result.draftResult().costUsd()
                    + (result.refineResult() == null ? 0.0 : result.refineResult().costUsd())));
            if (export != null) {
                JsonValue e = new JsonValue(JsonValue.ValueType.object);
                e.addChild("directory", new JsonValue(export.directory().toString()));
                e.addChild("obj", new JsonValue(export.objFile().toString()));
                e.addChild("mtl", new JsonValue(export.mtlFile().toString()));
                e.addChild("jbmodel", new JsonValue(export.jbmodelFile().toString()));
                e.addChild("scene", new JsonValue(export.sceneFile().toString()));
                root.addChild("export", e);
            }
            out.println(root.prettyPrint(JsonWriter.OutputType.json, 100));
            return 0;
        }
        out.println("Created model: " + result.recipe().name() + " (" + slug + ")");
        out.println("Recipe: " + result.recipeFile());
        out.println("Passes: draft" + (result.refined() ? " + AAA critique/refine" : (refine ? " (refine not applied)" : " only")));
        if (result.notice() != null) out.println("Notice: " + result.notice());
        out.println("Draft quality: " + result.draftQuality().summary());
        out.println("Final quality: " + result.finalQuality().summary());
        if (!result.finalQuality().warnings().isEmpty()) {
            out.println("Quality warnings:");
            for (String warning : result.finalQuality().warnings()) out.println("  - " + warning);
        }
        if (result.draftResult().sessionId() != null) out.println("OpenCode session: " + result.draftResult().sessionId());
        if (result.draftResult().durationMillis() > 0) {
            long totalMs = result.draftResult().durationMillis() + (result.refineResult() == null ? 0 : result.refineResult().durationMillis());
            out.println("AI time: " + (totalMs / 1000.0) + "s");
        }
        if (result.refineResult() != null && result.refineResult().success() && result.refineResult().text() != null && !result.refineResult().text().isBlank()) {
            out.println("AI review: " + firstLines(result.refineResult().text(), 1200));
        } else if (result.draftResult().text() != null && !result.draftResult().text().isBlank()) {
            out.println("AI summary: " + firstLines(result.draftResult().text(), 800));
        }
        if (export != null) printExport(export, out);
        else out.println("Export with: modelcreator export " + slug + " --workspace \"" + workspace.root() + "\"");
        return 0;
    }

    /**
     * Prints live generation progress: phases, streamed AI text (appending deltas), tool activity,
     * step token/cost metadata, retries/errors and quality/save milestones.
     */
    private static ModelGenerationListener streamingLogListener(PrintStream log) {
        return new ModelGenerationListener() {
            private final Set<String> startedParts = new LinkedHashSet<>();
            private boolean inTextLine;

            private void newlineIfNeeded() {
                if (inTextLine) {
                    log.println();
                    inTextLine = false;
                }
                log.flush();
            }

            @Override
            public synchronized void onPhase(String phaseId, String label, float progress) {
                newlineIfNeeded();
                if ("drafting".equals(phaseId) || "refining".equals(phaseId)) startedParts.clear();
                log.printf(Locale.ROOT, "[%s %3d%%] %s%n", phaseId, Math.round(progress * 100f), label);
                log.flush();
            }

            @Override
            public synchronized void onInfo(String message) {
                newlineIfNeeded();
                log.println("[model] " + message);
                log.flush();
            }

            @Override
            public synchronized void onWarning(String message) {
                newlineIfNeeded();
                log.println("[model] WARN " + message);
                log.flush();
            }

            @Override
            public synchronized void onQuality(QualityReport report, boolean finalPass) {
                newlineIfNeeded();
                log.println("[model] Quality " + (finalPass ? "final" : "draft") + ": " + report.summary());
                log.flush();
            }

            @Override
            public synchronized void onRecipeSaved(Path recipeFile) {
                newlineIfNeeded();
                log.println("[model] Recipe saved: " + recipeFile);
                log.flush();
            }

            @Override
            public synchronized void onAiEvent(AiStreamEvent event) {
                switch (event.type()) {
                    case STEP_START -> {
                        newlineIfNeeded();
                        log.println("[ai] step started" + (event.sessionId().isBlank() ? "" : " (session " + event.sessionId() + ")"));
                        log.flush();
                    }
                    case TEXT, TEXT_DELTA, REASONING, REASONING_DELTA -> {
                        boolean reasoning = event.type() == AiStreamEvent.Type.REASONING
                                || event.type() == AiStreamEvent.Type.REASONING_DELTA;
                        String key = (reasoning ? "reason|" : "text|") + event.partId();
                        boolean fresh = startedParts.add(key);
                        boolean replacement = (event.type() == AiStreamEvent.Type.TEXT
                                || event.type() == AiStreamEvent.Type.REASONING) && !fresh;
                        if (fresh) {
                            newlineIfNeeded();
                            log.print(reasoning ? "[thinking] " : "[ai] ");
                        } else if (replacement) {
                            newlineIfNeeded();
                            log.print(reasoning ? "[thinking rewrite] " : "[ai rewrite] ");
                        }
                        log.print(fresh || replacement ? event.text() : event.delta());
                        log.flush();
                        inTextLine = true;
                    }
                    case TOOL -> {
                        newlineIfNeeded();
                        log.println("[tool] " + event.toolName()
                                + (event.status().isBlank() ? "" : " [" + event.status() + "]")
                                + (event.detail().isBlank() ? "" : " - " + event.detail()));
                        log.flush();
                    }
                    case STEP_FINISH -> {
                        newlineIfNeeded();
                        log.printf(Locale.ROOT, "[step] finished%s | tokens in=%d out=%d reasoning=%d | cost=$%.4f%n",
                                event.status().isBlank() ? "" : " (" + event.status() + ")",
                                event.inputTokens(), event.outputTokens(), event.reasoningTokens(), event.costUsd());
                        log.flush();
                    }
                    case RETRY -> {
                        newlineIfNeeded();
                        log.println("[retry] " + event.detail());
                        log.flush();
                    }
                    case ERROR -> {
                        newlineIfNeeded();
                        log.println("[error] " + event.detail());
                        log.flush();
                    }
                    case RAW -> {
                        newlineIfNeeded();
                        log.println("[log] " + event.detail());
                        log.flush();
                    }
                    case HEARTBEAT -> {
                        newlineIfNeeded();
                        log.println("[wait] " + event.detail());
                        log.flush();
                    }
                }
            }
        };
    }

    // ---- mcp -----------------------------------------------------------------------------------

    private int mcp(String[] args) throws IOException {
        Parsed parsed = parseOptions(args, 1, Set.of("--workspace"), Set.of());
        ModelWorkspace workspace = new ModelWorkspace(workspacePath(parsed.value("--workspace")));
        new McpServer(workspace).run(System.in, System.out, err);
        return 0;
    }

    // ---- helpers -------------------------------------------------------------------------------

    private static JsonValue qualityJson(QualityReport quality) {
        JsonValue q = new JsonValue(JsonValue.ValueType.object);
        q.addChild("score", new JsonValue(quality.score()));
        q.addChild("grade", new JsonValue(quality.grade()));
        q.addChild("aaaReady", new JsonValue(quality.aaaReady()));
        q.addChild("summary", new JsonValue(quality.summary()));
        JsonValue warnings = new JsonValue(JsonValue.ValueType.array);
        for (String warning : quality.warnings()) warnings.addChild(new JsonValue(warning));
        q.addChild("warnings", warnings);
        return q;
    }

    private static String formatVec(float[] v) {
        return String.format(Locale.ROOT, "[%.3f, %.3f, %.3f]", v[0], v[1], v[2]);
    }

    private static String tail(String text, int max) {
        if (text == null) return "";
        String trimmed = text.trim();
        return trimmed.length() <= max ? trimmed : "..." + trimmed.substring(trimmed.length() - max);
    }

    private static String firstLines(String text, int max) {
        if (text == null) return "";
        String trimmed = text.trim();
        return trimmed.length() <= max ? trimmed : trimmed.substring(0, max) + "...";
    }

    private static int parsePositiveInt(String value, String option) {
        try {
            int parsed = Integer.parseInt(value);
            if (parsed < 1) throw new NumberFormatException();
            return parsed;
        } catch (NumberFormatException e) {
            throw new CliException(option + " must be a positive integer: " + value);
        }
    }

    private static Path workspacePath(String optionValue) {
        return optionValue == null || optionValue.isBlank()
                ? Path.of("").toAbsolutePath().normalize()
                : Path.of(optionValue).toAbsolutePath().normalize();
    }

    static List<String> splitCommand(String command) {
        List<String> parts = new ArrayList<>();
        Matcher matcher = Pattern.compile("\"([^\"]*)\"|'([^']*)'|(\\S+)").matcher(command == null ? "" : command);
        while (matcher.find()) {
            String token = matcher.group(1) != null ? matcher.group(1) : matcher.group(2) != null ? matcher.group(2) : matcher.group(3);
            if (!token.isBlank()) parts.add(token);
        }
        if (parts.isEmpty()) throw new CliException("--mcp-command must not be empty");
        return parts;
    }

    private static final class CliException extends RuntimeException {
        final int exitCode;

        CliException(String message) {
            this(message, 1);
        }

        CliException(String message, int exitCode) {
            super(message);
            this.exitCode = exitCode;
        }
    }

    private record Parsed(List<String> positionals, Map<String, String> values, Set<String> flags) {
        String value(String option) {
            return values.get(option);
        }

        boolean flag(String option) {
            return flags.contains(option);
        }
    }

    private static Parsed parseOptions(String[] args, int start, Set<String> valueOptions, Set<String> flagOptions) {
        List<String> positionals = new ArrayList<>();
        Map<String, String> values = new LinkedHashMap<>();
        Set<String> flags = new LinkedHashSet<>();
        for (int i = start; i < args.length; i++) {
            String token = args[i];
            if (token.equals("--")) {
                for (int j = i + 1; j < args.length; j++) positionals.add(args[j]);
                break;
            }
            if (valueOptions.contains(token)) {
                if (i + 1 >= args.length) throw new CliException("Option " + token + " requires a value");
                String value = args[++i];
                if (valueOptions.contains(value) || flagOptions.contains(value)) throw new CliException("Option " + token + " requires a value");
                values.put(token, value);
            } else if (flagOptions.contains(token)) {
                flags.add(token);
            } else if (token.startsWith("--")) {
                throw new CliException("Unknown option: " + token);
            } else if (token.startsWith("-") && token.length() > 1 && !token.matches("-\\d+")) {
                throw new CliException("Unknown option: " + token);
            } else {
                positionals.add(token);
            }
        }
        return new Parsed(positionals, values, flags);
    }

    /** Resolves how a scaffolded workspace should launch the ModelCreator MCP server. */
    static final class InstallLocator {
        private InstallLocator() {
        }

        static List<String> resolveMcpCommand() {
            String env = System.getenv("MODELCREATOR_MCP_COMMAND");
            if (env != null && !env.isBlank()) return splitCommand(env);
            try {
                Path code = Path.of(CliProcessor.class.getProtectionDomain().getCodeSource().getLocation().toURI()).toAbsolutePath().normalize();
                Path parent = code.getParent();
                if (parent != null && "lib".equals(parent.getFileName() == null ? "" : parent.getFileName().toString())) {
                    Path bin = parent.getParent().resolve("bin").resolve("model-creator");
                    if (Files.isExecutable(bin)) return List.of(bin.toString(), "mcp");
                }
            } catch (Exception ignored) {
            }
            Path script = Path.of("scripts", "modelcreator-mcp").toAbsolutePath().normalize();
            if (Files.isExecutable(script)) return List.of(script.toString());
            return List.of("modelcreator", "mcp");
        }
    }
}
