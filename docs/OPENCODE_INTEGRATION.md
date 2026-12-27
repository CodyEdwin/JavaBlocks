# OpenCode AI Game Builder Integration

JavaBlocks uses your **OpenCode Go subscription** through the local OpenCode CLI. There is no API-key field and no key is written to disk — OpenCode keeps its own authentication, and JavaBlocks simply runs `opencode run`.

## Prerequisites

1. Install OpenCode (`opencode --version`).
2. Sign in to your OpenCode Go subscription with OpenCode's normal login flow (for example `opencode auth login`, or your existing configured provider).
3. Confirm the CLI can run a prompt:

```bash
opencode run --format json --auto "Reply with PONG"
```

## From the CLI

```bash
# Create a project; this writes opencode.json, AGENTS.md and .opencode/skills/javablocks/SKILL.md
./gradlew :tools:run --args="new /tmp/MyGame --name \"My Game\""

# Ask AI to build a feature
./gradlew :tools:run --args="ai /tmp/MyGame Add a row of spinning gold coins and a jump script"

# Useful options
./gradlew :tools:run --args="ai /tmp/MyGame Refactor the script --model opencode-go/glm-5 --agent build --timeout 240"
./gradlew :tools:run --args="ai /tmp/MyGame Explain the scene --no-auto"
```

- The prompt includes the project name and `scenes/main.jbs` content wrapped in `<scene>…</scene>`, followed by JavaBlocks API facts and the `javablocks` skill guidance.
- `--auto` is on by default so OpenCode can edit files in the project directory; pass `--no-auto` to require per-action approval.
- If `JAVABLOCKS_OPENCODE_BIN` is set, that executable is used instead of `opencode` from `PATH` (handy for custom installs).
- The CLI prints the assistant text and the OpenCode session id. OpenCode may create or modify files in the project directory; inspect changes and re-run `jb validate scenes/main.jbs` afterwards.

## From JavaBlocks Studio

1. Run the Studio: `./gradlew :client-desktop:run --args="studio"`.
2. Click **AI Help**. A floating **AI Game Builder – OpenCode** window opens.
3. Type a request, e.g. `Add a spinning row of gold coins and a JB Script that moves them up and down`.
4. Keep **Auto-approve tool actions in this project** checked if you want OpenCode to freely edit files in the working directory (default), or uncheck it.
5. Press **Ask OpenCode** (or edit and ask again — follow-ups reuse the same OpenCode session).

Studio behavior:

- The request runs asynchronously on a daemon thread; the UI keeps rendering and shows a status line.
- The current edited scene is serialized with `EditorModel.toJson()` and embedded in the prompt, so the AI sees your scene even before you save.
- Replies show assistant text, elapsed time, OpenCode session id and reported cost. Failures (CLI missing, not logged in, timeout) appear in the window and in the Studio console.
- Start a new conversation by beginning the prompt with `/new ` (resets the session before sending).
- On first open, Studio checks `opencode` on `PATH`; if missing it explains that OpenCode must be installed and signed in.

## What gets scaffolded

`opencode.json`:

```json
{
  "$schema": "https://opencode.ai/config.json",
  "instructions": ["AGENTS.md"]
}
```

`AGENTS.md` — concise project rules (scene format, mesh/material names, JB Script basics, host bridge).

`.opencode/skills/javablocks/SKILL.md` — a project skill with YAML frontmatter (`name: javablocks`, `description: ...`) that OpenCode can load when helping with the project.

## Protocol details

`OpenCodeCliClient` runs:

```
opencode run --format json [--session <id>] [--model <provider/model>] [--agent <name>] [--auto] <prompt>
```

It reads NDJSON events from stdout:

- `{"type":"step_start","sessionID":"ses_…", …}` — captures the session id.
- `{"type":"text","part":{"id":"…","text":"…"}}` — collects assistant text; repeated events for the same `part.id` replace earlier partial text (the ModelCreator streaming parser turns appended snapshots into `TEXT_DELTA` events for its live log).
- `{"type":"step_finish", "cost": 0.012, …}` — accumulates cost metadata.
- `{"type":"error","error":{"data":{"message":"…"}}}` — surfaces the failure.

Sessions are reused on subsequent calls (`--session`). If output is not JSON (custom wrapper), raw stdout is treated as the reply. Timeouts kill the child process and return a structured failure. Non-zero exits return `success=false` with stderr/stdout text.

## AI 3D model creator (`jb model` / Studio **Model AI**)

ModelCreator uses the same local OpenCode CLI through its own streaming client (in the
`:modelcreator` module) to write 3D model recipes, then validates, compiles, quality-scores,
refines and exports them to JavaBlocks bundles. It also ships an MCP stdio server (`jb model mcp` /
`./run.sh mcp`) with `recipe_schema`, `list_models`, `get_model`, `create_model` and `export_model`
tools for interactive OpenCode sessions, and `jb model new <dir>` scaffolds an `opencode.json`
pointing at it. In Studio, **Model AI** streams every AI message/tool call/step token/cost into a
live activity log with a running indicator and inserts the finished model into the scene. See
[MODEL_CREATOR.md](MODEL_CREATOR.md).

## Verified in this repository

- **Real OpenCode Go smoke (manual):** `opencode run --format json --auto --title javablocks-integration-smoke "Reply with exactly one word: PONG"` returned a `step_start` with session `ses_d48a8493effe2OGh2JztiBicPV`, a `text` part `PONG`, and `step_finish` with cost `0`.
- **Automated tests:** `OpenCodeIntegrationTest` uses fake executable scripts to verify argument construction, first call vs. session continuation, `--auto` omission, NDJSON parsing, error events, non-zero exit, timeout, missing binary, plain-output wrappers, options validation, prompt context and scaffolding.
- **Studio panel:** compiled and smoke-launched with the LWJGL3 app under Xvfb. A live model call from inside Studio is intentionally left to the user's session; the same client/client invocation path is covered by the manual CLI smoke above and the module tests.

## Security notes

- JavaBlocks stores no API keys or OpenCode credentials. Inference bills/uses your OpenCode subscription through OpenCode's own authentication.
- Auto-approve allows OpenCode tools to edit files in the process working directory (for `jb ai`, the project directory; for Studio, the directory Studio was launched from). Only run it on projects you intend the AI to edit.
- Replies are untrusted text. Generated scenes should be validated (`jb validate`) and scripts execute with the JB Script step budget.
- Plugin isolation (`plugins` module) is separate from OpenCode; OpenCode is a host-level developer assistant, not a sandboxed marketplace plugin.
