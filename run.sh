#!/bin/sh
# JavaBlocks launcher.
#
# Usage:
#   ./run.sh                              Launch JavaBlocks Studio (default)
#   ./run.sh studio [options...]          Launch Studio explicitly (forwards options)
#   ./run.sh demo [--frames N ...]        Launch the Neon Plaza PBR demo
#   ./run.sh model <command> [args...]    AI 3D Model Creator CLI (ai|generate, list, build, export, schema, doctor, new, mcp)
#   ./run.sh mcp [--workspace DIR]        Run the AI Model Creator MCP stdio server (for OpenCode)
#   ./run.sh cli <command> [args...]      JavaBlocks CLI (new, validate, ai, model, export, plugins, version, help)
#   ./run.sh <jb-command> [args...]       Shorthand for ./run.sh cli <jb-command> [args...]
#
# Builds the installDist launchers on first use (or when JAVABLOCKS_REBUILD=1).
# Examples:
#   ./run.sh
#   ./run.sh demo
#   ./run.sh model ai "a detailed arcane crystal sword with glowing runes" --export
#   ./run.sh model list --workspace ~/Models
#   ./run.sh cli validate scenes/main.jbs
#
# AI generation uses your locally installed, authenticated `opencode` CLI
# (OpenCode Go subscription supported); no API keys are stored by JavaBlocks.
set -eu

ROOT=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
DESKTOP_BIN="$ROOT/client-desktop/build/install/javablocks-desktop/bin/javablocks-desktop"
CLI_BIN="$ROOT/tools/build/install/javablocks/bin/javablocks"

build_distributions() {
    if [ -x "$ROOT/gradlew" ]; then
        echo "Building JavaBlocks distributions..." >&2
        (cd "$ROOT" && ./gradlew -q :client-desktop:installDist :tools:installDist) >&2
    else
        echo "JavaBlocks distributions not found in $ROOT and ./gradlew is missing." >&2
        exit 1
    fi
}

ensure_desktop() {
    if [ "${JAVABLOCKS_REBUILD:-0}" = "1" ] || [ ! -x "$DESKTOP_BIN" ]; then
        build_distributions
    fi
}

ensure_cli() {
    if [ "${JAVABLOCKS_REBUILD:-0}" = "1" ] || [ ! -x "$CLI_BIN" ]; then
        build_distributions
    fi
}

usage() {
    cat <<'EOF'
JavaBlocks launcher

Usage:
  ./run.sh                              Launch JavaBlocks Studio (default)
  ./run.sh studio [options...]          Launch Studio explicitly
  ./run.sh demo [--frames N --screenshot file.png ...]
                                        Launch the Neon Plaza PBR demo
  ./run.sh model <command> [args...]    AI 3D Model Creator CLI:
                                          ai|generate "<prompt>" [--workspace DIR] [--name NAME]
                                              [--model provider/model] [--single-pass] [--export] [--json]
                                          list|build|export|schema|doctor|new|mcp [args...]
  ./run.sh mcp [--workspace DIR]        Run the Model Creator MCP stdio server for OpenCode
  ./run.sh cli <command> [args...]      JavaBlocks CLI (new, validate, ai, model, export, plugins, version)
  ./run.sh <jb-command> [args...]       Shorthand for ./run.sh cli <jb-command> [args...]

Environment:
  JAVABLOCKS_REBUILD=1                  Force rebuilding the installDist launchers
  JAVABLOCKS_OPENCODE_BIN=<path>        OpenCode executable for Studio Model AI (CLI: --bin or MODELCREATOR_OPENCODE_BIN)
  JAVABLOCKS_MODEL_WORKSPACE=<dir>      Model workspace root (default: current directory -> models/, exports/)
  JAVA_TOOL_OPTIONS="..."               Forward JVM flags (e.g. -Djavablocks.studio.theme=light)

Examples:
  ./run.sh
  ./run.sh demo
  ./run.sh model ai "an arcane crystal lantern with glowing core" --name "Arcane Lantern" --export
  ./run.sh model list --workspace ~/Models
  ./run.sh mcp --workspace .
EOF
}

if [ "$#" -eq 0 ]; then
    ensure_desktop
    exec "$DESKTOP_BIN"
fi

case "$1" in
    studio)
        shift
        ensure_desktop
        exec "$DESKTOP_BIN" "$@"
        ;;
    demo)
        shift
        ensure_desktop
        exec "$DESKTOP_BIN" demo "$@"
        ;;
    model)
        shift
        ensure_cli
        exec "$CLI_BIN" model "$@"
        ;;
    mcp)
        shift
        ensure_cli
        exec "$CLI_BIN" model mcp "$@"
        ;;
    cli)
        shift
        ensure_cli
        exec "$CLI_BIN" "$@"
        ;;
    help|-h|--help)
        usage
        ;;
    new|validate|ai|export|plugins|version)
        ensure_cli
        exec "$CLI_BIN" "$@"
        ;;
    --*)
        ensure_desktop
        exec "$DESKTOP_BIN" "$@"
        ;;
    *)
        echo "Unknown run.sh target: $1" >&2
        echo "Run './run.sh help' for usage." >&2
        exit 2
        ;;
esac
