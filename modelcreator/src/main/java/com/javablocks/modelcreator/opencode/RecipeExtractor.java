package com.javablocks.modelcreator.opencode;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.JsonWriter;

/** Recovers a recipe JSON object from free-form AI replies (prose, code fences, wrapper objects). */
public final class RecipeExtractor {
    private RecipeExtractor() {
    }

    /** Returns a recipe JSON string extracted from text, or null when no JSON object is present. */
    public static String extractRecipeJson(String text) {
        if (text == null || text.isBlank()) return null;
        int searchFrom = 0;
        while (true) {
            int start = text.indexOf('{', searchFrom);
            if (start < 0) return null;
            int end = matchingBrace(text, start);
            if (end > start) {
                String candidate = text.substring(start, end + 1);
                JsonValue parsed = tryParse(candidate);
                if (parsed != null && parsed.isObject()) {
                    if (parsed.has("parts") || "modelcreator-recipe".equals(optString(parsed, "format"))) {
                        return candidate;
                    }
                    if (parsed.has("recipe") && parsed.get("recipe").isObject()) {
                        return parsed.get("recipe").toJson(JsonWriter.OutputType.json);
                    }
                }
            }
            searchFrom = start + 1;
        }
    }

    private static JsonValue tryParse(String candidate) {
        try {
            return new JsonReader().parse(candidate);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static String optString(JsonValue object, String key) {
        if (!object.has(key)) return null;
        JsonValue value = object.get(key);
        return value.isString() ? value.asString() : null;
    }

    private static int matchingBrace(String text, int openIndex) {
        int depth = 0;
        boolean inString = false;
        boolean escaped = false;
        for (int i = openIndex; i < text.length(); i++) {
            char c = text.charAt(i);
            if (inString) {
                if (escaped) {
                    escaped = false;
                } else if (c == '\\') {
                    escaped = true;
                } else if (c == '"') {
                    inString = false;
                }
                continue;
            }
            if (c == '"') {
                inString = true;
            } else if (c == '{') {
                depth++;
            } else if (c == '}') {
                depth--;
                if (depth == 0) return i;
            }
        }
        return -1;
    }
}
