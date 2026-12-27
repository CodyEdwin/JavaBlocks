---
name: javablocks
description: Build and edit JavaBlocks games, scenes (.jbs), JB Script gameplay, engine modules, and OpenCode AI flows. Use when working anywhere in a JavaBlocks project or this repository.
---

# JavaBlocks skill

## Engine quick reference

- `core`:
  - Nodes: `SceneTree`, `Node` (`addChild/insertChild`, groups, lifecycle signals, process modes), `NodeRegistry`, `SceneSerializer`.
  - ECS: `World`, `Entity`, `ComponentType`, `Query`, `EntitySystem`; components `TransformComponent`, `VelocityComponent`, `NodeComponent`.
  - Rendering: `LibGdxSceneRenderer`, `PbrMaterial`, `MaterialLibrary.withDefaults()`, `LightingEnvironment`, `QualitySettings`, `RenderQueue`.
  - Physics: `PhysicsWorld2D` (Box2D), `PhysicsWorld3D` (boxes/spheres, raycasts, fluids).
  - Networking: `GameServer`, `GameClient`, `ReplicationServer`, `ReplicationClient`, `MatchmakingQueue`, `ZoneStreamService`.
  - Scripting: `JbScript`, `SceneScriptHost` (`spawn`, `spawn_mesh`, `move`, `set_property`, `get_property`, `remove`, `node_exists`).
  - AI/procgen: `AStarPathfinder`, `StateMachine`, `BehaviorTree`, `TerrainGenerator`, `ThermalErosion`, `HydraulicErosion`, `PropScatter`.
- `ui`: in-house Scene2D design system — `UiTheme`/`UiPalette` (dark default, light, high-contrast), `UiSkinBuilder`, `UiComponents`, `UiTreeModel`/`UiTreeView`, `UiCollapsibleSection`, `UiStatusBar`, `UiToastHost`/`UiToastQueue`, `UiCommandPalette`/`UiCommandPaletteOverlay`, `UiDialogs`. Generated icons/rounded drawables, no external assets. See `docs/UI_GUIDE.md`.
- `editor`: `EditorModel` (undo/redo commands, inspector, console, play mode), `StudioApplication` (built on `ui`), `StudioWindow` (screen-fitting window sizing), `StudioLauncher`. Run `./gradlew :client-desktop:uiJourney` under Xvfb for scripted UI verification.
- `opencode`: `OpenCodeCliClient`, `OpenCodeOptions`, `OpenCodePromptBuilder`, `OpenCodeWorkspace`.
- `marketplace` / `server`: H2 services + REST API.
- `assets`: `AssetRegistry`, `AssetPipeline`, `HotReloadService`, `ObjImporter`, `AtlasPacker`, `ProceduralTexture`.
- `plugins`: `Plugin`, `PluginContext`, `PluginManager`, `PluginServiceLoader`.

## Scene (.jbs) essentials

```json
{"type":"Node","name":"Scene","visible":true,"processMode":"INHERIT","processing":true,"physicsProcessing":true,
 "position":[0,0,0],"rotation":[0,0,0,1],"scale":[1,1,1],"groups":[],
 "properties":{},"children":[
   {"type":"Node","name":"Crate","position":[0,1,0],"rotation":[0,0,0,1],"scale":[1,1,1],"groups":[],
    "properties":{"mesh":"cube","material":"gold"},"children":[]}
 ]}
```

Mesh properties: `mesh` = cube/sphere/cylinder/cone/plane (or registered id), `material` = gold/brushed_steel/cobalt_plastic/neon_cyan/neon_magenta/glass/concrete/rubber_dark/plaza/patina/ruby, optional `script`.

## JB Script essentials

Indentation-based:
```
var total = 0
func fib(n):
    if n < 2:
        return n
    return fib(n - 1) + fib(n - 2)
for i in range(5):
    host("spawn_mesh", "Coin", "sphere", "gold", i * 2, 1, 4)
    print("fib", fib(i))
```

Built-ins: `print`, `len`, `range`, `str`, `int`, `float`, `abs`, `min`, `max`, `clamp`, `append`, `host`. Execution is step-limited.

## Workflow

1. Read existing files before editing; keep diffs focused.
2. Add/adjust JUnit tests under the owning module.
3. Run `./gradlew :<module>:test`, then `./gradlew test` for cross-module changes.
4. For AI game building, invoke OpenCode with project context; never store API keys.
5. For scene edits, validate with `SceneSerializer.load` / `jb validate`.
