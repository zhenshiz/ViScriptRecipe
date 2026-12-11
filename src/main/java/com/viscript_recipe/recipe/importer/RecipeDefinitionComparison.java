package com.viscript_recipe.recipe.importer;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;

/** 比较序列化器输出，允许有序合成画布为同一材料重命名图案字符。 */
final class RecipeDefinitionComparison {
    private RecipeDefinitionComparison() {}

    static boolean matches(JsonElement source, JsonElement rebuilt) {
        if (source.equals(rebuilt)) return true;
        if (!source.isJsonObject() || rebuilt == null || !rebuilt.isJsonObject()) return false;
        var left = source.getAsJsonObject();
        var right = rebuilt.getAsJsonObject();
        if (!left.keySet().equals(right.keySet()) || !left.has("pattern") || !left.has("key")) return false;
        for (var field : left.keySet()) {
            if (!field.equals("pattern") && !field.equals("key") && !left.get(field).equals(right.get(field))) return false;
        }
        var grid = grid(left);
        return grid != null && grid.equals(grid(right));
    }

    private static JsonArray grid(JsonObject recipe) {
        if (!recipe.get("pattern").isJsonArray() || !recipe.get("key").isJsonObject()) return null;
        var key = recipe.getAsJsonObject("key");
        var result = new JsonArray();
        for (var line : recipe.getAsJsonArray("pattern")) {
            if (!line.isJsonPrimitive() || !line.getAsJsonPrimitive().isString()) return null;
            var row = new JsonArray();
            for (char symbol : line.getAsString().toCharArray()) {
                var ingredient = symbol == ' ' ? JsonNull.INSTANCE : key.get(String.valueOf(symbol));
                if (ingredient == null) return null;
                row.add(ingredient);
            }
            result.add(row);
        }
        return result;
    }
}
