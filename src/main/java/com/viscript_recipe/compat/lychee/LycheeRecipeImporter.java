package com.viscript_recipe.compat.lychee;

import com.viscript_recipe.compat.lychee.data.LycheeRecipeData;
import com.viscript_recipe.recipe.importer.RecipeImportHandler;
import com.viscript_recipe.recipe.importer.RecipeImportResult;
import com.viscript_recipe.recipe.importer.RecipeImporter;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Recipe;
import snownee.lychee.core.recipe.ILycheeRecipe;

/** 通过 Lychee 的序列化器导入配方，包括扩展原版合成分类的高级有序合成。 */
public final class LycheeRecipeImporter implements RecipeImportHandler {
    public static final LycheeRecipeImporter INSTANCE = new LycheeRecipeImporter();

    private LycheeRecipeImporter() {
    }

    @Override
    public boolean canImport(Recipe<?> recipe) {
        if (!(recipe instanceof ILycheeRecipe<?>)) {
            return false;
        }
        ResourceLocation type = LycheeRecipeFactory.type(recipe);
        return LycheeRecipeEditorTypes.MOD_ID.equals(type.getNamespace())
                && LycheeRecipeEditorTypes.TYPES.contains(type.getPath());
    }

    @Override
    public RecipeImportResult tryImport(Recipe<?> recipe, HolderLookup.Provider provider) {
        if (!canImport(recipe)) {
            return null;
        }
        return RecipeImporter.success(RecipeImporter.baseEntry(recipe.getId(), LycheeRecipeFactory.type(recipe))
                .setData(new LycheeRecipeData().setRecipeJson(LycheeRecipeFactory.encode(recipe))));
    }
}
