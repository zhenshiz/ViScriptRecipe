package com.viscript_recipe.compat.advanced_ae.data;

import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import appeng.core.definitions.AEItems;
import com.google.gson.JsonParser;
import com.lowdragmc.lowdraglib2.Platform;
import com.lowdragmc.lowdraglib2.syncdata.annotation.Persisted;
import com.mojang.serialization.JsonOps;
import com.viscript_lib.annotation.ViScriptRegisterAccessors;
import com.viscript_lib.event.RegisterAccessorEvent;
import com.viscript_lib.util.ISkipDefaultedSerialize;
import com.viscript_lib.util.item.ViScriptItemStack;
import com.viscript_recipe.data.FluidIngredientData;
import com.viscript_recipe.data.IVSRecipeData;
import com.viscript_recipe.data.NativeIngredientData;
import com.viscript_recipe.data.RecipeIngredient;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.crafting.DataComponentFluidIngredient;
import net.neoforged.neoforge.fluids.crafting.FluidIngredient;
import net.pedroksl.advanced_ae.recipes.ReactionChamberRecipe;
import net.pedroksl.ae2addonlib.recipes.IngredientStack;

import java.util.ArrayList;
import java.util.List;

import static com.viscript_recipe.compat.advanced_ae.AdvancedAeRecipeEditorTypes.MOD_ID;

/** 保存反应仓的材料条件、唯一产物和每次反应的能量。 */
@Getter
@Setter
@Accessors(chain = true)
public final class ReactionChamberRecipeData implements IVSRecipeData {
    public static final int ITEM_SLOTS = 9;
    public static final int TANK_CAPACITY = 16000;

    @Persisted private List<ItemInput> itemInputs = new ArrayList<>();
    @Persisted private FluidIngredientData fluidInput = FluidIngredientData.empty();
    @Persisted private String nativeFluid = "";
    @Persisted private int nativeFluidAmount = 1000;
    @Persisted private boolean fluidResult;
    @Persisted private ViScriptItemStack itemOutput = new ViScriptItemStack();
    @Persisted private FluidStack fluidOutput = FluidStack.EMPTY;
    @Persisted private int energy = 1_300_000;

    @ViScriptRegisterAccessors(modId = MOD_ID)
    public static void registerAccessors(RegisterAccessorEvent event) {
        event.register(ItemInput.class, ItemInput::new);
    }

    @Override
    public void applyDefaultData(ResourceLocation typeId) {
        itemInputs = new ArrayList<>(List.of(new ItemInput().setAmount(64)
                .setIngredient(new NativeIngredientData().setValue(RecipeIngredient.item(AEItems.CERTUS_QUARTZ_CRYSTAL.asItem())))));
        fluidInput = FluidIngredientData.fluid(new FluidStack(Fluids.WATER, 1000));
        itemOutput = new ViScriptItemStack(AEItems.CERTUS_QUARTZ_CRYSTAL_CHARGED.stack(64));
    }

    @Override
    public ReactionChamberRecipe compile(ResourceLocation typeId) {
        return compile(typeId, Platform.getFrozenRegistry());
    }

    @Override
    public ReactionChamberRecipe compile(ResourceLocation typeId, HolderLookup.Provider provider) {
        var items = itemInputs.stream().filter(input -> !input.isEmpty()).map(input -> input.compile(provider)).toList();
        if (items.size() > ITEM_SLOTS) throw new IllegalArgumentException("Reaction Chamber has nine item slots");
        if (energy < 0) throw new IllegalArgumentException("Reaction energy cannot be negative");
        GenericStack output;
        if (fluidResult) {
            if (fluidOutput.isEmpty()) throw new IllegalArgumentException("Reaction Chamber requires a fluid output");
            output = new GenericStack(AEFluidKey.of(fluidOutput), fluidOutput.getAmount());
        } else {
            var item = itemOutput.toItemStack();
            if (itemOutput.isUnavailable() || item.isEmpty()) throw new IllegalArgumentException("Reaction Chamber requires an available item output");
            output = new GenericStack(AEItemKey.of(item), item.getCount());
        }
        return new ReactionChamberRecipe(output, items, compileFluid(provider), energy);
    }

    public FluidIngredient decodeNativeFluid(HolderLookup.Provider provider) {
        return FluidIngredient.CODEC.parse(provider.createSerializationContext(JsonOps.INSTANCE), JsonParser.parseString(nativeFluid))
                .getOrThrow(IllegalArgumentException::new);
    }

    private IngredientStack.Fluid compileFluid(HolderLookup.Provider provider) {
        int amount = nativeFluid.isBlank() ? fluidInput.getAmount() : nativeFluidAmount;
        if (amount < 1) throw new IllegalArgumentException("Reaction Chamber requires a fluid input");
        if (!nativeFluid.isBlank()) return IngredientStack.of(decodeNativeFluid(provider), amount);
        var ingredient = switch (fluidInput.getKind()) {
            case NATIVE -> fluidInput.decodeNative(provider);
            case TAG -> FluidIngredient.tag(TagKey.create(Registries.FLUID, fluidInput.getTag()));
            case FLUID -> {
                var fluid = fluidInput.getFluid();
                yield fluid.getComponents().isEmpty() ? FluidIngredient.single(fluid) : DataComponentFluidIngredient.of(false, fluid);
            }
        };
        return IngredientStack.of(ingredient, amount);
    }

    @Getter
    @Setter
    @Accessors(chain = true)
    public static final class ItemInput implements ISkipDefaultedSerialize {
        @Persisted private NativeIngredientData ingredient = new NativeIngredientData();
        @Persisted private int amount = 1;

        public boolean isEmpty() {
            return ingredient.getCustomJson().isBlank() && ingredient.getValue().isEmpty();
        }

        private IngredientStack.Item compile(HolderLookup.Provider provider) {
            if (amount < 1) throw new IllegalArgumentException("Reaction Chamber ingredient count must be positive");
            return IngredientStack.of(ingredient.compile(provider), amount);
        }
    }
}
