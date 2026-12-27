package com.javablocks.tools;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

import com.javablocks.core.node.Node;
import com.javablocks.core.scene.NodeRegistry;
import com.javablocks.core.scene.SceneSerializer;
import com.javablocks.opencode.OpenCodeClient;
import com.javablocks.opencode.OpenCodeCliClient;
import com.javablocks.opencode.OpenCodeOptions;
import com.javablocks.opencode.OpenCodeResult;
import com.javablocks.opencode.OpenCodeWorkspace;
import com.javablocks.plugins.Plugin;
import com.javablocks.plugins.PluginServiceLoader;

/** Testable command-line front end for the {@code jb} tool: new, validate, ai, export, plugins, serve. */
public final class CliProcessor {
    private final PrintStream out;
    private final PrintStream err;
    private final Function<OpenCodeOptions, OpenCodeClient> aiClients;

    public CliProcessor(PrintStream out, PrintStream err, Function<OpenCodeOptions, OpenCodeClient> aiClients) {
        this.out = out;
        this.err = err;
        this.aiClients = aiClients;
    }

    public static CliProcessor defaultProcessor() {
        return new CliProcessor(System.out, System.err, OpenCodeCliClient::new);
    }

    public int run(String[] args) {
        if (args == null || args.length == 0) {
            printUsage(err);
            return 2;
        }
        String command = args[0].toLowerCase(Locale.ROOT);
        try {
            return switch (command) {
                case "help", "--help", "-h" -> {
                    printUsage(out);
                    yield 0;
                }
                case "version", "--version" -> {
                    out.println("JavaBlocks CLI 0.1.0");
                    yield 0;
                }
                case "new" -> cmdNew(args);
                case "validate" -> cmdValidate(args);
                case "ai" -> cmdAi(args);
                case "export" -> cmdExport(args);
                case "model" -> cmdModel(args);
                case "plugins" -> cmdPlugins();
                default -> {
                    err.println("Unknown command: " + args[0]);
                    printUsage(err);
                    yield 2;
                }
            };
        } catch (IllegalArgumentException e) {
            err.println("Error: " + e.getMessage());
            return 2;
        } catch (Exception e) {
            err.println("Error: " + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()));
            return 1;
        }
    }

    private int cmdNew(String[] args) {
        if (args.length < 2 || args[1].startsWith("--")) {
            err.println("Usage: jb new <directory> [--name <project name>] [--force]");
            return 2;
        }
        Path directory = Path.of(args[1]);
        String name = null;
        boolean force = false;
        for (int i = 2; i < args.length; i++) {
            switch (args[i]) {
                case "--force" -> force = true;
                case "--name" -> {
                    if (i + 1 >= args.length) {
                        err.println("--name requires a value");
                        return 2;
                    }
                    name = args[++i];
                }
                default -> {
                    err.println("Unknown option: " + args[i]);
                    return 2;
                }
            }
        }
        try {
            ProjectScaffolder.ScaffoldResult result = ProjectScaffolder.create(directory, name, force);
            out.println("Created JavaBlocks project '" + result.name() + "' at " + result.root());
            out.println("Scene: " + result.sceneFile());
            out.println("OpenCode AI setup: opencode.json, AGENTS.md, .opencode/skills/javablocks/SKILL.md");
            out.println("Next: jb ai " + result.root() + " \"Add a spinning row of coins and a jump script\"");
            return 0;
        } catch (IOException | IllegalArgumentException e) {
            err.println("Error: " + e.getMessage());
            return 1;
        }
    }

    private int cmdValidate(String[] args) {
        if (args.length != 2) {
            err.println("Usage: jb validate <scene.jbs>");
            return 2;
        }
        Path scene = Path.of(args[1]);
        if (!Files.isRegularFile(scene)) {
            err.println("Error: scene file not found: " + scene);
            return 1;
        }
        try {
            Node root = SceneSerializer.load(scene, NodeRegistry.defaultRegistry());
            int[] counts = new int[2];
            count(root, counts);
            out.println("Valid scene: " + scene + " (" + counts[0] + " nodes, " + counts[1] + " mesh nodes)");
            return 0;
        } catch (Exception e) {
            err.println("Invalid scene " + scene + ": " + e.getMessage());
            return 1;
        }
    }

    private static void count(Node node, int[] counts) {
        counts[0]++;
        if (node.getProperty("mesh", null) instanceof String s && !s.isBlank()) counts[1]++;
        for (int i = 0; i < node.getChildCount(); i++) count(node.getChild(i), counts);
    }

    private int cmdAi(String[] args) throws Exception {
        Path directory = null;
        String model = null;
        String agent = null;
        boolean auto = true;
        int timeout = 180;
        List<String> promptParts = new ArrayList<>();
        for (int i = 1; i < args.length; i++) {
            switch (args[i]) {
                case "--no-auto" -> auto = false;
                case "--auto" -> auto = true;
                case "--model" -> {
                    if (++i >= args.length) {
                        err.println("--model requires a value");
                        return 2;
                    }
                    model = args[i];
                }
                case "--agent" -> {
                    if (++i >= args.length) {
                        err.println("--agent requires a value");
                        return 2;
                    }
                    agent = args[i];
                }
                case "--timeout" -> {
                    if (++i >= args.length) {
                        err.println("--timeout requires seconds");
                        return 2;
                    }
                    timeout = Integer.parseInt(args[i]);
                }
                default -> {
                    if (args[i].startsWith("--")) {
                        err.println("Unknown option: " + args[i]);
                        return 2;
                    }
                    if (directory == null) directory = Path.of(args[i]);
                    else promptParts.add(args[i]);
                }
            }
        }
        if (directory == null || promptParts.isEmpty()) {
            err.println("Usage: jb ai <projectDir> <prompt...> [--no-auto] [--model provider/model] [--agent name] [--timeout seconds]");
            return 2;
        }
        Path projectDir = directory.toAbsolutePath().normalize();
        if (!Files.isDirectory(projectDir)) {
            err.println("Error: project directory not found: " + projectDir);
            return 1;
        }
        OpenCodeOptions options = OpenCodeOptions.defaults(projectDir).autoApprove(auto).timeoutSeconds(timeout).model(model).agent(agent);
        String envExecutable = System.getenv("JAVABLOCKS_OPENCODE_BIN");
        if (envExecutable != null && !envExecutable.isBlank()) options.executable(envExecutable);
        OpenCodeClient client = aiClients.apply(options);
        if (client == null || !client.isAvailable()) {
            err.println("OpenCode CLI not found. Install OpenCode and sign in to your OpenCode Go subscription, then retry.");
            return 1;
        }
        String prompt = String.join(" ", promptParts).trim();
        // Give the AI project metadata and scene context when this is a JavaBlocks project.
        Path scene = projectDir.resolve("scenes/main.jbs");
        if (Files.isRegularFile(scene)) prompt = com.javablocks.opencode.OpenCodePromptBuilder.gameBuildPrompt(projectDir.getFileName().toString(),
                Files.readString(scene), prompt);
        OpenCodeResult result = client.ask(prompt);
        if (result.success()) {
            if (!result.text().isBlank()) out.println(result.text());
            if (result.sessionId() != null) out.println("[OpenCode session " + result.sessionId() + "]");
            return 0;
        }
        err.println("OpenCode request failed: " + result.error());
        return 1;
    }

    private int cmdExport(String[] args) throws IOException {
        if (args.length < 3) {
            err.println("Usage: jb export <desktop|android|ios|html> <projectDir> [--out <directory>]");
            return 2;
        }
        String platform = args[1];
        Path projectDir = Path.of(args[2]);
        Path outDir = null;
        for (int i = 3; i < args.length; i++) {
            if (args[i].equals("--out")) {
                if (++i >= args.length) {
                    err.println("--out requires a directory");
                    return 2;
                }
                outDir = Path.of(args[i]);
            } else {
                err.println("Unknown option: " + args[i]);
                return 2;
            }
        }
        try {
            Path target = ExportService.export(projectDir, platform, outDir);
            out.println("Staged " + platform + " export at " + target);
            out.println("Manifest: " + target.resolve("export-manifest.json"));
            Object toolchain = ExportService.profile(platform).get("toolchain");
            Object available = ExportService.profile(platform).get("availableInThisEnvironment");
            out.println("Toolchain: " + toolchain + (Boolean.TRUE.equals(available) ? "" : " (not bundled; external SDK required for final binary)"));
            return 0;
        } catch (IllegalArgumentException e) {
            err.println("Error: " + e.getMessage());
            return 2;
        } catch (IOException e) {
            err.println("Export failed: " + e.getMessage());
            return 1;
        }
    }

    private int cmdPlugins() {
        List<Plugin> plugins = PluginServiceLoader.discover();
        out.println("Discovered " + plugins.size() + " JavaBlocks plugin(s):");
        for (Plugin plugin : plugins) {
            out.println("  " + plugin.id() + " - " + plugin.name() + " v" + plugin.version());
        }
        return 0;
    }

    /**
     * AI 3D Model Creator commands ({@code jb model ...}) delegated to the shared modelcreator CLI:
     * {@code ai|generate}, {@code list}, {@code build}, {@code export}, {@code schema}, {@code doctor},
     * {@code new}, {@code mcp}. Run {@code jb model help} for all options.
     */
    private int cmdModel(String[] args) {
        String[] sub = java.util.Arrays.copyOfRange(args, 1, args.length);
        return new com.javablocks.modelcreator.cli.CliProcessor(out, err).run(sub);
    }

    private static void printUsage(PrintStream stream) {
        stream.println("""
                JavaBlocks CLI 0.1.0 - create, validate, export and AI-build games and 3D models
                Usage:
                  jb new <directory> [--name <name>] [--force]
                  jb validate <scene.jbs>
                  jb ai <projectDir> <prompt...> [--no-auto] [--model provider/model] [--agent name] [--timeout seconds]
                  jb model ai|generate "<prompt>" [--workspace <dir>] [--name <name>] [--model provider/model]
                           [--single-pass] [--export] [--json] [--bin <opencode>] [--timeout seconds]
                  jb model list|build|export|schema|doctor|new|mcp [options]   (see: jb model help)
                  jb export <desktop|android|ios|html> <projectDir> [--out <dir>]
                  jb plugins
                  jb version
                AI inference uses your locally authenticated OpenCode CLI (OpenCode Go subscription); no API keys are stored.
                Model generation streams live AI text, tool calls and step token/cost progress while it runs.
                """);
    }
}
