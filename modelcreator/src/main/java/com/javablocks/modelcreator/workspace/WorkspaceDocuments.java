package com.javablocks.modelcreator.workspace;

import java.util.List;

/** Markdown documents scaffolded into workspaces (AGENTS.md, skill, README). */
public final class WorkspaceDocuments {
    private WorkspaceDocuments() {
    }

    public static String skillMarkdown() {
        return """
                ---
                name: model-creator
                description: Create and refine high-quality, AAA-style procedural 3D models for JavaBlocks using the ModelCreator recipe DSL and ModelCreator MCP/CLI tools. Use whenever asked to make, edit, improve, or export a 3D model in this workspace.
                ---

                # ModelCreator skill

                You are a lead AAA 3D model artist using ModelCreator. You turn user prompts into detailed recipe models
                that preview in the LibGDX desktop app and export to JavaBlocks (OBJ/MTL, .jbmodel.json, .jbs).

                ## Tools (ModelCreator MCP server)

                If a request already provides a target recipe file path and asks you to write that file (for example
                a `modelcreator ai` draft/refine prompt), skip MCP tools: write only that one JSON file and reply.
                Do not inspect ModelCreator or JavaBlocks source code or run shell commands for those calls.
                For interactive model requests, use the MCP tools below.

                - `recipe_schema`: read the full recipe DSL documentation before authoring or editing.
                - `list_models`: inspect models already in `models/`.
                - `get_model`: read a recipe and its quality report.
                - `create_model`: validate, save (`models/<slug>.model.json`), compile, quality-score and optionally
                  export (`exports/<slug>/`). Arguments: `recipe` (full recipe object), optional `name`/`slug`, `export` (bool).
                - `export_model`: build the JavaBlocks bundle for an existing recipe.

                ## Non-negotiable AAA quality rules

                1. Never return a single primitive or a crude blockout. Hero assets should be layered assemblies of
                   24-80 parts (minimum 12 for any non-trivial object), built from all relevant shape families.
                2. Strong silhouette: clear primary form, secondary structures/joints, and tertiary greebles/trims.
                3. Break up surfaces: panels, armor plates, collars/bands, bolts, vents/slats, insets, cables or rails.
                   Mirror left/right and front/back details unless the design is intentionally asymmetric.
                4. Use the right shape: boxes for panels/plates, cylinders/cones for barrels/nozzles/columns, spheres/capsules
                   for organic or rounded forms, tori for rings/collars/halos, extrude for custom silhouettes (blades,
                   shields, wings, fins, badges), lathe for turned profiles (vases, barrels, lamps, columns, nozzles).
                5. Materials: 3-5 coordinated PBR materials with metallic/roughness contrast, a primary body material,
                   secondary trim, and a restrained accent/emissive focal material. Define custom materials when needed.
                6. Ground the model near y=0, centered on x/z, facing +Z, unless the prompt asks otherwise.
                7. Respect limits: <=200 parts, <=300000 triangles, simple extrude polygons, valid lathe profiles.
                8. Always call `create_model`, read the returned quality score/warnings, and iterate to fix every warning
                   before finishing. Export with `export_model` or `create_model` with export=true.

                ## Recipe DSL summary

                - Top-level: `format="modelcreator-recipe"`, `version=1`, `name`, `description`, `materials`, `parts`.
                - Part fields: `shape`, shape parameters, `position` [x,y,z], `rotation` [rx,ry,rz] Euler degrees,
                  `scale` number or [sx,sy,sz], `material`, optional `smooth`.
                - Shapes: box (`size` [w,h,d]), sphere (`radius`, `stacks`, `slices`), cylinder (`radiusTop`,
                  `radiusBottom`, `height`, `segments`), cone (`radius`, `height`, `segments`), torus (`majorRadius`,
                  `minorRadius`, `majorSegments`, `minorSegments`), capsule (`radius`, `height`, `segments`), plane
                  (`size` [w,d]), extrude (`polygon` [[x,y],...], `depth`), lathe (`profile` [[radius,y],...], `segments`).
                - Materials: presets default, gold, brushed_steel, glass, neon_cyan, neon_magenta, neon_gold,
                  cobalt_plastic, rubber_dark, concrete, plaza, patina, ruby; or custom objects with optional `preset`,
                  `baseColor`/`color`, `metallic`, `roughness`, `emissive`, `emissiveIntensity`, `opacity`,
                  `reflectance`, `clearcoat`, `transmission`.
                - Call `recipe_schema` for the complete reference and example.
                """;
    }

    public static String agentsMarkdown(String projectName) {
        String name = projectName == null || projectName.isBlank() ? "ModelCreator Workspace" : projectName.trim();
        return """
                # %s - ModelCreator workspace guide

                This workspace holds AI-generated 3D models for the JavaBlocks game engine.

                ## Layout

                - `models/<slug>.model.json` - editable ModelRecipe JSON DSL files (source of truth).
                - `exports/<slug>/<slug>.obj` + `.mtl` - geometry/material bundle importable by JavaBlocks `ObjImporter`.
                - `exports/<slug>/<slug>.jbmodel.json` - per-material interleaved vertex arrays + PBR materials for
                  direct JavaBlocks `MeshData.of(...)`/`PbrMaterial` consumption.
                - `exports/<slug>/<slug>.jbs` - JavaBlocks scene using built-in primitives (cube/sphere/cylinder/cone/plane).

                ## Creating models

                Use the `modelcreator` MCP server tools in OpenCode (`recipe_schema`, `list_models`, `get_model`,
                `create_model`, `export_model`) or run the CLI:

                ```bash
                modelcreator ai "<what you want>" --workspace .
                modelcreator build models/<slug>.model.json
                modelcreator export models/<slug>.model.json
                ```

                ## Quality bar (AAA-first)

                Every generated model must be a layered, game-ready hero asset, not a placeholder primitive:
                strong silhouette; 24-80+ parts for hero objects (minimum 12); panels/trims/collars/greebles/insets;
                mirrored details; 3-5 coordinated PBR materials with metallic/roughness contrast and a restrained
                emissive accent; grounded near y=0; extrude/lathe used for custom silhouettes and turned forms;
                <=200 parts and <=300000 triangles. Call `create_model`, inspect the quality score and warnings,
                then iterate until warnings are resolved and the score is high (AAA-ready >= 75).

                ## Rules for AI agents

                1. Read `recipe_schema` (via MCP) or `modelcreator schema` before authoring recipes.
                2. Author complete recipes with only documented fields; never use comments in JSON files.
                3. Always validate/build through `create_model`/`export_model` before reporting completion.
                4. Never store API keys or credentials. Inference uses the local authenticated OpenCode CLI /
                   OpenCode subscription.
                5. Keep model source in `models/*.model.json`; regenerate `exports/` rather than editing exports by hand.
                """.formatted(name);
    }

    public static String readmeMarkdown(String projectName, List<String> mcpCommand) {
        String name = projectName == null || projectName.isBlank() ? "ModelCreator Workspace" : projectName.trim();
        String command = mcpCommand == null || mcpCommand.isEmpty() ? "modelcreator mcp" : String.join(" ", mcpCommand);
        return """
                # %s

                ModelCreator workspace. Models are written in the ModelRecipe JSON DSL and export into
                JavaBlocks-ready formats.

                ## AI session with OpenCode

                This workspace contains `opencode.json`, `AGENTS.md` and `.opencode/skills/model-creator/SKILL.md`.
                Start OpenCode here and ask for a model, for example:

                ```bash
                opencode
                > build a detailed sci-fi arcane crystal sword with gold filigree and a glowing rune core
                ```

                OpenCode uses the configured `modelcreator` MCP server (`%s`) to validate, save, quality-check
                and export the model into `models/` and `exports/`. It uses your existing OpenCode login/subscription
                and never stores API keys.

                ## CLI

                ```bash
                modelcreator ai "a steampunk treasure chest with brass fittings" --workspace .
                modelcreator list --workspace .
                modelcreator build models/starter.model.json
                modelcreator export models/starter.model.json
                ```

                ## Files

                - `models/` - recipe JSON source files.
                - `exports/<slug>/` - `<slug>.obj`, `<slug>.mtl`, `<slug>.jbmodel.json`, `<slug>.jbs`.
                """.formatted(name, command);
    }
}
