package com.viscript_recipe.compat.lychee;

import com.google.gson.*;
import com.lowdragmc.lowdraglib2.Platform;
import io.netty.buffer.Unpooled;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import snownee.lychee.anvil_crafting.AnvilCraftingRecipe;
import snownee.lychee.block_crushing.BlockCrushingRecipe;
import snownee.lychee.block_exploding.BlockExplodingRecipe;
import snownee.lychee.core.recipe.ILycheeRecipe;
import snownee.lychee.core.recipe.LycheeRecipe;
import snownee.lychee.crafting.ShapedCraftingRecipe;
import snownee.lychee.dripstone_dripping.DripstoneRecipe;
import snownee.lychee.interaction.BlockInteractingRecipe;
import snownee.lychee.item_burning.ItemBurningRecipe;
import snownee.lychee.item_inside.ItemInsideRecipe;
import snownee.lychee.random_block_ticking.RandomBlockTickingRecipe;
import snownee.lychee.util.CommonProxy;

import java.util.List;

/**
 * 使用 1.20.1 的配方序列化器读写原生 JSON，保留条件、动作、引用和原料扩展。
 *
 * <p>1.20.1 的 {@link Recipe} 自身持有配方 id，没有 Codec 化的 {@code RecipeHolder}，
 * 因此解析时直接把 id 交给序列化器，写回时按各配方类型的公开字段重建 JSON。
 */
public final class LycheeRecipeFactory {
    public static final Gson JSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final ResourceLocation DEFAULT_ID = new ResourceLocation("viscript_recipe", "lychee_default");

    private LycheeRecipeFactory() {
    }

    public static Recipe<?> compile(ResourceLocation recipeId, ResourceLocation type, String json) {
        JsonObject object = JsonParser.parseString(json).getAsJsonObject();
        if (!object.has("type") || !type.toString().equals(object.get("type").getAsString())) {
            throw new IllegalArgumentException("Lychee recipe type must be " + type);
        }
        RecipeSerializer<?> serializer = BuiltInRegistries.RECIPE_SERIALIZER.get(type);
        if (serializer == null) {
            throw new IllegalArgumentException("Unknown Lychee recipe serializer: " + type);
        }
        Recipe<?> recipe = serializer.fromJson(recipeId, object);
        if (!(recipe instanceof ILycheeRecipe<?>)) {
            throw new IllegalArgumentException("Not a Lychee recipe: " + type);
        }
        return recipe;
    }

    public static String encode(Recipe<?> recipe) {
        return JSON.toJson(encodeObject(recipe));
    }

    public static JsonObject encodeObject(Recipe<?> recipe) {
        if (recipe instanceof ShapedCraftingRecipe crafting) {
            return encodeCrafting(crafting);
        }
        if (!(recipe instanceof ILycheeRecipe<?> lychee)) {
            throw new IllegalArgumentException("Not a Lychee recipe: " + type(recipe));
        }
        JsonObject object = new JsonObject();
        object.addProperty("type", type(recipe).toString());
        addCommon(object, lychee);
        addActionGroups(object, lychee);

        if (recipe instanceof ItemBurningRecipe burning) {
            object.add("item_in", burning.getInput().toJson());
        } else if (recipe instanceof ItemInsideRecipe inside) {
            addIngredients(object, inside.getIngredients());
            object.add("block_in", snownee.lychee.core.def.BlockPredicateHelper.toJson(inside.getBlock()));
            if (inside.getTime() > 0) {
                object.addProperty("time", inside.getTime());
            }
        } else if (recipe instanceof BlockInteractingRecipe interacting) {
            addIngredients(object, interacting.getIngredients());
            object.add("block_in", snownee.lychee.core.def.BlockPredicateHelper.toJson(interacting.getBlock()));
        } else if (recipe instanceof AnvilCraftingRecipe anvil) {
            JsonArray inputs = new JsonArray();
            inputs.add(anvil.getLeft().toJson());
            if (!anvil.getRight().isEmpty()) {
                inputs.add(anvil.getRight().toJson());
            }
            object.add("item_in", inputs);
            JsonObject output = new JsonObject();
            CommonProxy.itemstackToJson(anvil.getResultItem(), output);
            object.add("item_out", output);
            if (anvil.getMaterialCost() != 1) {
                object.addProperty("material_cost", anvil.getMaterialCost());
            }
            // 1.20.1 的 AnvilCraftingRecipe 没有暴露 level_cost 的 getter，按原字段补回。
            try {
                var field = AnvilCraftingRecipe.class.getDeclaredField("levelCost");
                field.setAccessible(true);
                int levelCost = field.getInt(anvil);
                if (levelCost != 1) {
                    object.addProperty("level_cost", levelCost);
                }
            } catch (ReflectiveOperationException | RuntimeException ignored) {
            }
        } else if (recipe instanceof BlockCrushingRecipe crushing) {
            addIngredients(object, crushing.getIngredients());
            object.add("falling_block", snownee.lychee.core.def.BlockPredicateHelper.toJson(crushing.getBlock()));
            if (crushing.getLandingBlock() != net.minecraft.advancements.critereon.BlockPredicate.ANY) {
                object.add("landing_block", snownee.lychee.core.def.BlockPredicateHelper.toJson(crushing.getLandingBlock()));
            }
        } else if (recipe instanceof snownee.lychee.core.recipe.ItemShapelessRecipe<?> shapeless) {
            addIngredients(object, shapeless.getIngredients());
        } else if (recipe instanceof RandomBlockTickingRecipe ticking) {
            object.add("block_in", snownee.lychee.core.def.BlockPredicateHelper.toJson(ticking.getBlock()));
        } else if (recipe instanceof BlockExplodingRecipe exploding) {
            object.add("block_in", snownee.lychee.core.def.BlockPredicateHelper.toJson(exploding.getBlock()));
        } else if (recipe instanceof DripstoneRecipe dripstone) {
            object.add("source_block", snownee.lychee.core.def.BlockPredicateHelper.toJson(dripstone.getSourceBlock()));
            object.add("target_block", snownee.lychee.core.def.BlockPredicateHelper.toJson(dripstone.getBlock()));
        } else {
            throw new IllegalArgumentException("Unsupported Lychee recipe: " + type(recipe));
        }
        return object;
    }

    private static JsonObject encodeCrafting(ShapedCraftingRecipe recipe) {
        JsonObject object = new JsonObject();
        object.addProperty("type", type(recipe).toString());
        object.addProperty("group", recipe.getGroup());
        if (!recipe.showNotification()) {
            object.addProperty("show_notification", false);
        }
        addCommon(object, recipe);
        addActionGroups(object, recipe);

        int width = recipe.getWidth();
        int height = recipe.getHeight();
        List<Ingredient> ingredients = recipe.getIngredients();
        String sourcePattern = recipe.pattern;
        JsonArray pattern = new JsonArray();
        JsonObject key = new JsonObject();
        char fallbackSymbol = 'A';
        for (int y = 0; y < height; y++) {
            StringBuilder row = new StringBuilder();
            for (int x = 0; x < width; x++) {
                int index = y * width + x;
                Ingredient ingredient = index < ingredients.size() ? ingredients.get(index) : Ingredient.EMPTY;
                if (ingredient == null || ingredient.isEmpty()) {
                    row.append(' ');
                    continue;
                }
                char symbol = ' ';
                if (sourcePattern != null && sourcePattern.length() == width * height) {
                    symbol = sourcePattern.charAt(index);
                }
                if (symbol == ' ') {
                    symbol = fallbackSymbol++;
                }
                row.append(symbol);
                key.add(String.valueOf(symbol), ingredient.toJson());
            }
            pattern.add(row.toString());
        }
        object.add("pattern", pattern);
        object.add("key", key);
        JsonObject result = new JsonObject();
        CommonProxy.itemstackToJson(recipe.getResultItem(Platform.getFrozenRegistry()), result);
        object.add("result", result);
        return object;
    }

    private static void addCommon(JsonObject object, ILycheeRecipe<?> recipe) {
        if (recipe instanceof LycheeRecipe<?> lychee) {
            if (lychee.group != null && !"default".equals(lychee.group)) {
                object.addProperty("group", lychee.group);
            }
            if (lychee.comment != null && !lychee.comment.isBlank()) {
                object.addProperty("comment", lychee.comment);
            }
            if (lychee.ghost) {
                object.addProperty("ghost", true);
            }
            if (lychee.hideInRecipeViewer) {
                object.addProperty("hide_in_viewer", true);
            }
            if (!lychee.getMaxRepeats().isAny()) {
                object.add("max_repeats", lychee.getMaxRepeats().serializeToJson());
            }
        } else if (recipe instanceof ShapedCraftingRecipe crafting) {
            if (crafting.comment != null && !crafting.comment.isBlank()) {
                object.addProperty("comment", crafting.comment);
            }
            if (crafting.ghost) {
                object.addProperty("ghost", true);
            }
            if (crafting.hideInRecipeViewer) {
                object.addProperty("hide_in_viewer", true);
            }
        }
        JsonElement conditions = recipe.getContextualHolder().rawConditionsToJson();
        if (conditions != null && !(conditions.isJsonArray() && conditions.getAsJsonArray().isEmpty())) {
            object.add("contextual", conditions);
        }
    }

    private static void addActionGroups(JsonObject object, ILycheeRecipe<?> recipe) {
        for (var entry : recipe.getActionGroups().entrySet()) {
            var pointer = entry.getKey();
            if (pointer.size() != 1 || entry.getValue() == null || entry.getValue().isEmpty()) {
                continue;
            }
            JsonArray actions = new JsonArray();
            entry.getValue().forEach(action -> actions.add(action.toJson()));
            object.add(pointer.getString(0), actions);
        }
    }

    private static void addIngredients(JsonObject object, List<Ingredient> ingredients) {
        List<Ingredient> present = ingredients.stream().filter(ingredient -> ingredient != null && !ingredient.isEmpty()).toList();
        if (present.isEmpty()) {
            object.add("item_in", new JsonArray());
        } else if (present.size() == 1) {
            object.add("item_in", present.get(0).toJson());
        } else {
            JsonArray array = new JsonArray();
            present.forEach(ingredient -> array.add(ingredient.toJson()));
            object.add("item_in", array);
        }
    }

    public static ResourceLocation type(Recipe<?> recipe) {
        return BuiltInRegistries.RECIPE_SERIALIZER.getKey(recipe.getSerializer());
    }

    /**
     * 按原生网络协议写出配方。
     *
     * <p>Lychee 的 {@code toNetwork} 会过滤 {@code preventSync} 动作，
     * 与持久化 JSON 的完整内容不同，因此增量同步单独使用这条通道。
     */
    public static byte[] encodeForSync(Recipe<?> recipe) {
        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            buffer.writeResourceLocation(type(recipe));
            @SuppressWarnings("unchecked")
            var serializer = (RecipeSerializer<Recipe<?>>) recipe.getSerializer();
            serializer.toNetwork(buffer, recipe);
            var data = new byte[buffer.readableBytes()];
            buffer.readBytes(data);
            return data;
        } finally {
            buffer.release();
        }
    }

    public static Recipe<?> decodeForSync(ResourceLocation recipeId, byte[] data) {
        var buffer = new FriendlyByteBuf(Unpooled.wrappedBuffer(data));
        try {
            var type = buffer.readResourceLocation();
            RecipeSerializer<?> serializer = BuiltInRegistries.RECIPE_SERIALIZER.get(type);
            if (serializer == null) {
                throw new IllegalArgumentException("Unknown Lychee recipe serializer: " + type);
            }
            Recipe<?> recipe = serializer.fromNetwork(recipeId, buffer);
            if (recipe == null) {
                throw new IllegalArgumentException("Failed to decode Lychee recipe: " + recipeId);
            }
            return recipe;
        } finally {
            buffer.release();
        }
    }

    public static String defaults(ResourceLocation type) {
        JsonObject json = new JsonObject();
        json.addProperty("type", type.toString());
        String fields = switch (type.getPath()) {
            case "block_interacting", "block_clicking" -> "\"item_in\":{\"item\":\"minecraft:iron_ingot\"},\"block_in\":\"minecraft:stone\"";
            case "item_burning", "item_exploding", "lightning_channeling" -> "\"item_in\":{\"item\":\"minecraft:iron_ingot\"}";
            case "item_inside" -> "\"item_in\":{\"item\":\"minecraft:iron_ingot\"},\"block_in\":\"minecraft:water\",\"time\":20";
            case "anvil_crafting" -> "\"item_in\":[{\"item\":\"minecraft:iron_ingot\"},{\"item\":\"minecraft:gold_ingot\"}],\"item_out\":{\"item\":\"minecraft:diamond\"}";
            case "block_crushing" -> "\"item_in\":{\"item\":\"minecraft:iron_ingot\"},\"falling_block\":\"minecraft:anvil\"";
            case "block_exploding", "random_block_ticking" -> "\"block_in\":\"minecraft:cobblestone\"";
            case "dripstone_dripping" -> "\"source_block\":\"minecraft:water\",\"target_block\":\"minecraft:cauldron\"";
            case "crafting" -> "\"pattern\":[\"A\"],\"key\":{\"A\":{\"item\":\"minecraft:iron_ingot\"}},\"result\":{\"item\":\"minecraft:diamond\",\"count\":1}";
            default -> throw new IllegalArgumentException("Unsupported Lychee editor type: " + type);
        };
        JsonParser.parseString("{" + fields + "}").getAsJsonObject().entrySet().forEach(e -> json.add(e.getKey(), e.getValue()));
        if (!type.getPath().equals("crafting") && !type.getPath().equals("anvil_crafting")) {
            json.add("post", JsonParser.parseString("[{\"type\":\"drop_item\",\"item\":\"minecraft:diamond\",\"count\":1}]"));
        }
        return encode(compile(DEFAULT_ID, type, json.toString()));
    }

}
