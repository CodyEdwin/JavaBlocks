package com.javablocks.modelcreator.format;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;

class ModelRecipeFormatTest {
    @Test
    void schemaIsValidJsonAndDocumentsEveryShape() {
        String schema = RecipeSchema.jsonSchema();
        JsonValue parsed = new JsonReader().parse(schema);
        assertNotNull(parsed);
        assertTrue(parsed.isObject());
        assertEquals("ModelCreator Recipe", parsed.getString("title"));
        String docs = RecipeSchema.documentation();
        for (String shape : List.of("box", "sphere", "cylinder", "cone", "torus", "capsule", "plane", "extrude", "lathe")) {
            assertTrue(schema.contains("\"" + shape + "\""), shape);
            assertTrue(docs.contains("- " + shape + ":"), shape);
        }
        assertTrue(docs.contains("AAA QUALITY BAR"));
    }

    @Test
    void starterAndShowcaseRecipesValidateAndRoundTripCanonically() {
        for (ModelRecipe recipe : List.of(StarterRecipes.starter("Beacon"), StarterRecipes.showcase("Showcase"))) {
            assertTrue(RecipeValidator.validate(recipe).isEmpty(), () -> RecipeValidator.validate(recipe).toString());
            String pretty = ModelRecipeJson.writePretty(recipe);
            ModelRecipe parsed = ModelRecipeJson.parse(pretty);
            assertEquals(recipe.name(), parsed.name());
            assertEquals(recipe.parts().size(), parsed.parts().size());
            assertEquals(recipe.materials().keySet(), parsed.materials().keySet());
            assertEquals(ModelRecipeJson.writeCompact(recipe), ModelRecipeJson.writeCompact(parsed));
            assertTrue(pretty.contains("\"format\": \"modelcreator-recipe\"") || pretty.contains("\"format\":\"modelcreator-recipe\""));
            assertTrue(RecipeValidator.validate(parsed).isEmpty());
        }
    }

    @Test
    void everyShapeSerializesAndParses() {
        List<Part> parts = List.of(
                new Part("b", new Shape.Box(1.5f, 2f, 3f), new Vec3(1, 2, 3), new Vec3(10, 20, 30), new Vec3(1, 1, 1), "gold", false),
                new Part("s", new Shape.Sphere(0.75f, 12, 18), Vec3.ZERO, Vec3.ZERO, Vec3.ONE, "glass", null),
                new Part("c", new Shape.Cylinder(0.2f, 0.4f, 1.2f, 20), Vec3.ZERO, Vec3.ZERO, new Vec3(2, 2, 2), "brushed_steel", true),
                new Part("k", new Shape.Cone(0.4f, 0.9f, 18), Vec3.ZERO, Vec3.ZERO, Vec3.ONE, "ruby", null),
                new Part("t", new Shape.Torus(0.6f, 0.15f, 28, 10), Vec3.ZERO, Vec3.ZERO, Vec3.ONE, "neon_cyan", null),
                new Part("p", new Shape.Capsule(0.25f, 0.8f, 16), Vec3.ZERO, Vec3.ZERO, Vec3.ONE, "cobalt_plastic", null),
                new Part("f", new Shape.Plane(4f, 5f), Vec3.ZERO, Vec3.ZERO, Vec3.ONE, "concrete", null),
                new Part("e", new Shape.Extrude(List.of(new Vec2(-1, 0), new Vec2(1, 0), new Vec2(0.5f, 1), new Vec2(0, 1.5f), new Vec2(-0.5f, 1)), 0.3f),
                        Vec3.ZERO, Vec3.ZERO, Vec3.ONE, "patina", false),
                new Part("l", new Shape.Lathe(List.of(new Vec2(0, 0), new Vec2(0.4f, 0), new Vec2(0.2f, 1), new Vec2(0, 1.1f)), 20),
                        Vec3.ZERO, Vec3.ZERO, Vec3.ONE, "neon_gold", null)
        );
        Map<String, MaterialSpec> mats = new LinkedHashMap<>();
        mats.put("custom", new MaterialSpec(new Rgb(0.1f, 0.2f, 0.3f), 0.25f, 0.35f, new Rgb(1f, 0.5f, 0f), 2.5f, 0.8f, 0.65f, 0.4f, 0.1f));
        ModelRecipe recipe = new ModelRecipe("All Shapes", "covers every shape", mats, parts);
        assertTrue(RecipeValidator.validate(recipe).isEmpty(), () -> RecipeValidator.validate(recipe).toString());
        ModelRecipe parsed = ModelRecipeJson.parse(ModelRecipeJson.writePretty(recipe));
        assertEquals(recipe.parts().size(), parsed.parts().size());
        assertEquals(ModelRecipeJson.writeCompact(recipe), ModelRecipeJson.writeCompact(parsed));
    }

    @Test
    void materialOverridesResolveFromPresetAndHexColors() {
        String json = """
                {
                  "format": "modelcreator-recipe",
                  "version": 1,
                  "name": "Material Test",
                  "materials": {
                    "steel": {
                      "preset": "brushed_steel",
                      "baseColor": "#ff0000",
                      "metallic": 0.5,
                      "alpha": 0.25,
                      "emissive": "#00ff00",
                      "emissiveIntensity": 2.0
                    },
                    "gold": { "roughness": 0.5 }
                  },
                  "parts": [
                    { "shape": "box", "material": "steel", "scale": 2 },
                    { "shape": "sphere", "material": "gold" }
                  ]
                }
                """;
        ModelRecipe recipe = ModelRecipeJson.parse(json);
        MaterialSpec steel = recipe.materials().get("steel");
        assertEquals(1f, steel.baseColor().r(), 1e-6f);
        assertEquals(0f, steel.baseColor().g(), 1e-6f);
        assertEquals(0.5f, steel.metallic(), 1e-6f);
        assertEquals(0.36f, steel.roughness(), 1e-6f);
        assertEquals(0.25f, steel.opacity(), 1e-6f);
        assertEquals(1f, steel.emissive().g(), 1e-6f);
        assertEquals(2.0f, steel.emissiveIntensity(), 1e-6f);
        MaterialSpec goldOverride = recipe.materials().get("gold");
        assertEquals(0.5f, goldOverride.roughness(), 1e-6f);
        assertEquals(1f, goldOverride.metallic(), 1e-6f);
        assertEquals(new Vec3(2f, 2f, 2f), recipe.parts().get(0).scale());
        assertTrue(RecipeValidator.validate(recipe).isEmpty());
        assertEquals("#ff0000", steel.baseColor().toHex());
        assertEquals(1f, Rgb.parseHex("#f80").r(), 1e-6f);
        assertEquals(0x88 / 255f, Rgb.parseHex("#f80").g(), 1e-6f);
        assertEquals(0f, Rgb.parseHex("#f80").b(), 1e-6f);
    }

    @Test
    void parserReportsReadableErrors() {
        assertThrows(RecipeException.class, () -> ModelRecipeJson.parse(""));
        assertThrows(RecipeException.class, () -> ModelRecipeJson.parse("[]"));
        assertThrows(RecipeException.class, () -> ModelRecipeJson.parse("{not json"));
        assertThrows(RecipeException.class, () -> ModelRecipeJson.parse("""
                {"format":"other","version":1,"name":"X","parts":[{"shape":"box"}]}
                """));
        assertThrows(RecipeException.class, () -> ModelRecipeJson.parse("""
                {"format":"modelcreator-recipe","version":2,"name":"X","parts":[{"shape":"box"}]}
                """));
        RecipeException missingName = assertThrows(RecipeException.class, () -> ModelRecipeJson.parse("""
                {"format":"modelcreator-recipe","version":1,"parts":[{"shape":"box"}]}
                """));
        assertTrue(missingName.getMessage().contains("name"));
        RecipeException badShape = assertThrows(RecipeException.class, () -> ModelRecipeJson.parse("""
                {"format":"modelcreator-recipe","version":1,"name":"X","parts":[{"shape":"dodecahedron"}]}
                """));
        assertTrue(badShape.getMessage().contains("unsupported shape"));
        RecipeException badRadius = assertThrows(RecipeException.class, () -> ModelRecipeJson.parse("""
                {"format":"modelcreator-recipe","version":1,"name":"X","parts":[{"shape":"sphere","radius":-1}]}
                """));
        assertTrue(badRadius.getMessage().contains("radius"));
        assertThrows(RecipeException.class, () -> ModelRecipeJson.parse("""
                {"format":"modelcreator-recipe","version":1,"name":"X","parts":[{"shape":"box","size":[1,2]}]}
                """));
        assertThrows(RecipeException.class, () -> ModelRecipeJson.parse("""
                {"format":"modelcreator-recipe","version":1,"name":"X","parts":[{"shape":"box","position":[1,2,"x"]}]}
                """));
        assertThrows(RecipeException.class, () -> ModelRecipeJson.parse("""
                {"format":"modelcreator-recipe","version":1,"name":"X","parts":[{"shape":"sphere","stacks":1}]}
                """));
        assertThrows(RecipeException.class, () -> ModelRecipeJson.parse("""
                {"format":"modelcreator-recipe","version":1,"name":"X","parts":[{"shape":"box","smooth":"yes"}]}
                """));
        assertThrows(RecipeException.class, () -> ModelRecipeJson.parse("""
                {"format":"modelcreator-recipe","version":1,"name":"X","materials":{"m":{"preset":"unknown"}},
                 "parts":[{"shape":"box","material":"m"}]}
                """));
        RecipeException badMaterial = assertThrows(RecipeException.class, () -> ModelRecipeJson.parse("""
                {"format":"modelcreator-recipe","version":1,"name":"X","materials":{"m":{"metallic":2.0}},
                 "parts":[{"shape":"box","material":"m"}]}
                """));
        assertTrue(badMaterial.getMessage().contains("materials.m"));
        assertTrue(badMaterial.getMessage().contains("metallic"));
    }

    @Test
    void validatorFindsSemanticProblems() {
        ModelRecipe ok = new ModelRecipe("X", "", Map.of(), List.of(Part.of("b", new Shape.Box(1, 1, 1), "gold")));
        assertTrue(RecipeValidator.validate(ok).isEmpty());

        ModelRecipe unknownMaterial = new ModelRecipe("X", "", Map.of(), List.of(Part.of("b", new Shape.Box(1, 1, 1), "nope")));
        assertTrue(RecipeValidator.validate(unknownMaterial).stream().anyMatch(e -> e.contains("unknown material")));

        Shape.Extrude bowtie = new Shape.Extrude(List.of(new Vec2(0, 0), new Vec2(1, 1), new Vec2(1, 0), new Vec2(0, 1)), 0.2f);
        ModelRecipe selfIntersecting = new ModelRecipe("X", "", Map.of(), List.of(Part.of("e", bowtie, "gold")));
        assertTrue(RecipeValidator.validate(selfIntersecting).stream().anyMatch(e -> e.contains("self-intersecting")));

        Shape.Extrude degenerate = new Shape.Extrude(List.of(new Vec2(0, 0), new Vec2(1, 0), new Vec2(2, 0)), 0.2f);
        ModelRecipe collinear = new ModelRecipe("X", "", Map.of(), List.of(Part.of("e", degenerate, "gold")));
        assertTrue(RecipeValidator.validate(collinear).stream().anyMatch(e -> e.contains("zero area")));

        Shape.Extrude duplicate = new Shape.Extrude(List.of(new Vec2(0, 0), new Vec2(1, 0), new Vec2(1, 0), new Vec2(0, 1)), 0.2f);
        ModelRecipe dup = new ModelRecipe("X", "", Map.of(), List.of(Part.of("e", duplicate, "gold")));
        assertTrue(RecipeValidator.validate(dup).stream().anyMatch(e -> e.contains("duplicate")));

        Shape.Lathe negative = new Shape.Lathe(List.of(new Vec2(0, 0), new Vec2(-1, 0.5f), new Vec2(0, 1)), 16);
        ModelRecipe badProfile = new ModelRecipe("X", "", Map.of(), List.of(Part.of("l", negative, "gold")));
        assertTrue(RecipeValidator.validate(badProfile).stream().anyMatch(e -> e.contains("radius must be >= 0")));

        Shape.Lathe zero = new Shape.Lathe(List.of(new Vec2(0, 0), new Vec2(0, 1)), 16);
        ModelRecipe zeroProfile = new ModelRecipe("X", "", Map.of(), List.of(Part.of("l", zero, "gold")));
        assertTrue(RecipeValidator.validate(zeroProfile).stream().anyMatch(e -> e.contains("radius > 0")));

        List<Vec2> bigProfile = new java.util.ArrayList<>();
        for (int i = 0; i < 64; i++) bigProfile.add(new Vec2((i % 2 == 0) ? 0.2f : 0.4f, i * 0.1f));
        Shape.Lathe heavy = new Shape.Lathe(bigProfile, 512);
        ModelRecipe tooManyTriangles = new ModelRecipe("X", "", Map.of(),
                List.of(Part.of("l1", heavy, "gold"), Part.of("l2", heavy, "gold"), Part.of("l3", heavy, "gold"),
                        Part.of("l4", heavy, "gold"), Part.of("l5", heavy, "gold")));
        assertTrue(RecipeValidator.validate(tooManyTriangles).stream().anyMatch(e -> e.contains("exceeds limit")));

        ModelRecipe blankName = new ModelRecipe(" ", "", Map.of(), List.of(Part.of("b", new Shape.Box(1, 1, 1), "gold")));
        assertTrue(RecipeValidator.validate(blankName).stream().anyMatch(e -> e.contains("name")));

        ModelRecipe badColor = new ModelRecipe("X", "", Map.of("m", MaterialSpec.DEFAULT.withBaseColor(new Rgb(2, 0, 0))),
                List.of(Part.of("b", new Shape.Box(1, 1, 1), "m")));
        assertTrue(RecipeValidator.validate(badColor).stream().anyMatch(e -> e.contains("baseColor")));

        ModelRecipe tooManyParts = new ModelRecipe("X", "", Map.of(),
                java.util.stream.IntStream.range(0, 201).mapToObj(i -> Part.of("b" + i, new Shape.Box(1, 1, 1), "gold")).toList());
        assertTrue(RecipeValidator.validate(tooManyParts).stream().anyMatch(e -> e.contains("at most 200")));
        assertFalse(RecipeValidator.validate(StarterRecipes.starter("A")).size() > 0);
        RecipeException thrown = assertThrows(RecipeException.class, () -> RecipeValidator.requireValid(unknownMaterial));
        assertTrue(thrown.getMessage().contains("unknown material"));
    }

    @Test
    void presetListMatchesJavaBlocksMaterialLibrary() {
        for (String name : List.of("gold", "brushed_steel", "glass", "neon_cyan", "neon_magenta", "cobalt_plastic", "rubber_dark", "concrete", "plaza", "patina", "ruby", "neon_gold", "default")) {
            assertTrue(MaterialPresets.contains(name), name);
            assertTrue(MaterialPresets.find(name).isPresent());
        }
        assertThrows(IllegalArgumentException.class, () -> MaterialPresets.resolve("missing", Map.of()));
    }
}
