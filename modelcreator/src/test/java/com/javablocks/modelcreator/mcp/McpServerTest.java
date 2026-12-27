package com.javablocks.modelcreator.mcp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.JsonWriter;
import com.javablocks.modelcreator.format.ModelRecipe;
import com.javablocks.modelcreator.format.ModelRecipeJson;
import com.javablocks.modelcreator.format.StarterRecipes;
import com.javablocks.modelcreator.workspace.ModelWorkspace;

class McpServerTest {
    @TempDir
    Path tempDir;

    private McpServer server() {
        return new McpServer(new ModelWorkspace(tempDir));
    }

    private static JsonValue call(McpServer server, String rawRequest) {
        String response = server.handleLine(rawRequest);
        assertNotNull(response, "expected a response");
        assertFalse(response.contains("\n"), "responses must be single-line JSON");
        return new JsonReader().parse(response);
    }

    private static JsonValue callTool(McpServer server, String name, JsonValue arguments) {
        JsonValue req = new JsonValue(JsonValue.ValueType.object);
        req.addChild("jsonrpc", new JsonValue("2.0"));
        req.addChild("id", new JsonValue(7));
        req.addChild("method", new JsonValue("tools/call"));
        JsonValue params = new JsonValue(JsonValue.ValueType.object);
        params.addChild("name", new JsonValue(name));
        params.addChild("arguments", arguments == null ? new JsonValue(JsonValue.ValueType.object) : arguments);
        req.addChild("params", params);
        return call(server, req.toJson(JsonWriter.OutputType.json));
    }

    private static JsonValue toolArgs(McpServer server, String name, JsonValue arguments) {
        JsonValue response = callTool(server, name, arguments);
        assertTrue(response.has("result"), response.toJson(JsonWriter.OutputType.json));
        JsonValue result = response.get("result");
        return new JsonReader().parse(result.get("content").get(0).getString("text"));
    }

    @Test
    void initializePingAndNotificationsFollowMcpHandshake() {
        McpServer server = server();
        JsonValue init = call(server, "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"initialize\",\"params\":{\"protocolVersion\":\"2025-06-18\",\"capabilities\":{},\"clientInfo\":{\"name\":\"test\",\"version\":\"1\"}}}");
        assertEquals("2.0", init.getString("jsonrpc"));
        assertEquals(1, init.get("id").asInt());
        JsonValue result = init.get("result");
        assertEquals("2025-06-18", result.getString("protocolVersion"));
        assertEquals("modelcreator", result.get("serverInfo").getString("name"));
        assertEquals("0.1.0", result.get("serverInfo").getString("version"));
        assertTrue(result.get("capabilities").get("tools").isObject());
        assertTrue(result.getString("instructions").contains("AAA"));
        assertTrue(result.getString("instructions").contains("create_model"));

        assertNull(server.handleLine("{\"jsonrpc\":\"2.0\",\"method\":\"notifications/initialized\"}"));
        assertNull(server.handleLine("{\"jsonrpc\":\"2.0\",\"method\":\"notifications/cancelled\",\"params\":{}}"));

        JsonValue ping = call(server, "{\"jsonrpc\":\"2.0\",\"id\":\"abc\",\"method\":\"ping\"}");
        assertEquals("abc", ping.getString("id"));
        assertTrue(ping.get("result").isObject());

        JsonValue fallbackProtocol = call(server, "{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"initialize\",\"params\":{}}");
        assertEquals(McpServer.DEFAULT_PROTOCOL_VERSION, fallbackProtocol.get("result").getString("protocolVersion"));
    }

    @Test
    void toolsListExposesAllFiveModelToolsWithSchemas() {
        JsonValue response = call(server(), "{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"tools/list\"}");
        JsonValue tools = response.get("result").get("tools");
        assertEquals(5, tools.size);
        Set<String> names = new HashSet<>();
        for (JsonValue tool : tools) {
            names.add(tool.getString("name"));
            assertTrue(tool.has("description"));
            assertFalse(tool.getString("description").isBlank());
            assertTrue(tool.get("inputSchema").isObject());
            assertEquals("object", tool.get("inputSchema").getString("type"));
        }
        assertEquals(Set.copyOf(McpTools.TOOL_NAMES), names);
    }

    @Test
    void schemaToolReturnsDocsAndJsonSchema() {
        McpServer server = server();
        JsonValue response = callTool(server, "recipe_schema", null);
        assertFalse(response.get("result").getBoolean("isError"));
        String text = response.get("result").get("content").get(0).getString("text");
        assertTrue(text.contains("AAA QUALITY BAR"));
        assertTrue(text.contains("- extrude:"));
        assertTrue(text.contains("\"$schema\""));
        assertTrue(text.contains("JSON SCHEMA"));
    }

    @Test
    void createListGetExportRoundTrip() throws Exception {
        McpServer server = server();
        ModelRecipe recipe = StarterRecipes.starter("MCP Beacon");
        JsonValue args = new JsonValue(JsonValue.ValueType.object);
        args.addChild("recipe", ModelRecipeJson.toJsonValue(recipe));
        JsonValue created = toolArgs(server, "create_model", args);
        assertTrue(created.getBoolean("ok"));
        assertEquals("mcp-beacon", created.getString("slug"));
        assertEquals("models/mcp-beacon.model.json", created.getString("recipePath"));
        assertTrue(created.getBoolean("exported"));
        assertTrue(created.get("export").getString("obj").endsWith("exports/mcp-beacon/mcp-beacon.obj"));
        assertTrue(created.get("quality").getInt("score") >= 75, created.get("quality").toJson(JsonWriter.OutputType.json));
        assertTrue(created.get("quality").getBoolean("aaaReady"));
        assertEquals(recipe.parts().size(), created.get("stats").getInt("parts"));
        assertTrue(created.get("quality").get("warnings").isArray());

        ModelWorkspace workspace = new ModelWorkspace(tempDir);
        assertTrue(Files.isRegularFile(workspace.recipePath("mcp-beacon")));
        assertTrue(Files.isRegularFile(workspace.exportDir("mcp-beacon").resolve("mcp-beacon.obj")));
        assertTrue(Files.isRegularFile(workspace.exportDir("mcp-beacon").resolve("mcp-beacon.jbmodel.json")));
        assertTrue(Files.isRegularFile(workspace.exportDir("mcp-beacon").resolve("mcp-beacon.jbs")));

        JsonValue listed = toolArgs(server, "list_models", null);
        assertEquals(1, listed.get("models").size);
        JsonValue entry = listed.get("models").get(0);
        assertEquals("mcp-beacon", entry.getString("slug"));
        assertEquals("MCP Beacon", entry.getString("name"));
        assertTrue(entry.getBoolean("valid"));
        assertEquals(recipe.parts().size(), entry.getInt("parts"));

        JsonValue getArgs = new JsonValue(JsonValue.ValueType.object);
        getArgs.addChild("name", new JsonValue("MCP Beacon"));
        JsonValue fetched = toolArgs(server, "get_model", getArgs);
        assertEquals("mcp-beacon", fetched.getString("slug"));
        assertEquals("MCP Beacon", fetched.get("recipe").getString("name"));
        assertTrue(fetched.get("quality").getInt("score") >= 75);

        JsonValue exportArgs = new JsonValue(JsonValue.ValueType.object);
        exportArgs.addChild("name", new JsonValue("mcp-beacon"));
        JsonValue exported = toolArgs(server, "export_model", exportArgs);
        assertTrue(exported.getBoolean("ok"));
        assertTrue(exported.get("export").getString("mtl").endsWith("mcp-beacon.mtl"));
    }

    @Test
    void createModelAcceptsStringRecipeAndCanSkipExport() throws Exception {
        McpServer server = server();
        JsonValue args = new JsonValue(JsonValue.ValueType.object);
        args.addChild("recipe", new JsonValue(ModelRecipeJson.writeCompact(StarterRecipes.starter("String Model"))));
        args.addChild("name", new JsonValue("Custom Slug"));
        args.addChild("export", new JsonValue(false));
        JsonValue created = toolArgs(server, "create_model", args);
        assertTrue(created.getBoolean("ok"));
        assertEquals("custom-slug", created.getString("slug"));
        assertFalse(created.getBoolean("exported"));
        assertFalse(created.has("export"));
        ModelWorkspace workspace = new ModelWorkspace(tempDir);
        assertTrue(Files.isRegularFile(workspace.recipePath("custom-slug")));
        assertFalse(Files.exists(workspace.exportDir("custom-slug")));
    }

    @Test
    void errorsAreReportedAsToolErrorsOrJsonRpcErrors() {
        McpServer server = server();

        JsonValue invalidArgs = new JsonValue(JsonValue.ValueType.object);
        invalidArgs.addChild("recipe", new JsonValue("{\"name\":\"Broken\"}"));
        JsonValue invalid = callTool(server, "create_model", invalidArgs);
        assertTrue(invalid.get("result").getBoolean("isError"));
        String errorText = invalid.get("result").get("content").get(0).getString("text");
        assertTrue(errorText.contains("parts"), errorText);
        assertFalse(Files.exists(tempDir.resolve("models/broken.model.json")));

        JsonValue badExportType = new JsonValue(JsonValue.ValueType.object);
        badExportType.addChild("recipe", ModelRecipeJson.toJsonValue(StarterRecipes.starter("Bad Export")));
        badExportType.addChild("export", new JsonValue("yes"));
        JsonValue badExport = callTool(server, "create_model", badExportType);
        assertTrue(badExport.get("result").getBoolean("isError"));
        assertTrue(badExport.get("result").get("content").get(0).getString("text").contains("boolean"));
        assertFalse(Files.exists(tempDir.resolve("models/bad-export.model.json")));

        JsonValue missingArgs = new JsonValue(JsonValue.ValueType.object);
        missingArgs.addChild("recipe", new JsonValue("{not json"));
        JsonValue missing = callTool(server, "create_model", missingArgs);
        assertTrue(missing.get("result").getBoolean("isError"));

        JsonValue getMissing = new JsonValue(JsonValue.ValueType.object);
        getMissing.addChild("name", new JsonValue("ghost"));
        JsonValue ghost = callTool(server, "get_model", getMissing);
        assertTrue(ghost.get("result").getBoolean("isError"));
        assertTrue(ghost.get("result").get("content").get(0).getString("text").contains("not found"));

        JsonValue unknownTool = call(server, "{\"jsonrpc\":\"2.0\",\"id\":9,\"method\":\"tools/call\",\"params\":{\"name\":\"nope\",\"arguments\":{}}}");
        assertEquals(-32602, unknownTool.get("error").getInt("code"));
        JsonValue missingParams = call(server, "{\"jsonrpc\":\"2.0\",\"id\":10,\"method\":\"tools/call\",\"params\":{}}");
        assertEquals(-32602, missingParams.get("error").getInt("code"));
        JsonValue unknownMethod = call(server, "{\"jsonrpc\":\"2.0\",\"id\":11,\"method\":\"bogus/method\"}");
        assertEquals(-32601, unknownMethod.get("error").getInt("code"));
        JsonValue parseError = call(server, "{not valid json");
        assertEquals(-32700, parseError.get("error").getInt("code"));
        assertTrue(parseError.get("id").isNull());
        JsonValue invalidRequest = call(server, "[1,2,3]");
        assertEquals(-32600, invalidRequest.get("error").getInt("code"));
        JsonValue noMethod = call(server, "{\"jsonrpc\":\"2.0\",\"id\":12}");
        assertEquals(-32600, noMethod.get("error").getInt("code"));

        JsonValue resources = call(server, "{\"jsonrpc\":\"2.0\",\"id\":13,\"method\":\"resources/list\"}");
        assertEquals(0, resources.get("result").get("resources").size);
        JsonValue prompts = call(server, "{\"jsonrpc\":\"2.0\",\"id\":14,\"method\":\"prompts/list\"}");
        assertEquals(0, prompts.get("result").get("prompts").size);
    }

    @Test
    void stdioRunStreamsOneResponsePerRequestAndSkipsNotifications() throws Exception {
        String input = String.join("\n",
                "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"initialize\",\"params\":{}}",
                "{\"jsonrpc\":\"2.0\",\"method\":\"notifications/initialized\"}",
                "{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"tools/list\"}",
                "") + "\n";
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        new McpServer(new ModelWorkspace(tempDir)).run(new ByteArrayInputStream(input.getBytes(StandardCharsets.UTF_8)), out, new PrintStream(new ByteArrayOutputStream()));
        String[] lines = out.toString(StandardCharsets.UTF_8).split("\n");
        assertEquals(2, lines.length);
        JsonValue first = new JsonReader().parse(lines[0]);
        JsonValue second = new JsonReader().parse(lines[1]);
        assertEquals(1, first.get("id").asInt());
        assertEquals(2, second.get("id").asInt());
        assertEquals(5, second.get("result").get("tools").size);
    }
}
