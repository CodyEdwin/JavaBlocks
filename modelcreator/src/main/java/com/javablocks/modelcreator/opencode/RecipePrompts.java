package com.javablocks.modelcreator.opencode;

import com.javablocks.modelcreator.format.RecipeSchema;

/** Prompt builders that drive OpenCode toward detailed, AAA-style procedural model recipes. */
public final class RecipePrompts {
    private RecipePrompts() {
    }

    private static final String AAA_MANDATE = """
            AAA QUALITY MANDATE (highest priority):
            The result must look like a deliberate, high-budget game asset, never a single-primitive placeholder.
            - Design a strong, readable silhouette from front, side, back and 3/4 views.
            - Use layered sub-assemblies: primary form, secondary structures, trims/panels/collars, and small greebles.
            - Hero props/characters/vehicles should usually use 24-60 well-chosen parts (minimum 12 for any non-trivial request; do not exceed 80 parts unless the user explicitly asks for extreme complexity).
            - Work efficiently: keep your internal planning concise (a few sentences), pick the part list and materials, then write the complete recipe JSON in one file write. Do not keep re-planning or inspect other files.
            - Break up every large surface with panel lines (thin boxes), bands/collars (tori/cylinders), rivets/bolts
              (small low-segment cylinders/spheres), vents/slats (repeated thin boxes), insets, and layered armor plates.
            - Use mirrored/paired details left-right and front-back for manufactured objects unless asymmetry is the design.
            - Use extrude for custom silhouettes (blades, shields, wings, fins, badges, letters) and lathe for turned
              forms (vases, barrels, lamps, columns, engine nozzles, bottles). Prefer these over plain boxes when the
              silhouette matters.
            - Material story: 3-5 coordinated materials with clear metallic/roughness contrast, a primary body material,
              a secondary trim metal/plastic, and a restrained accent or emissive material on focal points.
              Define custom PBR materials when needed (baseColor, metallic, roughness, emissive, emissiveIntensity,
              opacity, clearcoat, transmission). Avoid assigning the same material to every part.
            - Use smooth shading on curved surfaces; keep hard-surface armor/panels crisp (smooth=false).
            - Spend segments on silhouette-critical curves (sphere/cylinder/torus 24-48 segments, lathe 24-40);
              keep tiny greebles efficient (8-16 segments). Stay under 300k triangles total.
            - Ground the model: lowest geometry sits around y=0, centered near x=0,z=0, facing +Z, unless the user
              explicitly asks for something floating/wall-mounted.
            - No UV overlap concerns for procedural colors, but keep UVs valid (generated automatically by shapes).
            """;

    public static String draftPrompt(String userRequest, String existingRecipeJson, String targetPath) {
        String request = userRequest == null ? "" : userRequest.trim();
        StringBuilder sb = new StringBuilder();
        sb.append("""
                You are the lead AAA 3D model artist and technical artist for the JavaBlocks game engine, working
                inside the ModelCreator tool. Create a complete, game-ready, high-detail 3D model from the user's
                request using ONLY the ModelCreator recipe JSON DSL documented below.

                STRICT OPERATING RULES (obey first):
                - Everything you need is in this prompt. Do NOT inspect, read, list, or search any other files or
                  repositories, do NOT read ModelCreator or JavaBlocks source code, do NOT run shell commands,
                  and do NOT call tools other than writing the one recipe file below.
                - Your only tool action is writing the COMPLETE recipe JSON to the target path given below.
                  Then immediately reply with a short 2-4 sentence summary. Do not explore the filesystem.

                """).append(AAA_MANDATE).append("""

                WORKFLOW:
                1. Briefly analyze the request: what is the object, its function, proportions, signature silhouette details,
                   materials, and color story?
                2. Plan the layered parts (aim for 24-60 parts, max 80 unless asked for extreme complexity) so the silhouette
                   reads clearly from every angle. Build symmetric sides as separate mirrored parts; add trim, bolts,
                   panels, joints and greebles.
                3. Choose 3-5 materials (presets and/or custom definitions) and assign them intentionally.
                4. Check triangle/part limits and grounding, then write the complete JSON immediately. Every part must
                   use only documented fields and valid positive dimensions.

                DELIVERABLE:
                - Write the COMPLETE recipe as valid JSON (no comments, no markdown fences in the file) to:
                  %s
                - Use your file write tool to save that exact path inside this workspace. Do not modify other files.
                - Then reply with a short summary of the design and its materials. You may also include the JSON
                  in a ```json code fence in your reply so ModelCreator can recover it if needed.
                - The recipe automatically previews in ModelCreator and exports to OBJ, .jbmodel.json and .jbs.

                DSL REFERENCE AND EXAMPLE:
                %s
                """.formatted(targetPath, RecipeSchema.documentation()));
        if (existingRecipeJson != null && !existingRecipeJson.isBlank()) {
            sb.append("""

                    CURRENT RECIPE (improve/edit this if the request changes or refines it; keep the name unless the
                    request asks for a new model; preserve what already works and raise detail/quality):
                    %s
                    """.formatted(existingRecipeJson));
        }
        sb.append("""

                USER REQUEST:
                %s
                """.formatted(request));
        return sb.toString();
    }

    public static String refinePrompt(String userRequest, String recipeJson, String qualityReportText, String targetPath) {
        String request = userRequest == null ? "" : userRequest.trim();
        return """
                You are the AAA art director reviewing a procedural 3D model recipe before it is exported for the
                JavaBlocks game engine. Elevate the model to be as close to AAA game quality as possible while
                keeping the user's concept and intent intact.

                STRICT OPERATING RULES (obey first):
                - Everything you need is in this prompt. Do NOT inspect, read, list, or search other files or
                  repositories, do NOT read ModelCreator or JavaBlocks source code, do NOT run shell commands.
                - Your only tool action is overwriting the target recipe path below with the complete improved
                  recipe JSON. Then reply immediately with a short summary of what you improved.

                %s

                USER'S ORIGINAL REQUEST:
                %s

                AUTOMATED QUALITY REPORT ON THE CURRENT DRAFT:
                %s

                CURRENT DRAFT RECIPE:
                %s

                YOUR REVIEW TASK:
                1. Identify the weakest visual areas: silhouette, proportions, layering, surface breakup, material
                   contrast, focal emissive accents, grounding, symmetry, and shape choice.
                2. Improve the recipe substantially: add missing sub-assemblies and trim; layer panels and greebles;
                   refine tapered/lathed/extruded shapes; mirror paired details; add small bolts/vents/insets;
                   introduce or tune 3-5 PBR materials and a restrained emissive focal accent; fix every warning
                   in the quality report if possible.
                3. Keep the same model concept and name. Stay strictly within the DSL, limits (<=200 parts,
                   <=300000 triangles), valid simple extrude polygons, valid lathe profiles, and grounded near y=0.
                4. Do NOT just describe changes: produce the full improved recipe.

                DELIVERABLE:
                - Overwrite %s with the complete improved recipe JSON (valid JSON, no comments/fences in the file).
                - Do not modify other files.
                - Reply with a short summary of what you improved.

                DSL REFERENCE AND EXAMPLE:
                %s
                """.formatted(AAA_MANDATE, request, qualityReportText == null ? "(no report)" : qualityReportText,
                recipeJson, targetPath, RecipeSchema.documentation());
    }
}
