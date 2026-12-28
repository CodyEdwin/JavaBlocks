# AI Model Creator (ModelCreator in JavaBlocks)

JavaBlocks includes **ModelCreator**, a prompt-to-3D-model pipeline ported from the standalone
ModelCreator project into the `:modelcreator` Gradle module. Describe a prop in plain language and
the local OpenCode CLI writes a declarative model recipe, JavaBlocks compiles real triangle geometry,
scores it against an AAA quality rubric, runs an optional critique/refine pass, exports a complete
JavaBlocks bundle and inserts the generated model into the live Studio scene — while a live activity
log streams **everything the AI says and does** next to a persistent running indicator.

![AI Model Creator window (idle) at 1440×801](images/model-creator.png)

*The AI Model Creator window in Studio (hardware GL, 1440×801 client area on the 1600×900 desktop).
[Running with streamed log](images/model-creator-streaming.png) ·
[Completed with quality report](images/model-creator-done.png) ·
[Model inserted into the live scene](images/model-creator-scene.png).*

---

## 1. Quick start

Requirements: JDK 21, and for AI generation the locally installed, already-authenticated
`opencode` CLI (your OpenCode Go subscription). No API keys are read or stored by JavaBlocks.

```bash
cd JavaBlocks

# Launcher (builds distributions on first use)
./run.sh                              # open JavaBlocks Studio
./run.sh model doctor                 # check Java, workspace and OpenCode CLI availability
./run.sh model ai "A legendary arcane crystal sword: layered runic blade, glowing cyan fuller, ornate gold filigree crossguard, wrapped grip, faceted crystal pommel" \
  --name "Arcane Crystal Blade" --export

# Equivalent Gradle / installed CLI forms
./gradlew :tools:run --args="model doctor"
./gradlew :tools:run --args="model ai \"a bronze steampunk lantern with a glowing blue core\" --name Steampunk Lantern --export"

# MCP stdio server for OpenCode sessions
./run.sh mcp --workspace ~/Models
```

In **Studio**, click the **Model AI** toolbar button (or press `Ctrl+K` and run **Open AI Model
Creator**). Type a prompt, optionally set a name and model, keep **AAA critique + refine pass
(2-pass)** checked, and press **Generate Model with AI**. The window fits the 1440×801 client area
and stays open while the log streams. When generation finishes the model is exported to
`exports/<slug>/` and inserted (undoably) into the current scene as a selected node tree; you can
also re-add any saved model from the library with **Add Selected to Scene**.

**Model:** leave the Model field blank to use whatever default model your local `opencode` CLI is
configured with (the same model your OpenCode sessions use — in this environment
`opencode-go/deepseek-v4.1-flash`). Enter `provider/model` only to override it (optionally with
`#variant`, e.g. `opencode-go/deepseek-v4.1-flash#low` for reduced reasoning effort). JavaBlocks
never forces a different model.

Startup / automation hooks:

| Property / env var | Purpose |
|---|---|
| `-Djavablocks.modelWorkspace=<dir>` | Model workspace root (default: process working directory) |
| `-Djavablocks.opencode.bin=<path>`, `JAVABLOCKS_OPENCODE_BIN`, `MODELCREATOR_OPENCODE_BIN` | OpenCode executable for Studio (CLI: `--bin` or `MODELCREATOR_OPENCODE_BIN`) |
| `-Djavablocks.model.timeoutSeconds=<n>` | Studio generation timeout per OpenCode call (default 1800 seconds = 30 min; long reasoning models can take several minutes) |
| `-Djavablocks.studio.open=model` | Open the AI Model Creator window on startup (also `model-ai`, `modelcreator`) |
| `-Djavablocks.studio.open=palette\|ai\|help` | Existing Studio overlays/dialogs |

---

## 2. How generation works

```
prompt (+ optional name / model / single-pass)
   │
   ▼
OpenCode CLI `opencode run --format json --auto ...` in the workspace
   │  NDJSON events parsed line-by-line (step_start, text/reasoning, tool_use, step_finish, retry, error)
   ▼
draft recipe  ──►  RecipeValidator (format)  ──►  MeshBuilder (mesh)  ──►  ModelQualityAnalyzer (0–100 score, grade, warnings)
   │                                                                                │
   │  AAA critique/refine pass (default; skipped with --single-pass) ◄─────────────┘
   ▼
final recipe validated → compiled → scored → saved to models/<slug>.model.json
   │
   ▼
JavaBlocks bundle exported to exports/<slug>/  (OBJ, MTL, .jbmodel.json, .jbs)
   │
   ▼
Studio: .jbmodel.json loaded → MeshData groups + PBR materials registered → undoable node tree inserted → live viewport renders it
```

- **Recipe DSL (`format`)** — declarative JSON with nine procedural shapes (`box`, `sphere`,
  `cylinder`, `cone`, `torus`, `capsule`, `plane`, `extrude`, `lathe`), transforms, material presets
  or custom PBR materials, validation, JSON Schema and a canonical codec.
- **Mesh compiler (`mesh`)** — deterministic triangulation with interleaved `position/normal/uv`
  vertices, outward winding, material grouping, bounds/stats and `ModelQualityAnalyzer`
  (`QualityReport`: score, grade, AAA-ready flag, actionable warnings).
- **Two-pass AAA flow** — draft recipe, objective draft quality report, art-director
  critique/refine prompt, final recipe and final quality report. If the refine pass fails, the
  validated draft is kept and a notice is reported. `--single-pass` / unchecking the checkbox runs
  the draft only.
- **Auto-naming** — if `--name` is omitted the model is named from the AI draft, saved under its
  final slug, and the temporary prompt-slug recipe is cleaned up.
- **Compact-by-default guidance** — the AAA prompt targets 24-60 well-chosen parts (max 80 unless
  the user asks for extreme complexity) and concise planning, which keeps reasoning time and
  output size bounded: the same local OpenCode default model (`opencode-go/deepseek-v4.1-flash`)
  generated a 60-part, 10,480-triangle, 100/100 model in ~2.6 minutes in real verification.

---

## 3. Module architecture

The standalone ModelCreator project was consolidated into one JavaBlocks Gradle module,
`:modelcreator` (pure Java 21; its only runtime dependency is `gdx-core` for JSON). Packages keep
their `com.javablocks.modelcreator.*` names:

| Package | Responsibility | Key types |
|---|---|---|
| `format` | Recipe records, shapes, materials, presets, validation, schema, starter recipes | `ModelRecipe`, `Part`, `Shape`, `MaterialSpec`, `MaterialPresets`, `RecipeValidator`, `RecipeSchema`, `ModelRecipeJson`, `StarterRecipes` |
| `mesh` | Shape generators, transforms, material grouping, quality analysis | `ShapeGenerators`, `MeshBuilder`, `ModelMesh`, `MeshGroup`, `ModelQualityAnalyzer`, `QualityReport` |
| `javablocks` | Export to OBJ/MTL, `.jbmodel.json`, `.jbs` preview bundle | `JavaBlocksExporter`, `ObjExporter`, `JbModelExporter`, `JbSceneExporter`, `ExportResult` |
| `opencode` | OpenCode CLI client + NDJSON streaming parser, AAA prompts, draft/refine generator | `OpenCodeClient`, `OpenCodeCliClient`, `OpenCodeStreamParser`, `AiStreamEvent`, `ModelGenerationListener`, `ModelAiGenerator`, `RecipePrompts`, `RecipeExtractor`, `OpenCodeOptions` |
| `workspace` | Workspace paths/slugs, model library, generation orchestration, scaffolding | `ModelWorkspace`, `ModelEntry`, `ModelBuild`, `ModelGenerationService`, `ModelWorkspaceScaffolder`, `WorkspaceDocuments` |
| `mcp` | Pure-Java MCP stdio server (JSON-RPC 2.0) and five model tools | `McpServer`, `McpTools`, `McpToolResult` |
| `cli` | `modelcreator` command line (`jb model ...` delegates to it) | `CliProcessor`, `CliMain` |

The original standalone `render` and `desktop` modules were **not** ported: JavaBlocks Studio's
existing PBR viewport, scene tree and `ui` design system replace them, and `ModelSceneInstaller`
bridges exported bundles into the renderer.

Wiring: `editor` depends on `api project(':modelcreator')`; `tools` depends on
`implementation project(':modelcreator')`. Tests: 11 suites / 57 tests in `:modelcreator`, plus
`ModelSceneInstallerTest` (5) in `:editor`, `ModelCliTest` (1) in `:tools`, and the extended
Studio UI journey.

---

## 4. Workspace and exports

A **workspace** is simply a directory containing:

```
<workspace>/
  models/<slug>.model.json        # editable model recipes (AI-generated or hand-written)
  exports/<slug>/                 # JavaBlocks bundle per exported model
    <slug>.obj                    # Wavefront OBJ (v/vt/vn, usemtl)
    <slug>.mtl                    # companion materials
    <slug>.jbmodel.json           # self-contained mesh groups + PBR materials for JavaBlocks
    <slug>.jbs                    # preview scene using built-in primitives
```

- **Default root:** the process working directory (`models/` and `exports/` next to it), so `jb
  model ...` and Studio launched from the project root share the same library. Override with
  `--workspace <dir>` (CLI) or `-Djavablocks.modelWorkspace=<dir>` (Studio).
- **Scaffolding (`jb model new <dir> --name "<name>"`)**: creates `models/`, `exports/`,
  `.opencode/skills/model-creator/SKILL.md`, `opencode.json` (with the ModelCreator MCP server
  command), `AGENTS.md`, `README.md` and a starter recipe.
- **Startup registration:** Studio scans `exports/*/*.jbmodel.json` at startup and registers
  every material group's mesh and material in the renderer, so a saved scene that references a
  previously generated model renders without regenerating it.
- **`.jbmodel.json` contents:** `materials` (PBR fields matching JavaBlocks `PbrMaterial`) and
  `mesh.groups[]` (material key, `meshId`, interleaved `position3, normal3, uv2` floats). These are
  loaded with `MeshData.of(float[])` into `ProceduralMeshLibrary` and the PBR materials into
  `MaterialLibrary`.

### Scene insertion (`ModelSceneInstaller`)

When a model finishes generating (or **Add Selected to Scene** is clicked):

1. Each compiled material group is registered as a procedural mesh `<slug>__<material>` and its
   resolved PBR material (`MaterialSpec` → `PbrMaterial`, including emissive, clearcoat, sheen,
   transmission/alpha blend and validated parameters).
2. A detached node tree is built: a root node named after the recipe with provenance properties
   `modelSource = "modelcreator"`, `modelSlug`, `modelParts` and `modelFile` (exported `.jbmodel.json`
   path), plus one child per material group with `mesh = "<slug>__<material>"`, `material` and
   `triangles`.
3. The root is added through `EditorModel.addNode(...)`, so insertion is one undoable command. The
   new root is selected, the scene tree auto-expands its ancestors and shows a `MODEL` badge, and
   the PBR viewport renders the model immediately.
4. Generation is refused while play mode is active (controls are disabled and a warning is logged).

---

## 5. Studio workflow and running indicator

The **AI Model Creator** window (`ModelCreatorPanel`, in `editor`) is a themed floating window over
the Studio viewport, sized to fit the clamped Studio window (about 920×680 maximum, fitting inside
the 1440×801 client area on a 1600×900 desktop).

| Area | Behaviour |
|---|---|
| Entry points | Toolbar **Model AI** button; command palette **Open AI Model Creator**; startup property `javablocks.studio.open=model`; close with `Esc` or the title-bar close button |
| Prompt | Multi-line `TextArea` with a custom placeholder (hides as soon as text is entered) |
| Optional fields | **Name** (`--name`), **Model** (`provider/model`; placeholder `OpenCode default` — blank uses OpenCode's configured default model, the same model your OpenCode sessions use), **AAA critique + refine pass (2-pass)** checkbox (checked by default) |
| Action | **Generate Model with AI** — disabled while generating; button text changes to **Generating Model...**. **Cancel** (enabled only while generating) stops the run and kills the OpenCode child process |
| Running indicator | Animated `loader` spinner + phase label + progress bar + elapsed seconds + token/cost totals in the status card; a **RUNNING** pill with the spinner in the **LIVE AI ACTIVITY** header; streamed `AI thinking ...` reasoning text when OpenCode exposes it (`--thinking`); a live heartbeat row in the log (`Still waiting for OpenCode... 40s elapsed (no new output for 40s; the model is still working)`) updated every 10 s while OpenCode is quiet; the viewport shows a `MODEL AI` activity chip with a rotating spinner; the status bar shows `Model AI: <phase> (<elapsed>s)` |
| Live log | Auto-scrolling, colour-coded, capped at 600 lines, with **Clear Log**: prompt/passes info, phase banners, streamed assistant text (`AI ...`), reasoning (`AI thinking ...`), tool calls (`Tool <name> [status] - detail`), step tokens/cost (`Step finished (reason) | tokens in ..., out ..., reasoning ... | cost $...` plus run totals), provider retries, errors, heartbeat/waiting ticks, file saves, quality reports, export and scene-insertion lines |
| Model library | Scans `models/*.model.json`; lists name, part count and validity; selecting an entry builds/previews it and shows its quality report; refresh button |
| Quality report | Score/grade/AAA-ready stats and improvement hints for the selected or just-generated model |
| Add to Scene | Adds the selected library build (exporting first if needed) into the edited scene |
| Completion | Green status card (`Done - <name> (<triangles> triangles, score <n>/100)`), console milestones, success toast; on failure a red status card, `GENERATION FAILED` log line, error toast and console error; on cancel an amber `Cancelled - generation stopped` status, `GENERATION CANCELLED` log line, warning toast/console and controls re-enabled |

While a run is active, the Model AI controls are locked and theme switching is deferred (with a
warning toast) so the streaming log is never lost; closing the panel hides it but generation
continues and the status bar/console keep reporting progress. **Cancel** (or disposing the panel /
closing Studio) calls `OpenCodeClient.cancel()`, which terminates the `opencode` child process so
no orphaned generation is left running. Listener callbacks arrive on the OpenCode reader/worker
threads and are posted to a queue drained on the GL thread in `ModelCreatorPanel.tick(delta)`; the
spinner/pulse, elapsed timer and heartbeat animate/tick every frame. The panel lays out two fixed
columns (controls + library/quality on the left, live log on the right).

> The viewport `MODEL AI` chip is a stage-level overlay on the viewport; while the large Model AI
> window is open it sits behind that window and is visible when the window is closed. The panel's
> RUNNING pill, status card, progress bar, live log and the status bar progress line are always
> visible during generation.

---

## 6. Streaming events and live log

`OpenCodeCliClient` reads the `opencode run --format json --thinking` stdout **line by line** on a
background thread (stderr is merged into the stream), decoding each NDJSON event into zero or more
`AiStreamEvent`s; `ModelAiGenerator` forwards them to a `ModelGenerationListener`. The legacy
non-streaming APIs (`ask(prompt)`, `generate(...)` without a listener) are preserved. `--thinking`
asks OpenCode to emit reasoning/thinking blocks as they stream, so the live log shows `AI
thinking ...` text while the model reasons whenever the provider exposes visible thinking.

### 6.1 `AiStreamEvent` types

| Type | Meaning | Fields used |
|---|---|---|
| `STEP_START` | The AI started a new step (a model/tool round-trip) | `sessionId` |
| `TEXT` | New or replaced assistant text part snapshot | `partId`, `text` |
| `TEXT_DELTA` | Appended text for an existing part | `partId`, `text` (full snapshot), `delta` (newly appended text) |
| `REASONING` / `REASONING_DELTA` | Same as text, for reasoning/thinking parts | `partId`, `text`, `delta` |
| `TOOL` | Tool activity (started/running/completed/error) | `partId`, `toolName`, `status`, `detail` (title, input path, output excerpt) |
| `STEP_FINISH` | Step completed with usage metadata | `status` (finish reason), `inputTokens`, `outputTokens`, `reasoningTokens`, `costUsd` |
| `RETRY` | Provider retry notice | `detail` |
| `ERROR` | OpenCode error / process failure / timeout | `detail` |
| `RAW` | Non-JSON stdout/stderr log line passed through | `detail` |
| `HEARTBEAT` | Emitted every 10 s by `OpenCodeCliClient` while the process is alive but has produced no output (long model reasoning) | `detail` (`Still waiting for OpenCode... Ns elapsed (...)`) |

The parser tracks each part id: the first text event for a part is `TEXT`; when OpenCode sends an
updated snapshot for the same part it computes the appended suffix and emits `TEXT_DELTA` (or
replacement `TEXT` when the prefix diverges). Both the Studio log and the CLI streaming listener
update the same log line for deltas and start a new annotated line for replacements, so the UI
mirrors what the CLI emits rather than waiting for the run to finish. `step_finish` usage is
accumulated across steps and passes; `AiStreamEvent` has `isTextEvent()` and helper factories.

### 6.2 `ModelGenerationListener` phases

`ModelGenerationService`, `ModelAiGenerator` and the CLI notify a listener with:

| Callback | Payload / phase ids |
|---|---|
| `onPhase(phaseId, label, progress)` | `preparing` (0.04), `drafting` (0.12), `validating-draft` (0.42), `refining` (0.52), `validating-refine` (0.82), `finalizing` (0.92), `failed` |
| `onAiEvent(event)` | Every `AiStreamEvent` above |
| `onInfo(message)` / `onWarning(message)` | Milestones, fallback notices (e.g. refine failed, kept draft) |
| `onQuality(report, finalPass)` | Draft and final quality scores/warnings |
| `onRecipeSaved(path)` | Recipe file written to `models/` |
| `onComplete(result)` | Final `ModelGenerationResult` (success or failure), emitted once by the service |

CLI streaming log format (`jb model ai ...`, non-`--json` mode on stdout; `--json` writes the log to
stderr so stdout stays machine-readable JSON):

```
[drafting  15%] Designing the model recipe (pass 1/2)...
[ai] step started (session ses_...)
[ai] <streamed assistant text>
[tool] write [completed] - write - /path/to/models/<slug>.model.json
[step] finished (stop) | tokens in=120 out=45 reasoning=30 | cost=$0.0120
[model] Quality draft: Quality score: ...
[model] Recipe saved: /path/to/models/<slug>.model.json
...
```

A `[thinking]` prefix marks reasoning text; `[ai rewrite]`/`[thinking rewrite]` marks replacement
snapshots; errors/timeouts emit `[error]`; raw lines emit `[log]`; quiet waits emit
`[wait] Still waiting for OpenCode... <n>s elapsed (no new output for <n>s; the model is still
working)` every 10 seconds.

### 6.3 What the local OpenCode CLI actually streams (and why long runs look quiet)

Probed against the OpenCode CLI installed in this environment (`opencode run --format json
--thinking --auto`, version 2.6.7, default model `opencode-go/deepseek-v4.1-flash`):
`step_start`; `reasoning` (with `--thinking`; streamed as reasoning snapshots while the model thinks
when the provider exposes visible thinking text — probes showed a `reasoning` event 0.7 s after
`step_start`); `text` (one complete part snapshot when the assistant message finishes, not
per-token deltas); `tool_use` (with `state.status`, `state.title`, `state.input.path`,
`state.output`); `step_finish` (reason, tokens, cost); and `retry`/`error`. Some provider turns
return encrypted/empty reasoning instead of text, in which case no reasoning text is available to
show.

For a full AAA recipe prompt the reasoning model can spend a minute or more in hidden reasoning
before emitting reasoning text and the recipe tool call: an early run with an uncapped prompt (the
model produced 182 parts) took ~9.5 minutes including one provider WebSocket 1006 error that
OpenCode automatically retried; after tightening the prompt to target 24-60 parts (max 80) and
asking for concise planning, a real run with the default model completed in **155.7 s** (60 parts,
10,480 triangles, 100/100 grade S) and a `#low` run in **126.4 s** (61 parts, 97/100). During quiet
stretches the `opencode run` process is alive while stdout may contain only `step_start`. That is
why the integration:

- passes **`--thinking`** so visible reasoning streams into the live log (`AI thinking ...`) as it
  is generated;
- raised the default per-call timeout to **1800 seconds** (CLI `--timeout`, Studio
  `javablocks.model.timeoutSeconds`);
- emits a **HEARTBEAT event every 10 seconds** while the process is quiet, rendered as an updating
  wait row in the Studio log and `[wait]` lines in the CLI so the run never appears frozen;
- keeps the animated spinner, elapsed timer, progress bar and RUNNING pill active the whole time;
- provides **Cancel** (Studio) and terminates the child process on dispose/cancel so no orphaned
  `opencode run` keeps burning tokens after Studio closes;
- supports incremental `TEXT_DELTA` appends and replacement `TEXT` snapshots so any streamed text
  updates appear live when the CLI/model emits them.

There is no simulated token stream — the log reflects only real OpenCode events plus the
client-side heartbeat. If the same local `opencode` default model is used elsewhere, Model AI uses
that same model; enter `provider/model` in the Model field to override it.

**Same model, faster runs:** leaving Model blank uses the local OpenCode default (here
`opencode-go/deepseek-v4.1-flash`). With that default reasoning effort a full AAA recipe can take
several minutes per pass (hidden reasoning, then `--thinking` reasoning text arrives before the
file write). Appending the model's `#low` reasoning variant — e.g.
`opencode-go/deepseek-v4.1-flash#low` in the Model field or `--model` — keeps the **same model**
and completed a real 61-part recipe (quality 97/100, grade S) in about 2 minutes in verification.
Any `provider/model` (optionally `#variant`) supported by your OpenCode CLI can be entered.

---

## 7. CLI: `jb model` (and `./run.sh model`)

The JavaBlocks CLI delegates `jb model <args...>` to `com.javablocks.modelcreator.cli.CliProcessor`,
so all ModelCreator commands and options are available from the single `jb` launcher:

```
jb model ai|generate "<prompt>" [--workspace <dir>] [--name <name>] [--model provider/model]
         [--agent <name>] [--bin <opencode>] [--timeout <seconds>] [--no-auto]
         [--single-pass] [--export] [--json]
jb model list [--workspace <dir>] [--json]
jb model build <recipe> [--workspace <dir>] [--name <slug>] [--save] [--export]
jb model export <recipe> [--workspace <dir>] [--name <slug>] [--save]
jb model schema [--json]
jb model doctor [--workspace <dir>] [--bin <opencode>]
jb model new <dir> [--name <name>] [--mcp-command "<cmd>"] [--overwrite]
jb model mcp [--workspace <dir>]
jb model version | help
```

- `ai` (aliases `create`, `generate`) runs the full draft → validate → critique/refine → export
  pipeline and prints live phases, streamed AI text, tool calls, step tokens/cost, quality reports,
  save/export milestones and `[wait]` heartbeat lines every 10 seconds while OpenCode is quiet.
  `--json` prints the final JSON result on stdout only. Default `--timeout` is 1800 seconds
  (30 minutes) per OpenCode call; override with `--timeout <seconds>`.
- `build` validates and compiles a recipe, prints geometry stats and the quality report.
- `export` builds and writes the JavaBlocks bundle to `exports/<slug>/`.
- `list` prints saved recipes (`--json` for machine-readable output).
- `schema` prints the recipe DSL documentation or JSON Schema; `doctor` checks Java, workspace,
  model count and OpenCode CLI availability/version without reading credentials.
- Existing `jb new`, `validate`, `ai` (game), `export`, `plugins`, `version` commands are unchanged.
- `./run.sh` wraps the installDist launchers: no arguments launches Studio, `model ...` runs the
  ModelCreator CLI, `mcp ...` runs the MCP server, `cli ...`/`jb`-style commands run the JavaBlocks
  CLI, `demo ...` runs the Neon Plaza demo, and `JAVABLOCKS_REBUILD=1` forces a rebuild.

---

## 8. MCP server for OpenCode sessions

`jb model mcp` / `./run.sh mcp` starts a pure-Java MCP stdio server (JSON-RPC 2.0) exposing five
tools: `recipe_schema`, `list_models`, `get_model`, `create_model` (validate, save, compile,
quality-score and export), and `export_model`. `jb model new <dir>` writes an `opencode.json` that
points OpenCode at the MCP server (resolved absolute command, override with `--mcp-command`), plus
`AGENTS.md` and `.opencode/skills/model-creator/SKILL.md` so an interactive OpenCode session can
create, refine and quality-check models using the same pipeline. Check with `opencode mcp list`
inside a scaffolded workspace.

---

## 9. Tests and verification

- `:modelcreator:test` — 11 suites / 57 tests (recipe format/validation/schema, mesh builder and
  quality analyzer, JavaBlocks exporter, MCP server, OpenCode integration with fake executables,
  streaming/phase tests including heartbeat and cancellation, workspace and generation-service
  tests, CLI tests including streaming logs and `--json` stdout/stderr separation).
- `:editor:test` — `ModelSceneInstallerTest` (5 tests: mesh/material registration, PBR mapping, node
  tree, bundle parsing, bundle loading/registration).
- `:tools:test` — `ModelCliTest` (1 test: `jb model` help/schema/generate/list/build/export and
  unknown-command handling); existing `CliProcessorTest` (5 tests) still passes.
- `:ui:test` — `UiIconMasks` now has 33 icons (added `loader`); tests iterate all registered icons.
- `:client-desktop:uiJourney` — 135 assertions / 16 screenshots including viewport mouse-wheel
  zoom (and confirming scrolling over the inspector does not zoom the camera) plus a fake streaming
  OpenCode client that produces wait heartbeats, incremental text deltas, tool calls and token/cost
  metadata over several seconds: live log deltas, updating heartbeat row, RUNNING pill, spinner,
  progress, viewport chip, status bar, Generate/Cancel button states, quality report, auto-export
  files (`models/<slug>.model.json`, `exports/<slug>/{obj,mtl,jbmodel.json,jbs}`),
  generated node tree + registered meshes, selection, undoable insertion via `EditorModel.addNode`,
  toasts and startup registration of pre-exported bundles.

See [VERIFICATION.md](VERIFICATION.md) for the current recorded build/test/journey evidence.

---

## 10. Limitations and notes

- **AI text granularity and latency depend on OpenCode.** With the installed CLI/default reasoning model (`opencode-go/deepseek-v4.1-flash`), a full AAA recipe prompt can take several minutes per pass and stdout may stay quiet after `step_start` until the model writes the recipe (reasoning text is not exposed). The Studio log then shows an updating heartbeat row, animated spinner, elapsed timer and progress bar, and the CLI prints `[wait]` lines; assistant text/tool/step events appear as soon as OpenCode emits them. Incremental text deltas are supported if/when the CLI emits updated parts. Token-by-token streaming cannot be guaranteed from the current CLI. Default per-call timeout is 1800 s; use **Cancel** in Studio (which kills the OpenCode child) or `--timeout` in the CLI. Leaving the Model field blank uses the local OpenCode default model; no model is forced.
- **No external renderer module.** The standalone ModelCreator desktop/renderer was not ported;
  generated models are previewed and inserted in JavaBlocks Studio's PBR viewport. There is no
  separate model-only desktop app.
- **Mesh/GL limits:** shapes compile to triangles and render through the existing procedural mesh
  pipeline; there is no skeletal animation, skinning or texture-map baking. UVs are emitted by the
  mesh compiler. Very large recipes are bounded by recipe validation limits and GL mesh limits.
- **Scene preview `.jbs`** uses built-in primitive nodes (cube/sphere/cylinder/cone/plane); torus,
  capsule, extrude and lathe parts appear in the full OBJ and `.jbmodel.json` geometry, not the
  primitive `.jbs` preview.
- **Studio auto-insertion** requires edit mode; while playing, generation completes and exports
  but the log asks you to stop play mode and use **Add Selected to Scene**.
- **Model selection in the library** builds and scores the recipe locally; it does not call AI.
- **MCP** is stdio JSON-RPC with the five documented tools; it does not expose arbitrary shell
  commands or write outside the configured workspace.
- **No API keys** are stored anywhere; inference uses the local `opencode` login/subscription. If
  `opencode` is missing, `doctor` and the Studio log report it and generation fails cleanly.
- **Tests never call a live model.** Streaming is verified with fake executables and an in-process
  fake streaming client; the real OpenCode integration was probed manually and documented in
  [VERIFICATION.md](VERIFICATION.md).
