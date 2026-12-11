package com.viscript_recipe.compat.extendedae;

import com.glodblock.github.extendedae.recipe.CircuitCutterRecipe;
import com.glodblock.github.extendedae.recipe.CrystalAssemblerRecipe;
import com.glodblock.github.extendedae.recipe.CrystalFixerRecipe;
import com.glodblock.github.glodium.recipe.stack.IngredientStack;
import com.mojang.serialization.JsonOps;
import com.viscript_recipe.compat.extendedae.data.ExtendedAeRecipeData;
import com.viscript_recipe.data.FluidIngredientData;
import com.viscript_recipe.data.NativeIngredientData;
import com.viscript_recipe.recipe.importer.RecipeImportException;
import com.viscript_recipe.recipe.importer.RecipeImportHandler;
import com.viscript_recipe.recipe.importer.RecipeImportResult;
import com.viscript_recipe.recipe.importer.RecipeImporter;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.crafting.FluidIngredient;
import net.neoforged.neoforge.fluids.crafting.SingleFluidIngredient;
import net.neoforged.neoforge.fluids.crafting.TagFluidIngredient;

import static com.viscript_recipe.compat.extendedae.ExtendedAeRecipeEditorTypes.*;

public final class ExtendedAeRecipeImporter implements RecipeImportHandler {
    public static final ExtendedAeRecipeImporter INSTANCE = new ExtendedAeRecipeImporter();

    private ExtendedAeRecipeImporter() {}

    @Override
    public boolean canImport(RecipeHolder<?> holder) {
        return holder != null && switch (holder.value()) {
            case CircuitCutterRecipe ignored -> true;
            case CrystalAssemblerRecipe ignored -> true;
            case CrystalFixerRecipe ignored -> true;
            default -> false;
        };
    }

    @Override
    public RecipeImportResult tryImport(RecipeHolder<?> holder, HolderLookup.Provider provider) throws RecipeImportException {
        if (!canImport(holder)) return null;
        var recipe = holder.value();
        var data = new ExtendedAeRecipeData().setResult(recipe.getResultItem(provider).copy());
        var type = switch (recipe) {
            case CircuitCutterRecipe cutter -> {
                data.getItems().add(item(cutter.getInput(), provider));
                yield CIRCUIT_CUTTER;
            }
            case CrystalAssemblerRecipe assembler -> {
                for (var input : assembler.getInputs()) {
                    if (!input.isEmpty()) data.getItems().add(item(input, provider));
                }
                if (data.getItems().size() > ASSEMBLER_SLOTS) {
                    throw new RecipeImportException("viscript_recipe.editor.import_recipe.error.too_many_ingredients", data.getItems().size(), ASSEMBLER_SLOTS);
                }
                var fluid = assembler.getFluid();
                if (fluid != null) importFluid(data, fluid, provider);
                yield CRYSTAL_ASSEMBLER;
            }
            case CrystalFixerRecipe fixer -> {
                data.getItems().add(item(fixer.getFuel(), provider));
                data.setInputBlock(BuiltInRegistries.BLOCK.getKey(fixer.getInput()))
                        .setChance((int) Math.round(fixer.getChance() * CrystalFixerRecipe.FULL_CHANCE));
                yield CRYSTAL_FIXER;
            }
            default -> throw new IllegalStateException("Unsupported ExtendedAE recipe");
        };
        return RecipeImporter.success(RecipeImporter.baseEntry(holder.id(), type).setData(data));
    }

    private static ExtendedAeRecipeData.ItemInput item(IngredientStack.Item stack, HolderLookup.Provider provider) throws RecipeImportException {
        return new ExtendedAeRecipeData.ItemInput().setIngredient(NativeIngredientData.from(stack.getIngredient(), provider))
                .setAmount(stack.getAmount());
    }

    private static void importFluid(ExtendedAeRecipeData data, IngredientStack.Fluid fluid, HolderLookup.Provider provider) {
        int amount = fluid.getAmount();
        switch (fluid.getIngredient()) {
            case SingleFluidIngredient single -> data.setFluid(FluidIngredientData.fluid(new FluidStack(single.fluid(), amount)));
            case TagFluidIngredient tag -> data.setFluid(FluidIngredientData.tag(tag.tag().location()).setAmount(amount));
            default -> {
                var encoded = FluidIngredient.CODEC.encodeStart(provider.createSerializationContext(JsonOps.INSTANCE), fluid.getIngredient()).getOrThrow();
                data.setNativeFluid(encoded.toString()).setFluid(FluidIngredientData.of().setAmount(amount));
            }
        }
    }
}
