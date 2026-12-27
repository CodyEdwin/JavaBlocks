package com.javablocks.modelcreator.mcp;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.JsonWriter;
import com.javablocks.modelcreator.workspace.ModelWorkspace;

/**
 * Pure-Java Model Context Protocol stdio server (JSON-RPC 2.0, newline-delimited JSON).
 * Implements the classic initialize/tools/list/tools/call handshake used by OpenCode when
 * configured with protocol "legacy"; stdout carries protocol messages only, logs go to stderr.
 */
public final class McpServer {
    public static final String SERVER_NAME = "modelcreator";
    public static final String SERVER_VERSION = "0.1.0";
    public static final String DEFAULT_PROTOCOL_VERSION = "2025-06-18";
    public static final int MAX_LINE_LENGTH = 8 * 1024 * 1024;

    public static final String INSTRUCTIONS = """
            ModelCreator turns user prompts into detailed procedural 3D models for the JavaBlocks game engine.
            Workflow: call recipe_schema, author a COMPLETE AAA-quality ModelRecipe JSON (layered hero asset,
            24-80+ parts for hero objects, minimum 12; strong silhouette; panels/trims/collars/greebles/bolts/vents;
            3-5 coordinated PBR materials with metallic/roughness contrast and a restrained emissive accent;
            grounded near y=0; use box/sphere/cylinder/cone/torus/capsule/plane/extrude/lathe as appropriate),
            then call create_model with the full recipe. Read the returned quality score, grade, aaaReady flag
            and warnings; iterate with improved full recipes until warnings are resolved and the model is
            AAA-ready (score >= 75, >= 12 parts, >= 3 materials, >= 3 shape families). create_model saves to
            models/<slug>.model.json and exports OBJ/MTL, .jbmodel.json and .jbs into exports/<slug>/ for JavaBlocks.
            Never store API keys or credentials.
            """;

    private final McpTools tools;

    public McpServer(ModelWorkspace workspace) {
        this.tools = new McpTools(workspace);
    }

    public McpTools tools() {
        return tools;
    }

    public void run(InputStream input, OutputStream output, PrintStream log) throws IOException {
        BufferedReader reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8));
        BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(output, StandardCharsets.UTF_8));
        String line;
        while ((line = reader.readLine()) != null) {
            if (line.isBlank()) continue;
            if (line.length() > MAX_LINE_LENGTH) {
                writeLine(writer, errorJson(null, -32600, "Request too large"));
                continue;
            }
            String response = handleLine(line);
            if (response != null) writeLine(writer, response);
        }
    }

    private static void writeLine(BufferedWriter writer, String line) throws IOException {
        writer.write(line);
        writer.write('\n');
        writer.flush();
    }

    /** Handles one JSON-RPC message line; returns a one-line response or null for notifications. */
    public String handleLine(String line) {
        if (line == null || line.isBlank()) return null;
        if (line.length() > MAX_LINE_LENGTH) return errorJson(null, -32600, "Request too large");
        JsonValue request;
        try {
            request = new JsonReader().parse(line);
        } catch (RuntimeException e) {
            return errorJson(null, -32700, "Parse error: " + e.getMessage());
        }
        if (request == null || !request.isObject()) return errorJson(null, -32600, "Invalid Request");
        JsonValue response = process(request);
        return response == null ? null : response.toJson(JsonWriter.OutputType.json);
    }

    private JsonValue process(JsonValue request) {
        boolean hasId = request.has("id");
        JsonValue id = hasId ? request.get("id") : null;
        JsonValue methodValue = request.get("method");
        if (methodValue == null || !methodValue.isString()) {
            return errorResponse(id, -32600, "Invalid Request: method must be a string");
        }
        String method = methodValue.asString();
        if (!hasId || method.startsWith("notifications/")) return null;
        JsonValue params = request.has("params") && request.get("params").isObject()
                ? request.get("params") : new JsonValue(JsonValue.ValueType.object);
        try {
            return switch (method) {
                case "initialize" -> successResponse(id, initialize(params));
                case "ping" -> successResponse(id, new JsonValue(JsonValue.ValueType.object));
                case "tools/list" -> {
                    JsonValue result = new JsonValue(JsonValue.ValueType.object);
                    result.addChild("tools", tools.toolsArray());
                    yield successResponse(id, result);
                }
                case "tools/call" -> callTool(id, params);
                case "resources/list" -> {
                    JsonValue result = new JsonValue(JsonValue.ValueType.object);
                    result.addChild("resources", new JsonValue(JsonValue.ValueType.array));
                    yield successResponse(id, result);
                }
                case "prompts/list" -> {
                    JsonValue result = new JsonValue(JsonValue.ValueType.object);
                    result.addChild("prompts", new JsonValue(JsonValue.ValueType.array));
                    yield successResponse(id, result);
                }
                default -> errorResponse(id, -32601, "Method not found: " + method);
            };
        } catch (RuntimeException e) {
            return errorResponse(id, -32603, "Internal error: " + e.getMessage());
        }
    }

    private JsonValue callTool(JsonValue id, JsonValue params) {
        JsonValue nameValue = params.get("name");
        if (nameValue == null || !nameValue.isString()) return errorResponse(id, -32602, "Invalid params: tool name required");
        String name = nameValue.asString();
        if (!McpTools.TOOL_NAMES.contains(name)) return errorResponse(id, -32602, "Unknown tool: " + name);
        JsonValue args = params.has("arguments") ? params.get("arguments") : new JsonValue(JsonValue.ValueType.object);
        if (args != null && !args.isNull() && !args.isObject()) return errorResponse(id, -32602, "Invalid params: arguments must be an object");
        McpToolResult toolResult = tools.call(name, args == null || args.isNull() ? new JsonValue(JsonValue.ValueType.object) : args);
        JsonValue content = new JsonValue(JsonValue.ValueType.array);
        JsonValue item = new JsonValue(JsonValue.ValueType.object);
        item.addChild("type", new JsonValue("text"));
        item.addChild("text", new JsonValue(toolResult.text()));
        content.addChild(item);
        JsonValue result = new JsonValue(JsonValue.ValueType.object);
        result.addChild("content", content);
        result.addChild("isError", new JsonValue(toolResult.isError()));
        return successResponse(id, result);
    }

    private static JsonValue initialize(JsonValue params) {
        String protocol = DEFAULT_PROTOCOL_VERSION;
        if (params.has("protocolVersion") && params.get("protocolVersion").isString()) {
            String requested = params.get("protocolVersion").asString();
            if (!requested.isBlank()) protocol = requested;
        }
        JsonValue result = new JsonValue(JsonValue.ValueType.object);
        result.addChild("protocolVersion", new JsonValue(protocol));
        JsonValue capabilities = new JsonValue(JsonValue.ValueType.object);
        JsonValue toolsCap = new JsonValue(JsonValue.ValueType.object);
        toolsCap.addChild("listChanged", new JsonValue(false));
        capabilities.addChild("tools", toolsCap);
        result.addChild("capabilities", capabilities);
        JsonValue serverInfo = new JsonValue(JsonValue.ValueType.object);
        serverInfo.addChild("name", new JsonValue(SERVER_NAME));
        serverInfo.addChild("version", new JsonValue(SERVER_VERSION));
        result.addChild("serverInfo", serverInfo);
        result.addChild("instructions", new JsonValue(INSTRUCTIONS));
        return result;
    }

    private static JsonValue successResponse(JsonValue id, JsonValue result) {
        JsonValue response = new JsonValue(JsonValue.ValueType.object);
        response.addChild("jsonrpc", new JsonValue("2.0"));
        response.addChild("id", cloneId(id));
        response.addChild("result", result);
        return response;
    }

    private static JsonValue errorResponse(JsonValue id, int code, String message) {
        JsonValue response = new JsonValue(JsonValue.ValueType.object);
        response.addChild("jsonrpc", new JsonValue("2.0"));
        response.addChild("id", cloneId(id));
        JsonValue error = new JsonValue(JsonValue.ValueType.object);
        error.addChild("code", new JsonValue(code));
        error.addChild("message", new JsonValue(message == null ? "Error" : message));
        response.addChild("error", error);
        return response;
    }

    private static String errorJson(JsonValue id, int code, String message) {
        return errorResponse(id, code, message).toJson(JsonWriter.OutputType.json);
    }

    private static JsonValue cloneId(JsonValue id) {
        if (id == null || id.isNull()) return new JsonValue(JsonValue.ValueType.nullValue);
        if (id.isString()) return new JsonValue(id.asString());
        if (id.isBoolean()) return new JsonValue(id.asBoolean());
        if (id.isNumber()) {
            if (id.isLong()) return new JsonValue(id.asLong());
            return new JsonValue(id.asDouble());
        }
        return new JsonValue(JsonValue.ValueType.nullValue);
    }
}
