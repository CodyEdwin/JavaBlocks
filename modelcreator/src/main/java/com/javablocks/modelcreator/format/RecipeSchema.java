package com.javablocks.modelcreator.format;

/** JSON schema plus human/AI-facing documentation for the recipe DSL. */
public final class RecipeSchema {
    private RecipeSchema() {
    }

    /** JSON Schema (draft 2020-12) describing a {@code .model.json} recipe. */
    public static String jsonSchema() {
        return """
                {
                  "$schema": "https://json-schema.org/draft/2020-12/schema",
                  "$id": "https://javablocks.dev/schemas/modelcreator-recipe-1.json",
                  "title": "ModelCreator Recipe",
                  "description": "Declarative procedural 3D model recipe compiled by ModelCreator and exported for JavaBlocks.",
                  "type": "object",
                  "required": ["format", "version", "name", "parts"],
                  "properties": {
                    "format": { "const": "modelcreator-recipe" },
                    "version": { "const": 1 },
                    "name": { "type": "string", "minLength": 1, "maxLength": 120 },
                    "description": { "type": "string", "maxLength": 4000 },
                    "materials": {
                      "type": "object",
                      "additionalProperties": { "$ref": "#/$defs/material" }
                    },
                    "parts": {
                      "type": "array",
                      "minItems": 1,
                      "maxItems": 200,
                      "items": { "$ref": "#/$defs/part" }
                    }
                  },
                  "additionalProperties": false,
                  "$defs": {
                    "color": {
                      "oneOf": [
                        { "type": "string", "pattern": "^#?([0-9a-fA-F]{3}|[0-9a-fA-F]{6})$" },
                        {
                          "type": "array",
                          "items": { "type": "number", "minimum": 0, "maximum": 1 },
                          "minItems": 3,
                          "maxItems": 3
                        }
                      ]
                    },
                    "material": {
                      "type": "object",
                      "properties": {
                        "preset": { "type": "string", "enum": ["default", "gold", "brushed_steel", "glass", "neon_cyan", "neon_magenta", "neon_gold", "cobalt_plastic", "rubber_dark", "concrete", "plaza", "patina", "ruby"] },
                        "baseColor": { "$ref": "#/$defs/color" },
                        "color": { "$ref": "#/$defs/color", "description": "Alias for baseColor." },
                        "metallic": { "type": "number", "minimum": 0, "maximum": 1 },
                        "roughness": { "type": "number", "minimum": 0, "maximum": 1 },
                        "emissive": { "$ref": "#/$defs/color" },
                        "emissiveIntensity": { "type": "number", "minimum": 0 },
                        "opacity": { "type": "number", "minimum": 0, "maximum": 1 },
                        "reflectance": { "type": "number", "minimum": 0, "maximum": 1 },
                        "clearcoat": { "type": "number", "minimum": 0, "maximum": 1 },
                        "transmission": { "type": "number", "minimum": 0, "maximum": 1 }
                      },
                      "additionalProperties": false
                    },
                    "part": {
                      "type": "object",
                      "required": ["shape"],
                      "properties": {
                        "name": { "type": "string" },
                        "shape": { "type": "string", "enum": ["box", "sphere", "cylinder", "cone", "torus", "capsule", "plane", "extrude", "lathe"] },
                        "material": { "type": "string", "description": "Built-in preset name or key from materials." },
                        "position": { "type": "array", "items": { "type": "number" }, "minItems": 3, "maxItems": 3, "default": [0, 0, 0] },
                        "rotation": { "type": "array", "items": { "type": "number" }, "minItems": 3, "maxItems": 3, "description": "Euler XYZ degrees.", "default": [0, 0, 0] },
                        "scale": {
                          "oneOf": [
                            { "type": "number" },
                            { "type": "array", "items": { "type": "number" }, "minItems": 3, "maxItems": 3 }
                          ],
                          "default": [1, 1, 1]
                        },
                        "smooth": { "type": "boolean" },
                        "size": { "type": "array", "items": { "type": "number" }, "minItems": 2, "maxItems": 3, "description": "box: [width,height,depth]; plane: [width,depth]" },
                        "radius": { "type": "number", "description": "sphere/cone/capsule radius" },
                        "radiusTop": { "type": "number" },
                        "radiusBottom": { "type": "number" },
                        "height": { "type": "number", "description": "cylinder/cone height; capsule middle section height (total = height + 2*radius)" },
                        "depth": { "type": "number", "description": "extrude depth along Z" },
                        "stacks": { "type": "integer", "minimum": 2, "maximum": 256 },
                        "slices": { "type": "integer", "minimum": 3, "maximum": 512 },
                        "segments": { "type": "integer", "minimum": 3, "maximum": 512 },
                        "majorRadius": { "type": "number" },
                        "minorRadius": { "type": "number" },
                        "majorSegments": { "type": "integer", "minimum": 3, "maximum": 512 },
                        "minorSegments": { "type": "integer", "minimum": 3, "maximum": 256 },
                        "polygon": {
                          "type": "array",
                          "minItems": 3,
                          "maxItems": 128,
                          "items": { "type": "array", "items": { "type": "number" }, "minItems": 2, "maxItems": 2 },
                          "description": "Simple 2D polygon in XY for extrude; auto-oriented counter-clockwise."
                        },
                        "profile": {
                          "type": "array",
                          "minItems": 2,
                          "maxItems": 64,
                          "items": { "type": "array", "items": { "type": "number" }, "minItems": 2, "maxItems": 2 },
                          "description": "Lathe [radius,y] profile ordered bottom-to-top along the outer surface; revolved around Y."
                        }
                      },
                      "additionalProperties": false
                    }
                  }
                }
                """;
    }

    /** Concise reference embedded in AI prompts, skills and MCP schema tool output. */
    public static String documentation() {
        return """
                MODELCREATOR RECIPE FORMAT (format=modelcreator-recipe, version=1)
                Coordinate system: meters, Y-up, right-handed. Rotations are Euler XYZ degrees.

                Top-level JSON:
                {"format":"modelcreator-recipe","version":1,"name":"...","description":"...",
                 "materials":{...},"parts":[...]}

                SHAPES (all centered at their local origin unless noted):
                - box:       size [width,height,depth] (defaults 1,1,1). Flat-shaded hard-surface primitive.
                - sphere:    radius (0.5), stacks (16, 2..256), slices (24, 3..512). Smooth UV sphere.
                - cylinder:  radiusTop (0.5), radiusBottom (0.5), height (1), segments (24). Smooth sides, flat caps.
                - cone:      radius (0.5), height (1), segments (24). Smooth sides, flat base.
                - torus:     majorRadius (0.6), minorRadius (0.2), majorSegments (32), minorSegments (12). Ring in XZ around Y.
                - capsule:   radius (0.3), height (0.8 middle section), segments (16). Aligned along Y.
                - plane:     size [width,depth] (1,1). Flat +Y facing quad at y=0.
                - extrude:   polygon [[x,y],...] simple 2D polygon (3..128 pts), depth (0.2). Extruded along Z, centered on Z.
                - lathe:     profile [[radius,y],...] (2..64 pts, bottom-to-top outer surface), segments (24). Revolved around Y.

                PART fields: name (optional), shape, shape params, position [x,y,z] default [0,0,0],
                rotation [rx,ry,rz] Euler degrees default [0,0,0], scale number or [sx,sy,sz] default [1,1,1],
                material (default "default"), smooth (optional boolean).
                Note: "size" is [w,h,d] for box and [w,d] for plane. Capsule total height = height + 2*radius.

                MATERIALS: parts reference either a built-in preset or a key in top-level "materials".
                Built-in presets: default, gold, brushed_steel, glass, neon_cyan, neon_magenta, neon_gold,
                cobalt_plastic, rubber_dark, concrete, plaza, patina, ruby.
                Custom material object fields (all optional): preset (base preset to start from),
                baseColor or color (hex "#rrggbb" or [r,g,b]), metallic, roughness, emissive,
                emissiveIntensity, opacity, reflectance, clearcoat, transmission.
                Example custom material: {"preset":"brushed_steel","baseColor":"#d8e6ff","roughness":0.28,
                "emissive":"#2a7fff","emissiveIntensity":2.5}

                LIMITS: 1..200 parts, <=300000 estimated triangles, segments<=512, polygon<=128 points, profile<=64 points.
                Extrude polygons must be simple (no duplicate consecutive points, no self-intersections, non-zero area).
                Unknown fields are ignored on input but keep recipes clean and use only documented fields.

                AAA QUALITY BAR:
                Build layered, game-ready hero assets, not single-primitive placeholders.
                - Strong readable silhouette from all angles; deliberate proportions and grounded base.
                - 20-80+ parts for hero props/characters/vehicles; use nested sub-assemblies and mirrored detail.
                - Break large surfaces with panels, trims, collars, greebles, bolts, vents, insets, layered armor.
                - Use extrude for custom silhouettes (blades, shields, wings, fins, badges) and lathe for turned
                  shapes (vases, barrels, bottles, lamps, columns, engine nozzles).
                - Material story: 2-5 coordinated materials with clear metallic/roughness contrast, an accent
                  color, and restrained emissive accents. Avoid every part being the same material.
                - Bevel-like edge treatment via thin trim boxes/tori; keep hard-surface parts crisp (smooth=false).
                - Respect the 300k triangle budget; spend segments on silhouette-critical curved surfaces and keep
                  small greebles efficient (8-16 segments).
                - Symmetry: mirror left/right and front/back details unless asymmetry is part of the design.
                - Everything must sit on or above y=0 with its base at y=0 unless the prompt says otherwise,
                  centered around x=0,z=0, facing +Z.

                EXAMPLE (minimal silhouette):
                """ + ModelRecipeJson.writePretty(StarterRecipes.starter("Example Beacon"));
    }
}
