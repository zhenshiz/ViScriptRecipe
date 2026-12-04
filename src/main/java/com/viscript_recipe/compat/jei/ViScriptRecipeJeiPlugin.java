package com.viscript_recipe.compat.jei;

import com.viscript_recipe.Config;
import com.viscript_recipe.ViScriptRecipe;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.registration.IAdvancedRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;
import org.apache.maven.artifact.versioning.DefaultArtifactVersion;

@JeiPlugin
public final class ViScriptRecipeJeiPlugin implements IModPlugin {
    @Override
    public ResourceLocation getPluginUid() {
        return ViScriptRecipe.id("jei_plugin");
    }

    @Override
    public void registerAdvanced(IAdvancedRegistration registration) {
        var version = ModList.get().getModContainerById("jei").orElseThrow().getModInfo().getVersion();
        if (version.compareTo(new DefaultArtifactVersion("19.27.0")) >= 0) {
            RecipeSourceButton.register(registration);
        }
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime jeiRuntime) {
        RecipeDeltaJeiSynchronizer.onRuntimeAvailable(jeiRuntime);
        JeiShowcaseModeState.setRuntimeApplier(() ->
                JeiRecipeCompatibility.applyShowcaseFilters(jeiRuntime, JeiShowcaseModeState.isShowcaseOnly()));
        JeiShowcaseModeState.updateFromLocalConfig(localShowcaseMode());
    }

    @Override
    public void onRuntimeUnavailable() {
        RecipeDeltaJeiSynchronizer.onRuntimeUnavailable();
        JeiShowcaseModeState.clearRuntimeApplier();
    }

    private static boolean localShowcaseMode() {
        try {
            return Config.SHOWCASE_ONLY_VISCRIPT_RECIPES.get();
        } catch (RuntimeException e) {
            return false;
        }
    }
}
