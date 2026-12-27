package com.javablocks.modelcreator.mcp;

/** Text payload returned from an MCP tool call. */
public record McpToolResult(boolean isError, String text) {
    public static McpToolResult ok(String text) {
        return new McpToolResult(false, text);
    }

    public static McpToolResult error(String text) {
        return new McpToolResult(true, text);
    }
}
