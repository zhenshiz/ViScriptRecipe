package com.viscript_recipe.mixin;

import net.minecraft.world.item.crafting.Ingredient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.gen.Accessor;

@Pseudo
@Mixin(targets = "com.blakebr0.cucumber.crafting.ingredient.IngredientWithCount", remap = false)
public interface CucumberIngredientAccessor {
    /** @return 带数量材料中原始的物品和标签候选 */
    @Accessor("values")
    Ingredient.Value[] viscriptRecipe$getValues();
}
