# JavaBlocks Tutorials

## 1. Your first scene in Studio

1. Start Studio: `./gradlew :client-desktop:run --args="studio"`. The window picks a size that fits your screen automatically (Studio Dark is the default theme; use the sun/moon button in the toolbar to switch to light mode).
2. Studio opens a starter showcase scene (floor, gold orb, pedestal, neon pillar, glass bubble, cones, orbiters).
3. Orbit the live viewport with **right-drag**; zoom with the **scroll wheel**; click **Reset View** in the viewport overlay to restore the camera.
4. Click any node in the **Scene** tree (for example `GoldOrb`), or use the search box (`Search nodes...`) and the **Up/Down/Left/Right** keys with **Enter** to navigate. Chevrons expand or collapse branches.
5. The **Inspector** shows a selection card plus collapsible `Node`, `Transform`, `Appearance` and `Details` cards. Adjust **Position Y** from `2` to `2.8` in the `Transform` row and click the **Brushed Steel** or **Neon Magenta** material chip (or type a custom name in `Material name`), then click **Apply Changes**. Each edit becomes an undoable command and shows a confirmation toast. Expand `Node` to rename the node or toggle visibility.
6. Use the toolbar **Undo** / **Redo** buttons or `Ctrl+Z` / `Ctrl+Y` to step through history.
7. Click **Cube** or **Sphere** below the tree to add a primitive; the red trash button (or `Delete`) removes the selected child node (the scene root cannot be deleted).
8. Press `Ctrl+K` (or the toolbar search icon) to open the **command palette** and run any Studio action by typing, e.g. `add cube`, `toggle light`, `play`, `save`.
9. In the console at the bottom type `stats` and press Enter, or `save /tmp/my-first-scene.jbs`. Use the `Filter output...` field to search the log, `Clear` to empty it, and `Up`/`Down` in the input for command history.
10. Press `F1` at any time for the keyboard/controller shortcut sheet. The status bar shows the latest action, scene stats, FPS and controller connection. A full component/theming reference is in [UI_GUIDE.md](UI_GUIDE.md).

## 2. Console commands and JB Script

Open the console field and try:

```
spawn Coin sphere gold
rename Coin Treasure
select Treasure
stats
save /tmp/treasure.jbs
```

To attach a script, use code (Studio's inspector currently exposes name/transform/material; script properties can be set through `EditorModel` or a `.jbs` file):

```
host("spawn_mesh", "WelcomeCube", "cube", "neon_magenta", 0, 0.6, 3)
print("Welcome to JavaBlocks!")
```

Put that string in a node's `script` property, save the scene and press **Play**. The script executes on an isolated copy of the scene; the edit tree stays unchanged. You can spawn nodes, move them and set properties:

```
host("spawn_mesh", "Beacon", "sphere", "neon_cyan", 0, 2, 0)
host("set_property", "Beacon", "material", "gold")
host("move", "Beacon", 2, 2, 0)
print("beacon ready")
```

More JB Script:

```
var total = 0
for i in range(1, 11):
    if i % 2 == 0:
        continue
    total += i
print("odd sum", total)      # 25

func fib(n):
    if n < 2:
        return n
    return fib(n - 1) + fib(n - 2)

print("fib(10) =", fib(10))  # 55
```

If `Play` shows `[ERROR] Script error on …` in the console, the edit scene is still safe — fix the script and press Play again. Infinite loops are stopped by the step budget.

## 2b. Play with an Xbox One controller

Connect your Xbox One controller by USB or pair it over Bluetooth, then start the demo (`./gradlew :client-desktop:run --args="demo"`) or Studio (`./gradlew :client-desktop:run --args="studio"`). The demo HUD changes from `Xbox One: none - plug in an Xbox One controller` to `connected - <your controller name>`; Studio logs `Controller connected: ...` in the console and adds `PAD` to the FPS readout.

| Control | Neon Plaza demo | JavaBlocks Studio |
|---|---|---|
| Right stick | Orbit camera | Orbit the 3D preview |
| LT / RT | Zoom out / in | Zoom out / in |
| A | Toggle auto-orbit | Play / resume play mode |
| X | Reset camera and auto-orbit | — |
| Y | — | Pause / resume play mode |
| B | — | Stop play mode |
| View / Back | — | Undo edit |
| Xbox Guide | — | Redo edit |
| Menu / Start | Exit demo | — |

Unplugging the controller clears held buttons/axes so the camera never sticks. If another controller is connected it takes over automatically. Full layout, custom mapping and rumble notes: [CONTROLLER_SUPPORT.md](CONTROLLER_SUPPORT.md).

## 3. Make a new project and ask AI to build it

```bash
./gradlew :tools:run --args="new /tmp/NeonRunner --name \"Neon Runner\""
cd /tmp/NeonRunner
```

OpenCode is already configured by the scaffolder (`opencode.json`, `AGENTS.md`, `.opencode/skills/javablocks/SKILL.md`). Ask for a change:

```bash
cd /home/reich/Projects/Java/JavaBlocks
./gradlew :tools:run --args="ai /tmp/NeonRunner Add a row of five gold coins at z=4 and a JB Script that moves them up and down"
```

The AI receives the current `scenes/main.jbs`, JavaBlocks API notes and your request. It can inspect or edit files in `/tmp/NeonRunner`. Review its changes, then validate:

```bash
./gradlew :tools:run --args="validate /tmp/NeonRunner/scenes/main.jbs"
```

In Studio's **AI Help** window the same flow works against the working directory; prompts include the currently edited scene automatically.

## 4. Run a local multiplayer session

```java
GameServer server = new GameServer(60, 6f, "lobby");
server.start(8081);

GameClient a = new GameClient("127.0.0.1", 8081, "Ada");
GameClient b = new GameClient("127.0.0.1", 8081, "Grace");
a.connect();
b.connect();

a.sendInput(1, 0, 90, 1f / 60f);   // predicted instantly
// Wait for snapshots: b sees Ada's entity move; a reconciles with ack
a.callRpcBlocking("ping", "", 2000); // "pong"
a.sendChat("hello world");           // broadcast, sanitized
```

See `core/src/test/java/com/javablocks/core/NetworkingTest.java` for a complete loopback test harness.

## 5. Start the backend and publish an asset

```bash
./gradlew :server:run
# Log in as creator / javablocks123
curl -s -X POST http://127.0.0.1:8080/api/auth/login -H 'Content-Type: application/json' \
  -d '{"username":"creator","password":"javablocks123"}'
```

Use the returned token as `Authorization: Bearer <token>`:

```bash
# Create a listing (enters moderation)
curl -s -X POST http://127.0.0.1:8080/api/marketplace/listings \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"title":"Crystal Pack","description":"Five crystals","category":"Models","type":"MODEL","price":120,"tags":"crystal,gem"}'

# Admin approves from /api/moderation/queue, then buyers can search, buy and rate:
curl -s 'http://127.0.0.1:8080/api/marketplace/listings?q=crystal&sort=rating'
curl -s -X POST http://127.0.0.1:8080/api/marketplace/listings/1/purchase -H "Authorization: Bearer $PLAYER_TOKEN"
```

Demo accounts: `admin`, `creator`, `player` — all with password `javablocks123`.

Publish a project bundle for external SDK packaging:

```bash
./gradlew :tools:run --args="export android /tmp/NeonRunner --out /tmp/exports"
cat /tmp/exports/android/export-manifest.json
```

## 6. Plugins in 30 seconds

Implement `com.javablocks.plugins.Plugin`, add its class name to `META-INF/services/com.javablocks.plugins.Plugin` on the classpath, and call `model.loadDiscoveredPlugins()` (Studio does this automatically). Inside `onLoad(PluginContext context)` you can:

```java
context.log("hello from my plugin");
context.registerCommand("greet", args -> "Hi " + String.join(" ", args));
context.registerPanel("my-panel", "My Tool");
```

Every API is permission-checked. A plugin loaded with `EnumSet.of(LOG)` cannot register commands, panels, events or access its data directory.

## 7. Hot reload assets

```java
AssetRegistry registry = new AssetRegistry();
AssetPipeline pipeline = new AssetPipeline(registry);
HotReloadService hot = new HotReloadService(pipeline);
hot.events().connect(event -> System.out.println(event.path() + " -> v" + event.newVersion()));
hot.notifyChanged("res://textures/hero.png", newPngBytes);  // bumps version, lists dependents
```

Dependents are determined through `AssetRegistry.put(..., List.of(dependencyPaths))`. Failed re-imports keep the previous version and emit `success=false`.
