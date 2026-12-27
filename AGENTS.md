# JavaBlocks repository guide (for OpenCode and contributors)

Use the `javablocks` skill (`.opencode/skills/javablocks/SKILL.md`) for engine APIs and scene/script formats.

## Build and verify

```bash
./gradlew test                       # all module tests
./gradlew build                      # jars + distributions
./gradlew :benchmarks:run --args="--out docs/BENCHMARK_RESULTS.md"
./gradlew :client-desktop:run --args="demo --frames 30 --screenshot /tmp/jb-demo.png"
./gradlew :client-desktop:run --args="studio"
xvfb-run -a -s "-screen 0 1440x900x24" env LIBGL_ALWAYS_SOFTWARE=1 ./gradlew :client-desktop:uiJourney   # scripted Studio UI journey
./gradlew :server:run                # local REST backend on :8080
```

Under Xvfb use `env DISPLAY=:98 LIBGL_ALWAYS_SOFTWARE=1 ...`; desktop apps disable audio for headless compatibility.

## Architecture in one minute

- `core`: Node/SceneTree + ECS + signals, `.jbs` scene JSON, rendering (`com.javablocks.core.render`), physics (`...physics`), audio, input, networking (`...net`), JB Script (`...script`), AI (`...ai`), procedural generation (`...procgen`).
- `ui`: procedural design system (`UiTheme`/`UiPalette` tokens, `UiIconMasks`/`UiRoundedMask`/`UiDrawables`, `UiSkinBuilder`, `UiComponents`, `UiTreeView`, `UiCollapsibleSection`, `UiStatusBar`, `UiToastHost`, `UiCommandPaletteOverlay`, `UiDialogs`); no external image/font assets.
- `editor`: `EditorModel` (headless undo/redo/inspector/console/play mode), `StudioApplication` (LWJGL3 + Scene2D.ui on the `ui` module + live renderer + AI window), `StudioWindow` (screen-fitting window bounds), `StudioLauncher`.
- `opencode`: OpenCode CLI client (`opencode run --format json`), NDJSON event parser, session continuation, prompt builder, project scaffold (`opencode.json`, `AGENTS.md`, skill).
- `marketplace` + `server`: H2 services and REST API.
- `assets`, `plugins`, `tools`, `benchmarks`, `client-*`.

## Rules for AI edits

1. Keep everything pure Java 21 + LibGDX/H2; do not add native or non-Java dependencies.
2. Preserve API compatibility unless the task asks to change it; add tests for new behaviour.
3. Run the narrowest relevant test task, then `./gradlew test` before claiming completion.
4. Never store API keys or credentials. AI inference uses the local OpenCode login/subscription.
5. Scene files use `res://` resource paths and the `.jbs` format; JavaBlocks scenes are validated with `jb validate` or `SceneSerializer.load`.
6. Update docs in `docs/` when behaviour or limitations change; do not overstate unimplemented features (see `docs/LIMITATIONS.md`).
