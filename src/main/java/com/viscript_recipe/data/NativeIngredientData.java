package com.viscript_recipe.data;

import com.google.gson.JsonParser;
import com.lowdragmc.lowdraglib2.Platform;
import com.lowdragmc.lowdraglib2.syncdata.annotation.Persisted;
import com.mojang.serialization.JsonOps;
import com.viscript_lib.util.ISkipDefaultedSerialize;
import com.viscript_recipe.recipe.importer.RecipeImportException;
import com.viscript_recipe.recipe.importer.RecipeImporter;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.crafting.Ingredient;

/** 普通材料直接编辑；复杂候选和组件条件保留原生 Codec 数据，明确替换后才移除。 */
@Getter
@Setter
@Accessors(chain = true)
public final class NativeIngredientData implements ISkipDefaultedSerialize {
    @Persisted private RecipeIngredient value = RecipeIngredient.empty();
    @Persisted private String customJson = "";

    /**
     * 转换普通材料，或保留复杂材料的完整序列化条件。
     *
     * @param ingredient 原生原料条件
     * @param provider 注册表查询上下文
     * @return 可持久化的原料数据
     * @throws RecipeImportException 普通原料无法映射时抛出
     */
    public static NativeIngredientData from(Ingredient ingredient, HolderLookup.Provider provider) throws RecipeImportException {
        var data = new NativeIngredientData();
        if (ingredient.isEmpty()) return data;
        if (!ingredient.isCustom() && ingredient.getValues().length == 1) data.value = RecipeImporter.importIngredient(ingredient);
        else data.customJson = encode(ingredient, provider);
        return data;
    }

    /**
     * 使用原料注册的编解码器保存全部匹配条件。
     *
     * @param ingredient 要保存的材料
     * @param provider 材料引用的注册表
     * @return 可由原料编解码器读取的 JSON
     * @throws RecipeImportException 注册的编解码器无法写出此材料时抛出
     */
    public static String encode(Ingredient ingredient, HolderLookup.Provider provider) throws RecipeImportException {
        return Ingredient.CODEC.encodeStart(RegistryOps.create(JsonOps.INSTANCE, provider), ingredient)
                .getOrThrow(error -> new RecipeImportException("viscript_recipe.editor.import_recipe.error.unsupported_ingredient")).toString();
    }

    /**
     * 还原原生材料条件，空材料返回原生空原料。
     *
     * @return 编译后的原料条件
     * @throws IllegalStateException 保存的复杂材料无法解码时抛出
     */
    public Ingredient compile() {
        return customJson.isBlank() ? value.compile() : compile(Platform.getFrozenRegistry());
    }

    /**
     * 还原使用指定注册表的材料条件。
     *
     * @param provider 材料条件引用的注册表查询上下文
     * @return 编译后的原料条件
     * @throws IllegalStateException 保存的复杂材料无法解码时抛出
     */
    public Ingredient compile(HolderLookup.Provider provider) {
        return customJson.isBlank() ? value.compile() : decode(customJson, provider);
    }

    static Ingredient decode(String json, HolderLookup.Provider provider) {
        return Ingredient.CODEC.parse(RegistryOps.create(JsonOps.INSTANCE, provider), JsonParser.parseString(json)).getOrThrow();
    }
}
