package com.javablocks.modelcreator.format;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.JsonWriter;

/** Canonical reader/writer for {@code .model.json} recipe files. No implicit defaults are hidden on write. */
public final class ModelRecipeJson {
    private ModelRecipeJson() {
    }

    public static String write(ModelRecipe recipe, boolean pretty) {
        JsonValue root = toJsonValue(recipe);
        if (pretty) return root.prettyPrint(JsonWriter.OutputType.json, 120).replace("\t", "  ");
        return root.toJson(JsonWriter.OutputType.json);
    }

    public static String writePretty(ModelRecipe recipe) {
        return write(recipe, true);
    }

    public static String writeCompact(ModelRecipe recipe) {
        return write(recipe, false);
    }

    public static ModelRecipe parse(String json) {
        if (json == null || json.isBlank()) throw new RecipeException("Recipe JSON is empty");
        JsonValue root;
        try {
            root = new JsonReader().parse(json);
        } catch (RuntimeException e) {
            throw new RecipeException("Invalid recipe JSON: " + e.getMessage(), e);
        }
        return fromJsonValue(root);
    }

    public static ModelRecipe fromJsonValue(JsonValue root) {
        if (root == null || !root.isObject()) throw new RecipeException("Recipe must be a JSON object");
        if (root.has("format")) {
            String format = optString(root, "format", "$");
            if (!ModelRecipe.FORMAT.equals(format)) {
                throw new RecipeException("Unsupported recipe format '" + format + "'; expected '" + ModelRecipe.FORMAT + "'");
            }
        }
        if (root.has("version")) {
            int version = optInt(root, "version", ModelRecipe.VERSION, "$");
            if (version != ModelRecipe.VERSION) {
                throw new RecipeException("Unsupported recipe version " + version + "; expected " + ModelRecipe.VERSION);
            }
        }
        String name = optString(root, "name", "$");
        if (name == null || name.isBlank()) throw new RecipeException("$.name is required and must be a non-empty string");
        String description = optString(root, "description", "$");
        Map<String, MaterialSpec> materials = new LinkedHashMap<>();
        JsonValue mats = root.get("materials");
        if (mats != null) {
            if (!mats.isObject()) throw new RecipeException("$.materials must be an object");
            for (JsonValue entry = mats.child; entry != null; entry = entry.next) {
                String path = "$.materials." + entry.name;
                if (!entry.isObject()) throw new RecipeException(path + " must be an object");
                try {
                    materials.put(entry.name, parseMaterial(entry, entry.name, path));
                } catch (IllegalArgumentException e) {
                    throw new RecipeException(path + ": " + e.getMessage(), e);
                }
            }
        }
        JsonValue partsValue = root.get("parts");
        if (partsValue == null) throw new RecipeException("$.parts is required");
        if (!partsValue.isArray()) throw new RecipeException("$.parts must be an array");
        List<Part> parts = new ArrayList<>();
        int index = 0;
        for (JsonValue partValue = partsValue.child; partValue != null; partValue = partValue.next, index++) {
            parts.add(parsePart(partValue, "$.parts[" + index + "]"));
        }
        return new ModelRecipe(name, description, materials, parts);
    }

    public static JsonValue toJsonValue(ModelRecipe recipe) {
        JsonValue root = new JsonValue(JsonValue.ValueType.object);
        root.addChild("format", new JsonValue(ModelRecipe.FORMAT));
        root.addChild("version", new JsonValue(ModelRecipe.VERSION));
        root.addChild("name", new JsonValue(recipe.name()));
        if (!recipe.description().isEmpty()) root.addChild("description", new JsonValue(recipe.description()));
        JsonValue mats = new JsonValue(JsonValue.ValueType.object);
        for (Map.Entry<String, MaterialSpec> entry : recipe.materials().entrySet()) {
            mats.addChild(entry.getKey(), materialToJson(entry.getValue()));
        }
        root.addChild("materials", mats);
        JsonValue parts = new JsonValue(JsonValue.ValueType.array);
        for (Part part : recipe.parts()) parts.addChild(partToJson(part));
        root.addChild("parts", parts);
        return root;
    }

    public static JsonValue materialToJson(MaterialSpec m) {
        JsonValue obj = new JsonValue(JsonValue.ValueType.object);
        obj.addChild("baseColor", colorToJson(m.baseColor()));
        num(obj, "metallic", m.metallic());
        num(obj, "roughness", m.roughness());
        if (m.emissiveIntensity() > 0f || !m.emissive().equals(Rgb.BLACK)) {
            obj.addChild("emissive", colorToJson(m.emissive()));
            num(obj, "emissiveIntensity", m.emissiveIntensity());
        }
        if (m.opacity() != 1f) num(obj, "opacity", m.opacity());
        if (m.reflectance() != 0.5f) num(obj, "reflectance", m.reflectance());
        if (m.clearcoat() != 0f) num(obj, "clearcoat", m.clearcoat());
        if (m.transmission() != 0f) num(obj, "transmission", m.transmission());
        return obj;
    }

    public static JsonValue partToJson(Part part) {
        JsonValue obj = new JsonValue(JsonValue.ValueType.object);
        if (!part.name().isEmpty()) obj.addChild("name", new JsonValue(part.name()));
        obj.addChild("shape", new JsonValue(part.shape().type()));
        addShapeParams(obj, part.shape());
        if (!part.position().equals(Vec3.ZERO)) obj.addChild("position", vec3ToJson(part.position()));
        if (!part.rotation().equals(Vec3.ZERO)) obj.addChild("rotation", vec3ToJson(part.rotation()));
        if (!part.scale().equals(Vec3.ONE)) obj.addChild("scale", vec3ToJson(part.scale()));
        obj.addChild("material", new JsonValue(part.material()));
        if (part.smooth() != null) obj.addChild("smooth", new JsonValue(part.smooth()));
        return obj;
    }

    private static void addShapeParams(JsonValue obj, Shape shape) {
        switch (shape) {
            case Shape.Box box -> obj.addChild("size", floatArray(box.width(), box.height(), box.depth()));
            case Shape.Sphere sphere -> {
                num(obj, "radius", sphere.radius());
                obj.addChild("stacks", new JsonValue(sphere.stacks()));
                obj.addChild("slices", new JsonValue(sphere.slices()));
            }
            case Shape.Cylinder cylinder -> {
                num(obj, "radiusTop", cylinder.radiusTop());
                num(obj, "radiusBottom", cylinder.radiusBottom());
                num(obj, "height", cylinder.height());
                obj.addChild("segments", new JsonValue(cylinder.segments()));
            }
            case Shape.Cone cone -> {
                num(obj, "radius", cone.radius());
                num(obj, "height", cone.height());
                obj.addChild("segments", new JsonValue(cone.segments()));
            }
            case Shape.Torus torus -> {
                num(obj, "majorRadius", torus.majorRadius());
                num(obj, "minorRadius", torus.minorRadius());
                obj.addChild("majorSegments", new JsonValue(torus.majorSegments()));
                obj.addChild("minorSegments", new JsonValue(torus.minorSegments()));
            }
            case Shape.Capsule capsule -> {
                num(obj, "radius", capsule.radius());
                num(obj, "height", capsule.height());
                obj.addChild("segments", new JsonValue(capsule.segments()));
            }
            case Shape.Plane plane -> obj.addChild("size", floatArray(plane.width(), plane.depth()));
            case Shape.Extrude extrude -> {
                JsonValue poly = new JsonValue(JsonValue.ValueType.array);
                for (Vec2 point : extrude.polygon()) poly.addChild(vec2ToJson(point));
                obj.addChild("polygon", poly);
                num(obj, "depth", extrude.depth());
            }
            case Shape.Lathe lathe -> {
                JsonValue profile = new JsonValue(JsonValue.ValueType.array);
                for (Vec2 point : lathe.profile()) profile.addChild(vec2ToJson(point));
                obj.addChild("profile", profile);
                obj.addChild("segments", new JsonValue(lathe.segments()));
            }
        }
    }

    private static MaterialSpec parseMaterial(JsonValue obj, String key, String path) {
        MaterialSpec spec;
        if (obj.has("preset")) {
            String preset = requireString(obj, "preset", path);
            spec = MaterialPresets.find(preset).orElseThrow(() -> new RecipeException(path + ".preset: unknown preset '" + preset + "'"));
        } else {
            spec = MaterialPresets.find(key).orElse(MaterialSpec.DEFAULT);
        }
        if (obj.has("baseColor")) spec = spec.withBaseColor(parseColor(obj.get("baseColor"), path + ".baseColor"));
        else if (obj.has("color")) spec = spec.withBaseColor(parseColor(obj.get("color"), path + ".color"));
        if (obj.has("metallic")) spec = spec.withMetallic(optFloat(obj, "metallic", spec.metallic(), path));
        if (obj.has("roughness")) spec = spec.withRoughness(optFloat(obj, "roughness", spec.roughness(), path));
        if (obj.has("emissive")) spec = spec.withEmissive(parseColor(obj.get("emissive"), path + ".emissive"), spec.emissiveIntensity());
        if (obj.has("emissiveIntensity")) spec = spec.withEmissive(spec.emissive(), optFloat(obj, "emissiveIntensity", spec.emissiveIntensity(), path));
        if (obj.has("opacity")) spec = spec.withOpacity(optFloat(obj, "opacity", spec.opacity(), path));
        else if (obj.has("alpha")) spec = spec.withOpacity(optFloat(obj, "alpha", spec.opacity(), path));
        if (obj.has("reflectance")) spec = spec.withReflectance(optFloat(obj, "reflectance", spec.reflectance(), path));
        if (obj.has("clearcoat")) spec = spec.withClearcoat(optFloat(obj, "clearcoat", spec.clearcoat(), path));
        if (obj.has("transmission")) spec = spec.withTransmission(optFloat(obj, "transmission", spec.transmission(), path));
        return spec;
    }

    private static Part parsePart(JsonValue obj, String path) {
        if (obj == null || !obj.isObject()) throw new RecipeException(path + " must be an object");
        String name = optString(obj, "name", path);
        String shapeName = requireString(obj, "shape", path);
        Shape shape = parseShape(shapeName, obj, path);
        Vec3 position = parseVec3(obj.get("position"), path + ".position", Vec3.ZERO);
        Vec3 rotation = parseVec3(obj.get("rotation"), path + ".rotation", Vec3.ZERO);
        Vec3 scale = parseScale(obj.get("scale"), path + ".scale");
        String material = optString(obj, "material", path);
        if (material == null || material.isBlank()) material = "default";
        Boolean smooth = null;
        if (obj.has("smooth")) {
            JsonValue s = obj.get("smooth");
            if (!s.isBoolean()) throw new RecipeException(path + ".smooth must be a boolean");
            smooth = s.asBoolean();
        }
        try {
            return new Part(name == null ? "" : name, shape, position, rotation, scale, material, smooth);
        } catch (IllegalArgumentException e) {
            throw new RecipeException(path + ": " + e.getMessage(), e);
        }
    }

    private static Shape parseShape(String shapeName, JsonValue obj, String path) {
        String p = path + " (" + shapeName + ")";
        try {
            return switch (shapeName) {
                case "box" -> {
                    float[] size = optVec(obj, "size", 3, new float[]{1f, 1f, 1f}, p);
                    yield new Shape.Box(size[0], size[1], size[2]);
                }
                case "sphere" -> new Shape.Sphere(
                        optFloat(obj, "radius", 0.5f, p),
                        optInt(obj, "stacks", 16, p),
                        optInt(obj, "slices", 24, p));
                case "cylinder" -> new Shape.Cylinder(
                        optFloat(obj, "radiusTop", 0.5f, p),
                        optFloat(obj, "radiusBottom", 0.5f, p),
                        optFloat(obj, "height", 1f, p),
                        optInt(obj, "segments", 24, p));
                case "cone" -> new Shape.Cone(
                        optFloat(obj, "radius", 0.5f, p),
                        optFloat(obj, "height", 1f, p),
                        optInt(obj, "segments", 24, p));
                case "torus" -> new Shape.Torus(
                        optFloat(obj, "majorRadius", 0.6f, p),
                        optFloat(obj, "minorRadius", 0.2f, p),
                        optInt(obj, "majorSegments", 32, p),
                        optInt(obj, "minorSegments", 12, p));
                case "capsule" -> new Shape.Capsule(
                        optFloat(obj, "radius", 0.3f, p),
                        optFloat(obj, "height", 0.8f, p),
                        optInt(obj, "segments", 16, p));
                case "plane" -> {
                    float[] size = optVec(obj, "size", 2, new float[]{1f, 1f}, p);
                    yield new Shape.Plane(size[0], size[1]);
                }
                case "extrude" -> new Shape.Extrude(
                        parseVec2List(requireArray(obj, "polygon", p), p + ".polygon"),
                        optFloat(obj, "depth", 0.2f, p));
                case "lathe" -> new Shape.Lathe(
                        parseVec2List(requireArray(obj, "profile", p), p + ".profile"),
                        optInt(obj, "segments", 24, p));
                default -> throw new RecipeException(path + ".shape: unsupported shape '" + shapeName
                        + "'. Supported: box, sphere, cylinder, cone, torus, capsule, plane, extrude, lathe");
            };
        } catch (IllegalArgumentException e) {
            throw new RecipeException(p + ": " + e.getMessage(), e);
        }
    }

    private static List<Vec2> parseVec2List(JsonValue array, String path) {
        if (!array.isArray()) throw new RecipeException(path + " must be an array");
        List<Vec2> points = new ArrayList<>();
        int i = 0;
        for (JsonValue value = array.child; value != null; value = value.next, i++) {
            if (!value.isArray() || value.size != 2) {
                throw new RecipeException(path + "[" + i + "] must be [x, y]");
            }
            try {
                points.add(new Vec2(number(value.get(0), path + "[" + i + "][0]"), number(value.get(1), path + "[" + i + "][1]")));
            } catch (IllegalArgumentException e) {
                throw new RecipeException(path + "[" + i + "]: " + e.getMessage(), e);
            }
        }
        return points;
    }

    private static Vec3 parseVec3(JsonValue value, String path, Vec3 defaultValue) {
        if (value == null) return defaultValue;
        if (!value.isArray() || value.size != 3) throw new RecipeException(path + " must be an array of 3 numbers");
        try {
            return new Vec3(number(value.get(0), path + "[0]"), number(value.get(1), path + "[1]"), number(value.get(2), path + "[2]"));
        } catch (IllegalArgumentException e) {
            throw new RecipeException(path + ": " + e.getMessage(), e);
        }
    }

    private static Vec3 parseScale(JsonValue value, String path) {
        if (value == null) return Vec3.ONE;
        if (value.isNumber()) {
            float s = number(value, path);
            return new Vec3(s, s, s);
        }
        return parseVec3(value, path, Vec3.ONE);
    }

    private static float[] optVec(JsonValue obj, String key, int length, float[] defaults, String path) {
        JsonValue value = obj.get(key);
        if (value == null) return defaults;
        if (!value.isArray() || value.size != length) {
            throw new RecipeException(path + "." + key + " must be an array of " + length + " numbers");
        }
        float[] result = new float[length];
        for (int i = 0; i < length; i++) result[i] = number(value.get(i), path + "." + key + "[" + i + "]");
        return result;
    }

    private static Rgb parseColor(JsonValue value, String path) {
        if (value == null) throw new RecipeException(path + " is required");
        if (value.isString()) {
            try {
                return Rgb.parseHex(value.asString());
            } catch (IllegalArgumentException e) {
                throw new RecipeException(path + ": " + e.getMessage(), e);
            }
        }
        if (value.isArray() && value.size == 3) {
            try {
                return new Rgb(number(value.get(0), path + "[0]"), number(value.get(1), path + "[1]"), number(value.get(2), path + "[2]"));
            } catch (IllegalArgumentException e) {
                throw new RecipeException(path + ": " + e.getMessage(), e);
            }
        }
        throw new RecipeException(path + " must be a hex string like '#rrggbb' or [r, g, b]");
    }

    private static String requireString(JsonValue obj, String key, String path) {
        JsonValue value = obj.get(key);
        if (value == null || !value.isString()) throw new RecipeException(path + "." + key + " must be a string");
        return value.asString();
    }

    private static JsonValue requireArray(JsonValue obj, String key, String path) {
        JsonValue value = obj.get(key);
        if (value == null || !value.isArray()) throw new RecipeException(path + "." + key + " must be an array");
        return value;
    }

    private static String optString(JsonValue obj, String key, String path) {
        JsonValue value = obj.get(key);
        if (value == null || value.isNull()) return null;
        if (!value.isString()) throw new RecipeException(path + "." + key + " must be a string");
        return value.asString();
    }

    private static float optFloat(JsonValue obj, String key, float defaultValue, String path) {
        JsonValue value = obj.get(key);
        if (value == null) return defaultValue;
        return number(value, path + "." + key);
    }

    private static int optInt(JsonValue obj, String key, int defaultValue, String path) {
        JsonValue value = obj.get(key);
        if (value == null) return defaultValue;
        return integer(value, path + "." + key);
    }

    private static float number(JsonValue value, String path) {
        if (value == null || !value.isNumber()) throw new RecipeException(path + " must be a number");
        float f = value.asFloat();
        if (!Float.isFinite(f)) throw new RecipeException(path + " must be finite");
        return f;
    }

    private static int integer(JsonValue value, String path) {
        if (value == null || !value.isNumber()) throw new RecipeException(path + " must be an integer");
        double d = value.asDouble();
        if (!Double.isFinite(d) || d != Math.rint(d) || d < Integer.MIN_VALUE || d > Integer.MAX_VALUE) {
            throw new RecipeException(path + " must be an integer");
        }
        return (int) d;
    }

    private static JsonValue colorToJson(Rgb color) {
        return floatArray(color.r(), color.g(), color.b());
    }

    private static JsonValue vec3ToJson(Vec3 v) {
        return floatArray(v.x(), v.y(), v.z());
    }

    private static JsonValue vec2ToJson(Vec2 v) {
        return floatArray(v.x(), v.y());
    }

    private static JsonValue floatArray(float... values) {
        JsonValue array = new JsonValue(JsonValue.ValueType.array);
        for (float value : values) array.addChild(new JsonValue(round(value)));
        return array;
    }

    private static void num(JsonValue obj, String key, float value) {
        obj.addChild(key, new JsonValue(round(value)));
    }

    private static double round(double value) {
        return Math.round(value * 100000d) / 100000d;
    }
}
