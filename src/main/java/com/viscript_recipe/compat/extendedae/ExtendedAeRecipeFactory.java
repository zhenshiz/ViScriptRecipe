package com.viscript_recipe.compat.extendedae;

import com.glodblock.github.extendedae.recipe.CircuitCutterRecipe;
import com.glodblock.github.extendedae.recipe.CrystalAssemblerRecipe;
import com.glodblock.github.extendedae.recipe.CrystalFixerRecipe;
import com.glodblock.github.glodium.recipe.stack.IngredientStack;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.viscript_recipe.compat.extendedae.data.ExtendedAeRecipeData;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Recipe;
import net.neoforged.neoforge.fluids.crafting.DataComponentFluidIngredient;
import net.neoforged.neoforge.fluids.crafting.FluidIngredient;
import org.jetbrains.annotations.Nullable;

import static com.viscript_recipe.compat.extendedae.ExtendedAeRecipeEditorTypes.*;

/** 从 VSR 字段构造由 ExtendedAE 原生序列化器处理的配方。 */
public final class ExtendedAeRecipeFactory {
    private ExtendedAeRecipeFactory() {}

    public static Recipe<?> compile(ResourceLocation type, ExtendedAeRecipeData data, HolderLookup.Provider provider) {
        var result = data.getResult().copy();
        if (result.isEmpty()) throw new IllegalArgumentException("ExtendedAE recipe requires a result");
        if (type.equals(CRYSTAL_FIXER)) {
            var input = BuiltInRegistries.BLOCK.get(data.getInputBlock());
            if (input.asItem() == Items.AIR || !(result.getItem() instanceof BlockItem block) || result.getCount() != 1
                    || !result.getComponentsPatch().isEmpty()) {
                throw new IllegalArgumentException("Crystal Fixer input and output must be blocks with item forms");
            }
            int chance = data.getChance();
            if (chance < 1 || chance > CrystalFixerRecipe.FULL_CHANCE) throw new IllegalArgumentException("Invalid Crystal Fixer chance");
            return new CrystalFixerRecipe(input, block.getBlock(), singleItem(data, provider), chance);
        }
        ItemStack.CODEC.encodeStart(provider.createSerializationContext(NbtOps.INSTANCE), result).getOrThrow(IllegalArgumentException::new);
        if (type.equals(CRYSTAL_ASSEMBLER)) {
            var items = data.getItems().stream().filter(item -> !item.isEmpty()).map(item -> compileItem(item, provider)).toList();
            if (items.size() > ASSEMBLER_SLOTS) throw new IllegalArgumentException("Crystal Assembler has nine item slots");
            return new CrystalAssemblerRecipe(result, items, compileFluid(data, provider));
        }
        if (type.equals(CIRCUIT_CUTTER)) return new CircuitCutterRecipe(result, singleItem(data, provider));
        throw new IllegalArgumentException("Unknown ExtendedAE recipe type: " + type);
    }

    public static FluidIngredient decodeFluid(String definition, HolderLookup.Provider provider) {
        return FluidIngredient.CODEC.parse(provider.createSerializationContext(JsonOps.INSTANCE), JsonParser.parseString(definition))
                .getOrThrow(IllegalArgumentException::new);
    }

    private static IngredientStack.Item singleItem(ExtendedAeRecipeData data, HolderLookup.Provider provider) {
        if (data.getItems().size() != 1) throw new IllegalArgumentException("ExtendedAE recipe requires one item ingredient");
        return compileItem(data.getItems().getFirst(), provider);
    }

    private static IngredientStack.Item compileItem(ExtendedAeRecipeData.ItemInput item, HolderLookup.Provider provider) {
        var ingredient = item.getIngredient().compile(provider);
        if (ingredient.isEmpty() || item.getAmount() < 1) throw new IllegalArgumentException("Invalid ExtendedAE item ingredient");
        return IngredientStack.of(ingredient, item.getAmount());
    }

    private static @Nullable IngredientStack.Fluid compileFluid(ExtendedAeRecipeData data, HolderLookup.Provider provider) {
        var fluid = data.getFluid();
        if (!data.getNativeFluid().isBlank()) {
            return IngredientStack.of(decodeFluid(data.getNativeFluid(), provider), Math.max(1, fluid.getAmount()));
        }
        if (fluid.isEmpty()) return null;
        var ingredient = switch (fluid.getKind()) {
            case NATIVE -> fluid.decodeNative(provider);
            case TAG -> FluidIngredient.tag(TagKey.create(Registries.FLUID, fluid.getTag()));
            case FLUID -> fluid.getFluid().getComponents().isEmpty() ? FluidIngredient.single(fluid.getFluid())
                    : DataComponentFluidIngredient.of(false, fluid.getFluid());
        };
        return IngredientStack.of(ingredient, fluid.getAmount());
    }
}
