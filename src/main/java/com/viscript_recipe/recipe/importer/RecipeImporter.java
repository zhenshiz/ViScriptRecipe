package com.viscript_recipe.recipe.importer;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.lowdragmc.lowdraglib2.Platform;
import com.mojang.serialization.JsonOps;
import com.viscript_recipe.ViScriptRecipe;
import com.viscript_recipe.data.*;
import com.viscript_recipe.data.vanilla.*;
import com.viscript_recipe.recipe.ComponentStackIngredient;
import com.viscript_recipe.recipe.RecipeCompatibility;
import com.viscript_recipe.recipe.RecipeOverrideManager;
import net.minecraft.client.Minecraft;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.*;
import net.neoforged.neoforge.common.crafting.CompoundIngredient;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.stream.Stream;

public final class RecipeImporter {
    private static final Gson RECIPE_JSON = new GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create();
    private static final char[] SHAPED_SYMBOLS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789!@#$%^&*()-_=+[]{};:,.<>/?|~".toCharArray();
    public static final RecipeImportHandler VANILLA_HANDLER = new RecipeImportHandler() {
        @Override
        public boolean canImport(RecipeHolder<?> holder) {
            if (holder == null) {
                return false;
            }
            var recipe = holder.value();
            return recipe instanceof ShapedRecipe
                    || recipe instanceof ShapelessRecipe
                    || (recipe instanceof AbstractCookingRecipe cooking && cookingEditorType(cooking) != null)
                    || recipe instanceof StonecutterRecipe
                    || recipe instanceof SmithingTransformRecipe;
        }

        @Override
        public RecipeImportResult tryImport(RecipeHolder<?> holder, HolderLookup.Provider provider) throws RecipeImportException {
            var recipe = holder.value();
            return switch (recipe) {
                case ShapedRecipe shaped -> success(importShaped(holder.id(), shaped, provider));
                case ShapelessRecipe shapeless -> success(importShapeless(holder.id(), shapeless, provider));
                case AbstractCookingRecipe cooking -> success(importCooking(holder.id(), cooking, provider));
                case StonecutterRecipe stonecutter -> success(importStonecutting(holder.id(), stonecutter, provider));
                case SmithingTransformRecipe smithing -> success(importSmithingTransform(holder.id(), smithing));
                default -> null;
            };
        }
    };
    /** @deprecated 在模块注册编辑器类型时通过 {@link RecipeEditorType#withImportHandler} 绑定处理器。 */
    @Deprecated
    public static final List<RecipeImportHandler> HANDLERS = new ArrayList<>();

    private RecipeImporter() {
    }

    public static RecipeImportResult importRecipe(ResourceLocation recipeId) {
        var minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return RecipeImportResult.failure("viscript_recipe.editor.import_recipe.error.no_world");
        }
        return minecraft.level.getRecipeManager().byKey(recipeId)
                .map(holder -> importHolder(holder, minecraft.level.registryAccess()))
                .orElseGet(() -> RecipeImportResult.failure("viscript_recipe.editor.import_recipe.error.not_found", recipeId.toString()));
    }

    public static boolean canImport(RecipeHolder<?> holder) {
        if (holder == null) return false;
        var type = registeredType(holder);
        return type != null || handlersFor(null).anyMatch(handler -> handler.canImport(holder));
    }

    /**
     * 检查服务端能否从当前生效的工程条目或已注册的类型导入配方。
     *
     * @param manager 当前世界的配方管理器
     * @param holder 待导入的配方
     * @return 该配方是否应列入导入目录
     */
    public static boolean canImport(RecipeManager manager, RecipeHolder<?> holder) {
        return canImport(holder) || RecipeOverrideManager.hasImportSource(manager, holder);
    }

    @Nullable
    private static RecipeEditorType registeredType(RecipeHolder<?> holder) {
        var recipe = holder.value();
        return RecipeEditorTypes.get(BuiltInRegistries.RECIPE_SERIALIZER.getKey(recipe.getSerializer()))
                .or(() -> RecipeEditorTypes.get(BuiltInRegistries.RECIPE_TYPE.getKey(recipe.getType()))).orElse(null);
    }

    private static Stream<RecipeImportHandler> handlersFor(@Nullable RecipeEditorType registered) {
        var preferred = registered == null ? null : registered.importHandler();
        var modules = Stream.concat(RecipeEditorTypes.importHandlers().stream(), HANDLERS.stream());
        // 同一序列化器可对应多个工作站。已绑定的模块先处理，原版继承类型最后匹配。
        var specialized = Stream.concat(Stream.ofNullable(preferred), modules)
                .filter(handler -> handler != VANILLA_HANDLER).distinct();
        return Stream.concat(specialized, Stream.of(VANILLA_HANDLER));
    }

    public static String recipeTypeName(RecipeHolder<?> holder) {
        return holder == null ? "" : recipeTypeName(holder.value());
    }

    /**
     * 导入世界中已加载的配方，优先复制生成该配方的工程条目。
     *
     * @param manager 当前世界的配方管理器
     * @param holder 已加载的配方
     * @param provider 配方所属世界的注册表
     * @return 可独立编辑的条目或导入失败的原因
     */
    public static RecipeImportResult importHolder(RecipeManager manager, RecipeHolder<?> holder, HolderLookup.Provider provider) {
        var source = RecipeOverrideManager.copyImportSource(manager, holder, provider);
        return source == null ? importHolder(holder, provider) : success(source);
    }

    /**
     * 按注册的工作站类型导入配方，模组专用处理器优先。
     *
     * @param holder 包含标识和原生配方的条目
     * @param provider 配方所属世界的注册表
     * @return 导入的项目条目或失败原因
     */
    public static RecipeImportResult importHolder(RecipeHolder<?> holder, HolderLookup.Provider provider) {
        var registered = registeredType(holder);
        var handlers = handlersFor(registered).filter(handler -> handler.canImport(holder)).iterator();
        if (!handlers.hasNext() && registered == null) {
            return RecipeImportResult.failure("viscript_recipe.editor.import_recipe.error.unsupported_type", recipeTypeName(holder));
        }
        var ops = RegistryOps.create(JsonOps.INSTANCE, provider);
        var source = encodeForImport(holder, provider, ops);
        var editorType = registered == null ? NativeRecipeData.ID : registered.id();
        Component failure = Component.translatable("viscript_recipe.editor.import_recipe.error.codec", holder.id().toString());
        while (handlers.hasNext()) {
            try {
                var result = handlers.next().tryImport(holder, provider);
                if (result == null) continue;
                if (result.successful()) {
                    editorType = result.entry().getType();
                    if (result.entries().size() > 1) {
                        for (var part : result.entries()) part.compile(provider);
                        return result;
                    }
                    var rebuilt = result.entry().compile(provider);
                    if (rebuilt != null && rebuilt.getSerializer() == holder.value().getSerializer()) {
                        var rebuiltHolder = new RecipeHolder<>(holder.id(), rebuilt);
                        if (source == null || RecipeDefinitionComparison.matches(source, encodeForImport(rebuiltHolder, provider, ops))) {
                            return result;
                        }
                    }
                } else {
                    failure = result.message();
                }
            } catch (RecipeImportException exception) {
                failure = exception.component();
            } catch (RuntimeException exception) {
                ViScriptRecipe.LOGGER.debug("Cannot represent recipe {} in its visual editor", holder.id(), exception);
            }
            // 已识别的专用配方应保留原生行为，不能再按其原版父类重建。
            break;
        }
        if (source != null) {
            var data = new NativeRecipeData();
            data.setDefinition(RECIPE_JSON.toJson(source));
            try {
                data.compile(editorType, provider);
                return success(baseEntry(holder.id(), editorType).setData(data));
            } catch (RuntimeException exception) {
                ViScriptRecipe.LOGGER.warn("Could not reopen the native definition of recipe {}", holder.id(), exception);
            }
        }
        return RecipeImportResult.failure(failure);
    }

    @Nullable
    static JsonElement encodeForImport(RecipeHolder<?> holder, HolderLookup.Provider provider, RegistryOps<JsonElement> ops) {
        try {
            var encoder = RecipeCompatibility.snapshotEncoder(holder);
            if (encoder != null) return NbtOps.INSTANCE.convertTo(JsonOps.INSTANCE, encoder.encode(provider, holder));
            return Recipe.CODEC.encodeStart(ops, holder.value()).result().orElse(null);
        } catch (RuntimeException exception) {
            // 部分动态配方仅提供运行时表示，由模块的专用导入器处理。
            ViScriptRecipe.LOGGER.debug("Recipe serializer {} could not write its definition", holder.value().getSerializer(), exception);
            return null;
        }
    }

    public static RecipeImportResult success(RecipeEntry entry) {
        return RecipeImportResult.success(entry, imported(entry));
    }

    private static Component imported(RecipeEntry entry) {
        return Component.translatable(
                "viscript_recipe.editor.import_recipe.success",
                String.valueOf(entry.getRecipeId()),
                RecipeEditorTypes.get(entry.getType())
                        .map(RecipeEditorType::displayName)
                        .orElseGet(() -> Component.literal(entry.getType().toString()))
        );
    }

    private static RecipeEntry importShaped(ResourceLocation id, ShapedRecipe recipe, HolderLookup.Provider provider) throws RecipeImportException {
        if (recipe.getWidth() > 3 || recipe.getHeight() > 3) {
            throw new RecipeImportException("viscript_recipe.editor.import_recipe.error.shaped_too_large", recipe.getWidth(), recipe.getHeight());
        }
        var shapedPattern = importShapedPattern(recipe.getIngredients(), recipe.getWidth(), recipe.getHeight());
        var data = new ShapedCraftingRecipeData()
                .setGroup(recipe.getGroup()).setCategory(recipe.category())
                .setShowNotification(recipe.showNotification())
                .setPattern(shapedPattern.pattern())
                .setKey(shapedPattern.key())
                .setRemainders(defaultRemainders(recipe.getWidth() * recipe.getHeight()))
                .setResult(copyResult(recipe, provider));
        return baseEntry(id, RecipeEditorTypes.CRAFTING_SHAPED).setData(data);
    }

    private static RecipeEntry importShapeless(ResourceLocation id, ShapelessRecipe recipe, HolderLookup.Provider provider) throws RecipeImportException {
        var ingredients = new ArrayList<RecipeIngredient>();
        for (var ingredient : recipe.getIngredients()) {
            if (!ingredient.isEmpty()) {
                ingredients.add(importIngredient(ingredient));
            }
        }
        if (ingredients.size() > 9) {
            throw new RecipeImportException("viscript_recipe.editor.import_recipe.error.too_many_ingredients", ingredients.size(), 9);
        }
        var data = new ShapelessCraftingRecipeData()
                .setGroup(recipe.getGroup()).setCategory(recipe.category())
                .setShowNotification(recipe.showNotification())
                .setIngredients(ingredients)
                .setResult(copyResult(recipe, provider));
        return baseEntry(id, RecipeEditorTypes.CRAFTING_SHAPELESS).setData(data);
    }

    private static RecipeEntry importCooking(ResourceLocation id, AbstractCookingRecipe recipe, HolderLookup.Provider provider) throws RecipeImportException {
        var type = cookingEditorType(recipe);
        if (type == null) {
            throw new RecipeImportException("viscript_recipe.editor.import_recipe.error.unsupported_type", recipeTypeName(recipe));
        }
        var ingredients = recipe.getIngredients();
        if (ingredients.isEmpty()) {
            throw new RecipeImportException("viscript_recipe.editor.import_recipe.error.empty_ingredient");
        }
        var data = new CookingRecipeData()
                .setGroup(recipe.getGroup()).setCategory(recipe.category())
                .setIngredient(importIngredient(ingredients.getFirst()))
                .setResult(copyResult(recipe, provider))
                .setExperience(recipe.getExperience())
                .setCookingTime(Math.max(1, recipe.getCookingTime()));
        return baseEntry(id, type).setData(data);
    }

    @Nullable
    private static ResourceLocation cookingEditorType(AbstractCookingRecipe recipe) {
        if (recipe instanceof SmeltingRecipe || recipe.getType() == RecipeType.SMELTING) {
            return RecipeEditorTypes.SMELTING;
        }
        if (recipe instanceof BlastingRecipe || recipe.getType() == RecipeType.BLASTING) {
            return RecipeEditorTypes.BLASTING;
        }
        if (recipe instanceof SmokingRecipe || recipe.getType() == RecipeType.SMOKING) {
            return RecipeEditorTypes.SMOKING;
        }
        if (recipe instanceof CampfireCookingRecipe || recipe.getType() == RecipeType.CAMPFIRE_COOKING) {
            return RecipeEditorTypes.CAMPFIRE_COOKING;
        }
        return null;
    }

    private static RecipeEntry importStonecutting(ResourceLocation id, StonecutterRecipe recipe, HolderLookup.Provider provider) throws RecipeImportException {
        var ingredients = recipe.getIngredients();
        if (ingredients.isEmpty()) {
            throw new RecipeImportException("viscript_recipe.editor.import_recipe.error.empty_ingredient");
        }
        var data = new StonecuttingRecipeData()
                .setGroup(recipe.getGroup())
                .setShowNotification(recipe.showNotification())
                .setIngredient(importIngredient(ingredients.getFirst()))
                .setResult(copyResult(recipe, provider));
        return baseEntry(id, RecipeEditorTypes.STONECUTTING).setData(data);
    }

    private static RecipeEntry importSmithingTransform(ResourceLocation id, SmithingTransformRecipe recipe) throws RecipeImportException {
        var data = new SmithingTransformRecipeData()
                .setShowNotification(recipe.showNotification())
                .setTemplate(importIngredient(recipe.template))
                .setBase(importIngredient(recipe.base))
                .setAddition(importIngredient(recipe.addition))
                .setResult(copyStack(recipe.result));
        return baseEntry(id, RecipeEditorTypes.SMITHING_TRANSFORM).setData(data);
    }

    public static ImportedShapedPattern importShapedPattern(List<Ingredient> ingredients, int width, int height) throws RecipeImportException {
        var ingredientSymbols = new LinkedHashMap<String, Character>();
        var key = new ArrayList<ShapedKeyEntry>();
        var pattern = new ArrayList<String>();
        var symbolIndex = 0;
        for (int row = 0; row < height; row++) {
            var builder = new StringBuilder();
            for (int col = 0; col < width; col++) {
                var ingredient = ingredientAt(ingredients, col + row * width);
                if (ingredient.isEmpty()) {
                    builder.append(' ');
                    continue;
                }
                var imported = importIngredient(ingredient);
                var keyString = ingredientKey(imported);
                var symbol = ingredientSymbols.get(keyString);
                if (symbol == null) {
                    if (symbolIndex >= SHAPED_SYMBOLS.length) {
                        throw new RecipeImportException("viscript_recipe.editor.import_recipe.error.too_many_ingredients", symbolIndex + 1, SHAPED_SYMBOLS.length);
                    }
                    symbol = SHAPED_SYMBOLS[symbolIndex++];
                    ingredientSymbols.put(keyString, symbol);
                    key.add(ShapedKeyEntry.of(symbol, imported));
                }
                builder.append(symbol);
            }
            pattern.add(builder.toString());
        }
        return new ImportedShapedPattern(pattern, key);
    }

    private static Ingredient ingredientAt(List<Ingredient> ingredients, int index) {
        if (index < 0 || index >= ingredients.size()) {
            return Ingredient.EMPTY;
        }
        var ingredient = ingredients.get(index);
        return ingredient == null ? Ingredient.EMPTY : ingredient;
    }

    public static RecipeIngredient importIngredient(Ingredient ingredient) throws RecipeImportException {
        if (ingredient == null || ingredient.isEmpty()) {
            throw new RecipeImportException("viscript_recipe.editor.import_recipe.error.empty_ingredient");
        }
        if (!ingredient.isCustom() && ingredient.getValues().length == 1) {
            var value = ingredient.getValues()[0];
            if (value instanceof Ingredient.ItemValue(ItemStack item)) return RecipeIngredient.item(item.copyWithCount(1));
            if (value instanceof Ingredient.TagValue(TagKey<Item> tag)) return RecipeIngredient.tag(tag.location());
        }
        if (ingredient.getCustomIngredient() instanceof ComponentStackIngredient component) {
            return RecipeIngredient.item(component.getItems().findFirst().orElseThrow());
        }
        return RecipeIngredient.of().setKind(IngredientValueKind.NATIVE)
                .setNativeJson(NativeIngredientData.encode(ingredient, Platform.getFrozenRegistry()));
    }

    /**
     * 为支持逐项编辑候选的工作站拆分“任一满足”的分支，其他条件按原生语义保存。
     *
     * @param ingredient 原生材料或空槽
     * @return 可编辑的候选材料列表
     * @throws RecipeImportException 原料条件无法编码时抛出
     */
    public static List<RecipeIngredient> importAlternatives(Ingredient ingredient) throws RecipeImportException {
        var alternatives = new ArrayList<RecipeIngredient>();
        if (ingredient == null || ingredient.isEmpty()) return alternatives;
        if (ingredient.getCustomIngredient() instanceof CompoundIngredient compound) {
            for (var child : compound.children()) alternatives.addAll(importAlternatives(child));
        } else if (!ingredient.isCustom()) {
            for (var value : ingredient.getValues()) {
                alternatives.add(importIngredient(Ingredient.fromValues(Stream.of(value))));
            }
        } else {
            alternatives.add(importIngredient(ingredient));
        }
        return alternatives;
    }

    public static List<RecipeIngredient> importIngredientList(List<Ingredient> ingredients, int max) throws RecipeImportException {
        var imported = new ArrayList<RecipeIngredient>();
        if (ingredients == null) {
            return imported;
        }
        if (ingredients.size() > max) {
            throw new RecipeImportException("viscript_recipe.editor.import_recipe.error.too_many_ingredients", ingredients.size(), max);
        }
        for (var ingredient : ingredients) {
            if (ingredient != null && !ingredient.isEmpty()) {
                imported.add(importIngredient(ingredient));
            }
        }
        return imported;
    }

    public static RecipeIngredient importItemStacks(List<ItemStack> stacks) throws RecipeImportException {
        if (stacks == null) throw new RecipeImportException("viscript_recipe.editor.import_recipe.error.empty_ingredient");
        var alternatives = stacks.stream().filter(stack -> stack != null && !stack.isEmpty())
                .map(stack -> RecipeIngredient.item(stack.copyWithCount(1)).compile()).toArray(Ingredient[]::new);
        return importIngredient(CompoundIngredient.of(alternatives));
    }

    public static RecipeEntry baseEntry(ResourceLocation id, ResourceLocation type) {
        return new RecipeEntry()
                .setEnabled(true)
                .setRecipeId(id)
                .setType(type);
    }

    public static ItemStack copyResult(Recipe<?> recipe, HolderLookup.Provider provider) {
        return copyStack(recipe.getResultItem(provider));
    }

    public static ItemStack copyStack(ItemStack stack) {
        return stack == null || stack.isEmpty() || stack.is(Items.AIR) ? ItemStack.EMPTY : stack.copy();
    }

    private static List<CraftingRemainderRule> defaultRemainders(int count) {
        var remainders = new ArrayList<CraftingRemainderRule>();
        for (int i = 0; i < count; i++) {
            remainders.add(CraftingRemainderRule.defaultRule());
        }
        return remainders;
    }

    public static String ingredientKey(RecipeIngredient ingredient) {
        return switch (ingredient.getKind()) {
            case ITEM -> ingredient.getItem().isEmpty() ? "empty" :
                    "item:" + ItemStack.hashItemAndComponents(ingredient.getItem());
            case TAG -> "tag:" + ingredient.getTag();
            case ITEM_ABILITY -> "item_ability:" + ingredient.getItemAbility();
            case NATIVE -> "native:" + ingredient.getNativeJson();
        };
    }

    private static String recipeTypeName(Recipe<?> recipe) {
        var typeId = BuiltInRegistries.RECIPE_TYPE.getKey(recipe.getType());
        var serializerId = BuiltInRegistries.RECIPE_SERIALIZER.getKey(recipe.getSerializer());
        if (typeId != null) {
            return typeId + " / " + serializerId;
        }
        return String.valueOf(serializerId);
    }

    public record ImportedShapedPattern(List<String> pattern, List<ShapedKeyEntry> key) {
    }
}
