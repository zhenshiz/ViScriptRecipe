package com.viscript_recipe.compat.cucumber;

import com.blakebr0.cucumber.crafting.ingredient.IngredientWithCount;
import com.viscript_recipe.data.IngredientValueKind;
import com.viscript_recipe.data.RecipeIngredient;
import com.viscript_recipe.mixin.CucumberIngredientAccessor;
import com.viscript_recipe.recipe.importer.RecipeImportException;
import com.viscript_recipe.recipe.importer.RecipeImporter;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.common.crafting.CompoundIngredient;

import java.util.Arrays;
import java.util.stream.Stream;

/** 合成拓展和神秘农业使用的带数量材料。 */
public final class CucumberIngredients {
    private CucumberIngredients() {}

    /**
     * 分别保存匹配条件与消耗数量，保留标签及其全部候选。
     *
     * @param ingredient 模组返回的材料
     * @param count 配方在此槽要求的数量
     * @return 可编辑的带数量材料
     * @throws RecipeImportException 无法读取材料条件时抛出
     */
    public static RecipeIngredient read(Ingredient ingredient, int count) throws RecipeImportException {
        if (ingredient.getCustomIngredient() instanceof CucumberIngredientAccessor counted) {
            ingredient = Ingredient.fromValues(Arrays.stream(counted.viscriptRecipe$getValues()));
        }
        return RecipeImporter.importIngredient(ingredient).setCount(count);
    }

    /**
     * 使用 Cucumber 的原生候选值和数量重建材料。
     *
     * @param data 非空的材料数据
     * @return 对应的带数量材料
     */
    public static IngredientWithCount compile(RecipeIngredient data) {
        var values = data.getKind() == IngredientValueKind.ITEM
                ? new Ingredient.Value[]{new Ingredient.ItemValue(data.getItem().copyWithCount(1))}
                : values(data.compile()).toArray(Ingredient.Value[]::new);
        return new IngredientWithCount(values, data.getCount());
    }

    private static Stream<Ingredient.Value> values(Ingredient ingredient) {
        if (ingredient.getCustomIngredient() instanceof CompoundIngredient choices) {
            return choices.children().stream().flatMap(CucumberIngredients::values);
        }
        if (ingredient.isCustom()) throw new IllegalArgumentException("Cucumber counted ingredients require item or tag values");
        return Arrays.stream(ingredient.getValues());
    }
}
