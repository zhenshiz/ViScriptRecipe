package com.viscript_recipe.compat.extendedae;

import com.glodblock.github.extendedae.common.tileentities.TileCrystalAssembler;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegister;
import com.viscript_recipe.IModModule;
import com.viscript_recipe.compat.extendedae.canvas.ExtendedAeRecipeCanvas;
import com.viscript_recipe.compat.extendedae.data.ExtendedAeRecipeData;
import com.viscript_recipe.data.RecipeEditorCategory;
import com.viscript_recipe.data.RecipeEditorType;
import com.viscript_recipe.recipe.RecipeCompatibility;
import com.viscript_recipe.recipe.importer.RecipeImportHandler;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;

import java.util.List;

/** 注册 ExtendedAE 同时提供原生配方和 JEI 分类的三种设备。 */
@LDLRegister(registry = IModModule.ID, name = ExtendedAeRecipeEditorTypes.MOD_ID, modID = ExtendedAeRecipeEditorTypes.MOD_ID)
public final class ExtendedAeRecipeEditorTypes implements IModModule {
    public static final String MOD_ID = "extendedae";
    public static final ResourceLocation CIRCUIT_CUTTER = id("circuit_cutter");
    public static final ResourceLocation CRYSTAL_ASSEMBLER = id("crystal_assembler");
    public static final ResourceLocation CRYSTAL_FIXER = id("crystal_fixer");
    public static final int ASSEMBLER_SLOTS = TileCrystalAssembler.SLOTS;

    @Override
    public RecipeImportHandler importHandler() {
        return ExtendedAeRecipeImporter.INSTANCE;
    }

    @Override
    public void registerEditorTypes() {
        for (var type : List.of(CIRCUIT_CUTTER, CRYSTAL_ASSEMBLER, CRYSTAL_FIXER)) {
            var title = type.toLanguageKey("block");
            registerCategory(RecipeEditorCategory.of(type, title, MOD_ID, type, type));
            registerEditorType(RecipeEditorType.of(type, type, title, ExtendedAeRecipeData.class, ExtendedAeRecipeCanvas.class));
        }
    }

    @Override
    public void registerRuntime(IEventBus modEventBus) {
        NeoForge.EVENT_BUS.addListener(ExtendedAeRecipeRuntime::onDatapackSync);
    }

    @Override
    public void registerRecipeCompatibility(RecipeCompatibility.Registration registration) {
        registration.afterServerReload(ExtendedAeRecipeRuntime::refresh);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }

    public static String key(String path) {
        return "viscript_recipe.editor.extendedae." + path;
    }
}
