package com.viscript_recipe.compat.advanced_ae;

import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import com.mojang.serialization.JsonOps;
import com.viscript_lib.util.item.ViScriptItemStack;
import com.viscript_recipe.compat.advanced_ae.data.ReactionChamberRecipeData;
import com.viscript_recipe.data.FluidIngredientData;
import com.viscript_recipe.data.NativeIngredientData;
import com.viscript_recipe.recipe.importer.RecipeImportException;
import com.viscript_recipe.recipe.importer.RecipeImportHandler;
import com.viscript_recipe.recipe.importer.RecipeImportResult;
import com.viscript_recipe.recipe.importer.RecipeImporter;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.crafting.FluidIngredient;
import net.neoforged.neoforge.fluids.crafting.SingleFluidIngredient;
import net.neoforged.neoforge.fluids.crafting.TagFluidIngredient;
import net.pedroksl.advanced_ae.recipes.ReactionChamberRecipe;

import static com.viscript_recipe.compat.advanced_ae.AdvancedAeRecipeEditorTypes.REACTION;
import static com.viscript_recipe.compat.advanced_ae.AdvancedAeRecipeEditorTypes.key;
import static com.viscript_recipe.compat.advanced_ae.data.ReactionChamberRecipeData.ITEM_SLOTS;

public final class AdvancedAeRecipeImporter implements RecipeImportHandler {
    static final AdvancedAeRecipeImporter INSTANCE = new AdvancedAeRecipeImporter();

    private AdvancedAeRecipeImporter() {}

    @Override
    public boolean canImport(RecipeHolder<?> holder) {
        return holder != null && holder.value() instanceof ReactionChamberRecipe;
    }

    @Override
    public RecipeImportResult tryImport(RecipeHolder<?> holder, HolderLookup.Provider provider) throws RecipeImportException {
        if (holder == null || !(holder.value() instanceof ReactionChamberRecipe recipe)) return null;
        var data = new ReactionChamberRecipeData().setEnergy(recipe.getEnergy());
        for (var item : recipe.getInputs()) {
            if (item.isEmpty()) continue;
            data.getItemInputs().add(new ReactionChamberRecipeData.ItemInput()
                    .setIngredient(NativeIngredientData.from(item.getIngredient(), provider)).setAmount(item.getAmount()));
        }
        if (data.getItemInputs().size() > ITEM_SLOTS) {
            throw new RecipeImportException("viscript_recipe.editor.import_recipe.error.too_many_ingredients", data.getItemInputs().size(), ITEM_SLOTS);
        }
        var fluid = recipe.getFluid();
        switch (fluid.getIngredient()) {
            case SingleFluidIngredient single -> data.setFluidInput(FluidIngredientData.fluid(new FluidStack(single.fluid(), fluid.getAmount())));
            case TagFluidIngredient tag -> data.setFluidInput(FluidIngredientData.tag(tag.tag().location()).setAmount(fluid.getAmount()));
            default -> {
                var encoded = FluidIngredient.CODEC.encodeStart(provider.createSerializationContext(JsonOps.INSTANCE), fluid.getIngredient()).getOrThrow();
                data.setNativeFluid(encoded.toString()).setNativeFluidAmount(fluid.getAmount());
            }
        }
        long amount = recipe.output.amount();
        if (amount < 1 || amount > Integer.MAX_VALUE) throw new RecipeImportException(key("invalid_output"));
        switch (recipe.output.what()) {
            case AEItemKey item -> data.setItemOutput(new ViScriptItemStack(item.toStack((int) amount)));
            case AEFluidKey output -> data.setFluidResult(true).setFluidOutput(output.toStack((int) amount));
            default -> throw new RecipeImportException(key("invalid_output"));
        }
        return RecipeImporter.success(RecipeImporter.baseEntry(holder.id(), REACTION).setData(data));
    }
}
