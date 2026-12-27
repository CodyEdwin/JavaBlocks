package com.javablocks.modelcreator.javablocks;

import java.util.HashSet;
import java.util.Set;

import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.JsonWriter;
import com.javablocks.modelcreator.format.ModelRecipe;
import com.javablocks.modelcreator.format.Part;
import com.javablocks.modelcreator.format.Shape;
import com.javablocks.modelcreator.format.Vec3;

/**
 * Builds a JavaBlocks {@code .jbs} preview scene using only built-in primitive mesh ids
 * (cube/sphere/cylinder/cone/plane). Shapes without an equivalent built-in primitive are skipped
 * and counted; full geometry is always available in the sibling OBJ and .jbmodel files.
 */
public final class JbSceneExporter {
    private JbSceneExporter() {
    }

    public record SceneExport(String json, int includedParts, int skippedParts) {
    }

    public static SceneExport export(ModelRecipe recipe, String baseName) {
        JsonValue root = new JsonValue(JsonValue.ValueType.object);
        root.addChild("format", new JsonValue("javablocks-scene"));
        root.addChild("version", new JsonValue(1));
        root.addChild("type", new JsonValue("Node"));
        root.addChild("name", new JsonValue(recipe.name()));
        root.addChild("visible", new JsonValue(true));
        root.addChild("processMode", new JsonValue("INHERIT"));
        root.addChild("processing", new JsonValue(true));
        root.addChild("physicsProcessing", new JsonValue(true));
        root.addChild("position", array(0f, 0f, 0f));
        root.addChild("rotation", array(0f, 0f, 0f, 1f));
        root.addChild("scale", array(1f, 1f, 1f));
        root.addChild("groups", new JsonValue(JsonValue.ValueType.array));
        JsonValue props = new JsonValue(JsonValue.ValueType.object);
        props.addChild("modelCreatorSlug", new JsonValue(baseName));
        props.addChild("modelCreatorSource", new JsonValue(baseName + ".jbmodel.json"));
        root.addChild("properties", props);
        JsonValue children = new JsonValue(JsonValue.ValueType.array);
        root.addChild("children", children);

        Set<String> usedNames = new HashSet<>();
        int included = 0;
        int skipped = 0;
        for (int i = 0; i < recipe.parts().size(); i++) {
            Part part = recipe.parts().get(i);
            NativePrimitive primitive = map(part.shape());
            if (primitive == null) {
                skipped++;
                continue;
            }
            JsonValue node = new JsonValue(JsonValue.ValueType.object);
            node.addChild("type", new JsonValue("Node"));
            node.addChild("name", new JsonValue(uniqueName(part, i, usedNames)));
            node.addChild("visible", new JsonValue(true));
            node.addChild("processMode", new JsonValue("INHERIT"));
            node.addChild("processing", new JsonValue(true));
            node.addChild("physicsProcessing", new JsonValue(true));
            node.addChild("position", array(part.position().x(), part.position().y(), part.position().z()));
            float[] q = Quaternions.fromEulerDegreesXYZ(part.rotation().x(), part.rotation().y(), part.rotation().z());
            node.addChild("rotation", array(q[0], q[1], q[2], q[3]));
            node.addChild("scale", array(part.scale().x() * primitive.scaleX(), part.scale().y() * primitive.scaleY(),
                    part.scale().z() * primitive.scaleZ()));
            node.addChild("groups", new JsonValue(JsonValue.ValueType.array));
            JsonValue nodeProps = new JsonValue(JsonValue.ValueType.object);
            nodeProps.addChild("mesh", new JsonValue(primitive.meshId()));
            nodeProps.addChild("material", new JsonValue(part.material()));
            node.addChild("properties", nodeProps);
            node.addChild("children", new JsonValue(JsonValue.ValueType.array));
            children.addChild(node);
            included++;
        }
        return new SceneExport(root.prettyPrint(JsonWriter.OutputType.json, 120), included, skipped);
    }

    private record NativePrimitive(String meshId, float scaleX, float scaleY, float scaleZ) {
    }

    private static NativePrimitive map(Shape shape) {
        return switch (shape) {
            case Shape.Box box -> new NativePrimitive("cube", box.width(), box.height(), box.depth());
            case Shape.Sphere sphere -> new NativePrimitive("sphere", sphere.radius() * 2f, sphere.radius() * 2f, sphere.radius() * 2f);
            case Shape.Cylinder cylinder -> {
                float diameter = cylinder.radiusTop() + cylinder.radiusBottom();
                yield new NativePrimitive("cylinder", diameter, cylinder.height(), diameter);
            }
            case Shape.Cone cone -> new NativePrimitive("cone", cone.radius() * 2f, cone.height(), cone.radius() * 2f);
            case Shape.Plane plane -> new NativePrimitive("plane", plane.width(), 1f, plane.depth());
            case Shape.Torus ignored -> null;
            case Shape.Capsule ignored -> null;
            case Shape.Extrude ignored -> null;
            case Shape.Lathe ignored -> null;
        };
    }

    private static String uniqueName(Part part, int index, Set<String> used) {
        String base = part.name().isBlank() ? capitalize(part.shape().type()) + "_" + (index + 1) : part.name();
        String candidate = base;
        int suffix = 2;
        while (!used.add(candidate)) candidate = base + "_" + suffix++;
        return candidate;
    }

    private static String capitalize(String s) {
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private static JsonValue array(float... values) {
        JsonValue array = new JsonValue(JsonValue.ValueType.array);
        for (float value : values) array.addChild(new JsonValue(round(value)));
        return array;
    }

    private static double round(float value) {
        return Math.round(value * 1_000_000d) / 1_000_000d;
    }
}
