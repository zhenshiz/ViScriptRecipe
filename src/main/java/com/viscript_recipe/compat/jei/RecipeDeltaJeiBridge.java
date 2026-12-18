package com.viscript_recipe.compat.jei;

import com.viscript_recipe.IModModule;
import com.viscript_recipe.ViScriptRecipe;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Recipe;

import java.util.Map;
import java.util.Set;

/** Keeps optional JEI classes out of the recipe synchronization and RPC layers. */
public final class RecipeDeltaJeiBridge {
    private static final String JEI = "jei";

    private RecipeDeltaJeiBridge() {
    }

    public static void registerCompatibility(IModModule module) {
        if (ViScriptRecipe.isModLoaded(JEI)) {
            module.registerJeiCompatibility(new JeiRecipeCompatibility.Registration());
        }
    }

    public static void applyDelta(
            long revision,
            Set<ResourceLocation> affectedRecipeIds,
            Map<ResourceLocation, Recipe<?>> oldRecipes,
            Map<ResourceLocation, Recipe<?>> newRecipes,
            Map<ResourceLocation, ResourceLocation> oldEditorTypes,
            Map<ResourceLocation, ResourceLocation> newEditorTypes
    ) {
        if (!ViScriptRecipe.isModLoaded(JEI)) {
            return;
        }
        RecipeDeltaJeiSynchronizer.applyDelta(
                revision,
                affectedRecipeIds,
                oldRecipes,
                newRecipes,
                oldEditorTypes,
                newEditorTypes
        );
    }

    public static void applyBaseline() {
        if (ViScriptRecipe.isModLoaded(JEI)) {
            RecipeDeltaJeiSynchronizer.applyBaseline();
        }
    }
}
