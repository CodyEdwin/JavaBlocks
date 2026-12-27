package com.javablocks.core.scene;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.javablocks.core.math.Quat;
import com.javablocks.core.math.Transform3D;
import com.javablocks.core.math.Vec3;
import com.javablocks.core.node.Node;

/**
 * Serializes the complete node hierarchy, transforms, groups, processing flags and custom properties
 * to a Godot-inspired JSON scene format ({@code .jbs}).
 */
public final class SceneSerializer {
    public static final String FORMAT = "javablocks-scene";
    public static final int VERSION = 1;

    private SceneSerializer() {
    }

    public static String toJson(Node root, NodeRegistry registry) {
        JsonValue value = writeNode(root, registry);
        value.addChild("format", new JsonValue(FORMAT));
        value.addChild("version", new JsonValue(VERSION));
        return value.prettyPrint(com.badlogic.gdx.utils.JsonWriter.OutputType.json, 100);
    }

    public static Node fromJson(String json, NodeRegistry registry) {
        JsonValue root = new JsonReader().parse(json);
        if (root == null) throw new IllegalArgumentException("Scene JSON is empty");
        String format = root.getString("format", "");
        if (!FORMAT.equals(format)) throw new IllegalArgumentException("Unsupported scene format: " + format);
        int version = root.getInt("version", -1);
        if (version != VERSION) throw new IllegalArgumentException("Unsupported scene version: " + version);
        return readNode(root, registry);
    }

    public static void save(Path path, Node root, NodeRegistry registry) throws IOException {
        Path parent = path.toAbsolutePath().getParent();
        if (parent != null) Files.createDirectories(parent);
        Files.writeString(path, toJson(root, registry), StandardCharsets.UTF_8);
    }

    public static Node load(Path path, NodeRegistry registry) throws IOException {
        return fromJson(Files.readString(path, StandardCharsets.UTF_8), registry);
    }

    private static JsonValue writeNode(Node node, NodeRegistry registry) {
        JsonValue object = new JsonValue(JsonValue.ValueType.object);
        object.addChild("type", new JsonValue(registry.typeOf(node)));
        object.addChild("name", new JsonValue(node.getName()));
        object.addChild("visible", new JsonValue(node.isVisible()));
        object.addChild("processMode", new JsonValue(node.getProcessMode().name()));
        object.addChild("processing", new JsonValue(node.isProcessing()));
        object.addChild("physicsProcessing", new JsonValue(node.isPhysicsProcessing()));

        Transform3D transform = node.getTransform();
        JsonValue position = new JsonValue(JsonValue.ValueType.array);
        position.addChild(new JsonValue(transform.position.x));
        position.addChild(new JsonValue(transform.position.y));
        position.addChild(new JsonValue(transform.position.z));
        object.addChild("position", position);

        JsonValue rotation = new JsonValue(JsonValue.ValueType.array);
        rotation.addChild(new JsonValue(transform.rotation.x));
        rotation.addChild(new JsonValue(transform.rotation.y));
        rotation.addChild(new JsonValue(transform.rotation.z));
        rotation.addChild(new JsonValue(transform.rotation.w));
        object.addChild("rotation", rotation);

        JsonValue scale = new JsonValue(JsonValue.ValueType.array);
        scale.addChild(new JsonValue(transform.scale.x));
        scale.addChild(new JsonValue(transform.scale.y));
        scale.addChild(new JsonValue(transform.scale.z));
        object.addChild("scale", scale);

        JsonValue groups = new JsonValue(JsonValue.ValueType.array);
        Array<String> nodeGroups = node.getGroups();
        for (int i = 0; i < nodeGroups.size; i++) groups.addChild(new JsonValue(nodeGroups.get(i)));
        object.addChild("groups", groups);
        object.addChild("properties", writeProperties(node.getProperties()));

        JsonValue children = new JsonValue(JsonValue.ValueType.array);
        for (int i = 0; i < node.getChildCount(); i++) {
            children.addChild(writeNode(node.getChild(i), registry));
        }
        object.addChild("children", children);
        return object;
    }

    private static JsonValue writeProperties(com.badlogic.gdx.utils.ObjectMap<String, Object> properties) {
        JsonValue object = new JsonValue(JsonValue.ValueType.object);
        for (com.badlogic.gdx.utils.ObjectMap.Entry<String, Object> entry : properties.entries()) {
            JsonValue converted = toJsonValue(entry.value);
            if (converted != null) object.addChild(entry.key, converted);
        }
        return object;
    }

    private static JsonValue toJsonValue(Object value) {
        if (value == null) return new JsonValue(JsonValue.ValueType.nullValue);
        if (value instanceof String s) return new JsonValue(s);
        if (value instanceof Boolean b) return new JsonValue(b);
        if (value instanceof Float || value instanceof Double) return new JsonValue(((Number) value).doubleValue());
        if (value instanceof Number n) return new JsonValue(n.longValue());
        if (value instanceof Character c) return new JsonValue(String.valueOf(c));
        if (value instanceof Enum<?> e) return new JsonValue(e.name());
        if (value instanceof Vec3 v) {
            JsonValue a = new JsonValue(JsonValue.ValueType.array);
            a.addChild(new JsonValue(v.x));
            a.addChild(new JsonValue(v.y));
            a.addChild(new JsonValue(v.z));
            return a;
        }
        if (value instanceof List<?> list) {
            JsonValue a = new JsonValue(JsonValue.ValueType.array);
            for (Object item : list) a.addChild(toJsonValue(item));
            return a;
        }
        if (value instanceof Array<?> array) {
            JsonValue a = new JsonValue(JsonValue.ValueType.array);
            for (Object item : array) a.addChild(toJsonValue(item));
            return a;
        }
        if (value instanceof Map<?, ?> map) {
            JsonValue o = new JsonValue(JsonValue.ValueType.object);
            for (Map.Entry<?, ?> e : map.entrySet()) {
                o.addChild(String.valueOf(e.getKey()), toJsonValue(e.getValue()));
            }
            return o;
        }
        if (value instanceof com.badlogic.gdx.utils.ObjectMap<?, ?> map) {
            JsonValue o = new JsonValue(JsonValue.ValueType.object);
            for (com.badlogic.gdx.utils.ObjectMap.Entry<?, ?> e : map.entries()) {
                o.addChild(String.valueOf(e.key), toJsonValue(e.value));
            }
            return o;
        }
        // Unsupported custom objects are stored as their string form instead of failing the save.
        return new JsonValue(String.valueOf(value));
    }

    private static Object fromJsonValue(JsonValue value) {
        return switch (value.type()) {
            case object -> {
                Map<String, Object> map = new LinkedHashMap<>();
                for (JsonValue child = value.child; child != null; child = child.next) {
                    map.put(child.name, fromJsonValue(child));
                }
                yield map;
            }
            case array -> {
                List<Object> list = new ArrayList<>();
                for (JsonValue child = value.child; child != null; child = child.next) list.add(fromJsonValue(child));
                yield list;
            }
            case stringValue -> value.asString();
            case booleanValue -> value.asBoolean();
            case longValue -> value.asLong();
            case doubleValue -> value.asDouble();
            case nullValue -> null;
        };
    }

    private static Node readNode(JsonValue object, NodeRegistry registry) {
        String type = requiredString(object, "type");
        Node node = registry.create(type);
        node.setName(requiredString(object, "name"));
        node.setVisible(object.getBoolean("visible", true));
        node.setProcessing(object.getBoolean("processing", true));
        node.setPhysicsProcessing(object.getBoolean("physicsProcessing", true));
        String modeName = object.getString("processMode", Node.ProcessMode.INHERIT.name());
        node.setProcessMode(Node.ProcessMode.valueOf(modeName));

        Transform3D transform = node.getTransform();
        readVec3Reader(object.get("position"), "position").setInto(transform.position);
        JsonValue rot = object.get("rotation");
        if (rot == null || rot.size != 4) throw new IllegalArgumentException("rotation must have 4 components");
        transform.rotation.set(rot.get(0).asFloat(), rot.get(1).asFloat(), rot.get(2).asFloat(), rot.get(3).asFloat()).normalize();
        readVec3Reader(object.get("scale"), "scale").setInto(transform.scale);

        JsonValue groups = object.get("groups");
        if (groups != null) {
            if (!groups.isArray()) throw new IllegalArgumentException("groups must be an array");
            for (JsonValue g = groups.child; g != null; g = g.next) node.addToGroup(g.asString());
        }

        JsonValue properties = object.get("properties");
        if (properties != null) {
            if (!properties.isObject()) throw new IllegalArgumentException("properties must be an object");
            node.getProperties().clear();
            for (JsonValue p = properties.child; p != null; p = p.next) {
                Object converted = fromJsonValue(p);
                if (converted != null) node.setProperty(p.name, converted);
            }
        }

        JsonValue children = object.get("children");
        if (children != null) {
            if (!children.isArray()) throw new IllegalArgumentException("children must be an array");
            for (JsonValue c = children.child; c != null; c = c.next) {
                node.addChild(readNode(c, registry));
            }
        }
        return node;
    }

    private static String requiredString(JsonValue object, String key) {
        JsonValue value = object.get(key);
        if (value == null || !value.isString()) throw new IllegalArgumentException("Missing or invalid string field: " + key);
        return value.asString();
    }

    /** Small private carrier to keep parsing allocation-light and explicit. */
    private record Vec3Reader(float x, float y, float z) {
        void setInto(Vec3 target) {
            target.set(x, y, z);
        }
    }

    private static Vec3Reader readVec3Reader(JsonValue array, String field) {
        if (array == null || !array.isArray() || array.size != 3) {
            throw new IllegalArgumentException(field + " must be an array of 3 numbers");
        }
        return new Vec3Reader(array.get(0).asFloat(), array.get(1).asFloat(), array.get(2).asFloat());
    }
}
