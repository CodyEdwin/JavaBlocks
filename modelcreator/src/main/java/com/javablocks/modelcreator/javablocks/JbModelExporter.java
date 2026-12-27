package com.javablocks.modelcreator.javablocks;

import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.JsonWriter;
import com.javablocks.modelcreator.format.MaterialPresets;
import com.javablocks.modelcreator.format.MaterialSpec;
import com.javablocks.modelcreator.format.ModelRecipe;
import com.javablocks.modelcreator.format.Rgb;
import com.javablocks.modelcreator.mesh.MeshGroup;
import com.javablocks.modelcreator.mesh.ModelMesh;

/**
 * Writes the {@code .jbmodel.json} format: a self-contained JavaBlocks-consumable descriptor with
 * per-material interleaved vertex arrays (position3, normal3, uv2) matching
 * {@code MeshData.of(float[])} input and PBR material values matching {@code PbrMaterial}.
 */
public final class JbModelExporter {
    public static final String FORMAT = "javablocks-model";
    public static final int VERSION = 1;

    private JbModelExporter() {
    }

    public static String export(ModelRecipe recipe, ModelMesh mesh, String baseName) {
        return toJsonValue(recipe, mesh, baseName).prettyPrint(JsonWriter.OutputType.json, 120).replace("\t", "  ");
    }

    public static JsonValue toJsonValue(ModelRecipe recipe, ModelMesh mesh, String baseName) {
        JsonValue root = new JsonValue(JsonValue.ValueType.object);
        root.addChild("format", new JsonValue(FORMAT));
        root.addChild("version", new JsonValue(VERSION));
        root.addChild("name", new JsonValue(recipe.name()));
        root.addChild("slug", new JsonValue(baseName));
        root.addChild("description", new JsonValue(recipe.description()));
        root.addChild("generator", new JsonValue("ModelCreator"));
        root.addChild("units", new JsonValue("meters"));
        root.addChild("upAxis", new JsonValue("Y"));

        JsonValue bounds = new JsonValue(JsonValue.ValueType.object);
        bounds.addChild("min", floatArray(mesh.boundsMin()));
        bounds.addChild("max", floatArray(mesh.boundsMax()));
        root.addChild("bounds", bounds);

        JsonValue stats = new JsonValue(JsonValue.ValueType.object);
        stats.addChild("parts", new JsonValue(mesh.partCount()));
        stats.addChild("materials", new JsonValue(mesh.materialCount()));
        stats.addChild("vertices", new JsonValue(mesh.vertexCount()));
        stats.addChild("triangles", new JsonValue(mesh.triangleCount()));
        root.addChild("stats", stats);

        JsonValue mats = new JsonValue(JsonValue.ValueType.object);
        for (MeshGroup group : mesh.groups()) {
            String name = group.material();
            MaterialSpec m = MaterialPresets.resolve(name, recipe.materials());
            JsonValue mat = new JsonValue(JsonValue.ValueType.object);
            mat.addChild("name", new JsonValue(name));
            if (MaterialPresets.contains(name)) mat.addChild("preset", new JsonValue(name));
            mat.addChild("baseColor", colorArray(m.baseColor()));
            mat.addChild("metallic", number(m.metallic()));
            mat.addChild("roughness", number(m.roughness()));
            mat.addChild("emissive", colorArray(m.emissive()));
            mat.addChild("emissiveIntensity", number(m.emissiveIntensity()));
            mat.addChild("opacity", number(m.opacity()));
            mat.addChild("reflectance", number(m.reflectance()));
            mat.addChild("clearcoat", number(m.clearcoat()));
            mat.addChild("transmission", number(m.transmission()));
            mat.addChild("transparent", new JsonValue(m.isTransparent()));
            mats.addChild(name, mat);
        }
        root.addChild("materials", mats);

        JsonValue meshObj = new JsonValue(JsonValue.ValueType.object);
        meshObj.addChild("interleaved", new JsonValue(true));
        meshObj.addChild("floatsPerVertex", new JsonValue(8));
        JsonValue layout = new JsonValue(JsonValue.ValueType.array);
        layout.addChild(new JsonValue("position3"));
        layout.addChild(new JsonValue("normal3"));
        layout.addChild(new JsonValue("uv2"));
        meshObj.addChild("vertexLayout", layout);
        JsonValue groups = new JsonValue(JsonValue.ValueType.array);
        for (MeshGroup group : mesh.groups()) {
            JsonValue g = new JsonValue(JsonValue.ValueType.object);
            g.addChild("material", new JsonValue(group.material()));
            g.addChild("meshId", new JsonValue(baseName + "__" + group.material()));
            g.addChild("vertexCount", new JsonValue(group.vertexCount()));
            g.addChild("triangleCount", new JsonValue(group.triangleCount()));
            g.addChild("vertices", floatArray(group.verticesUnsafe()));
            groups.addChild(g);
        }
        meshObj.addChild("groups", groups);
        root.addChild("mesh", meshObj);

        root.addChild("obj", new JsonValue(baseName + ".obj"));
        root.addChild("mtl", new JsonValue(baseName + ".mtl"));
        root.addChild("scene", new JsonValue(baseName + ".jbs"));
        return root;
    }

    private static JsonValue colorArray(Rgb color) {
        return floatArray(new float[]{color.r(), color.g(), color.b()});
    }

    private static JsonValue floatArray(float[] values) {
        // Build the linked child list directly: JsonValue.addChild walks to the tail each call, which is
        // quadratic for large vertex arrays (100k+ floats per model).
        JsonValue array = new JsonValue(JsonValue.ValueType.array);
        JsonValue previous = null;
        for (float value : values) {
            JsonValue child = number(value);
            child.parent = array;
            if (previous == null) array.child = child;
            else {
                previous.next = child;
                child.prev = previous;
            }
            previous = child;
            array.size++;
        }
        return array;
    }

    private static JsonValue number(float value) {
        return new JsonValue(Math.round(value * 1_000_000d) / 1_000_000d);
    }
}
