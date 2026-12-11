package com.viscript_recipe.compat.advanced_ae;

import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegister;
import com.viscript_recipe.IModModule;
import com.viscript_recipe.compat.advanced_ae.canvas.ReactionChamberCanvas;
import com.viscript_recipe.compat.advanced_ae.data.ReactionChamberRecipeData;
import com.viscript_recipe.compat.jei.JeiRecipeCompatibility;
import com.viscript_recipe.data.RecipeEditorCategory;
import com.viscript_recipe.data.RecipeEditorType;
import com.viscript_recipe.recipe.RecipeCompatibility;
import com.viscript_recipe.recipe.importer.RecipeImportHandler;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.pedroksl.advanced_ae.recipes.ReactionChamberRecipe;

import java.util.stream.Stream;

/** 注册 AdvancedAE 的反应仓配方编辑器。 */
@LDLRegister(registry = IModModule.ID, name = AdvancedAeRecipeEditorTypes.MOD_ID, modID = AdvancedAeRecipeEditorTypes.MOD_ID)
public final class AdvancedAeRecipeEditorTypes implements IModModule {
    public static final String MOD_ID = "advanced_ae";
    public static final ResourceLocation REACTION = ResourceLocation.fromNamespaceAndPath(MOD_ID, "reaction");
    public static final ResourceLocation CHAMBER = ResourceLocation.fromNamespaceAndPath(MOD_ID, "reaction_chamber");

    @Override
    public RecipeImportHandler importHandler() {
        return AdvancedAeRecipeImporter.INSTANCE;
    }

    @Override
    public void registerEditorTypes() {
        var title = CHAMBER.toLanguageKey("block");
        registerCategory(RecipeEditorCategory.of(CHAMBER, title, MOD_ID, CHAMBER, CHAMBER));
        registerEditorType(RecipeEditorType.of(REACTION, CHAMBER, title, ReactionChamberRecipeData.class, ReactionChamberCanvas.class));
    }

    @Override
    public void registerJeiCompatibility(JeiRecipeCompatibility.Registration registration) {
        registration.mapCategory(type -> REACTION.equals(type) ? CHAMBER : null);
        // JEI 的分类持有配方对象，重建时由 AdvancedAE 从当前 RecipeManager 读取。
        registration.rebuildWhen(delta -> Stream.concat(delta.oldRecipes().values().stream(), delta.newRecipes().values().stream())
                .anyMatch(holder -> holder.value() instanceof ReactionChamberRecipe) ? "the AdvancedAE reaction chamber recipes changed" : null);
    }

    @Override
    public void registerRuntime(IEventBus modEventBus) {
        NeoForge.EVENT_BUS.addListener(AdvancedAeRecipeRuntime::onDatapackSync);
    }

    @Override
    public void registerRecipeCompatibility(RecipeCompatibility.Registration registration) {
        registration.afterServerReload(AdvancedAeRecipeRuntime::refresh);
    }

    public static String key(String path) {
        return "viscript_recipe.editor.advanced_ae." + path;
    }
}
