package com.viscript_recipe.compat.extendedae.data;

import com.glodblock.github.extendedae.recipe.CrystalFixerRecipe;
import com.lowdragmc.lowdraglib2.Platform;
import com.lowdragmc.lowdraglib2.syncdata.annotation.Persisted;
import com.viscript_lib.annotation.ViScriptRegisterAccessors;
import com.viscript_lib.event.RegisterAccessorEvent;
import com.viscript_lib.util.ISkipDefaultedSerialize;
import com.viscript_recipe.compat.extendedae.ExtendedAeRecipeFactory;
import com.viscript_recipe.data.FluidIngredientData;
import com.viscript_recipe.data.IVSRecipeData;
import com.viscript_recipe.data.NativeIngredientData;
import com.viscript_recipe.data.RecipeIngredient;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.ArrayList;
import java.util.List;

import static com.viscript_recipe.compat.extendedae.ExtendedAeRecipeEditorTypes.*;

/** 保存 ExtendedAE 机器配方的材料用量、产物及各机器的专用参数。 */
@Getter
@Setter
@Accessors(chain = true)
public final class ExtendedAeRecipeData implements IVSRecipeData {
    @Persisted private List<ItemInput> items = new ArrayList<>();
    @Persisted private ItemStack result = ItemStack.EMPTY;
    @Persisted private FluidIngredientData fluid = FluidIngredientData.empty();
    @Persisted private String nativeFluid = "";
    @Persisted private ResourceLocation inputBlock = ResourceLocation.withDefaultNamespace("air");
    @Persisted private int chance = CrystalFixerRecipe.FULL_CHANCE;

    @ViScriptRegisterAccessors(modId = MOD_ID)
    public static void registerAccessors(RegisterAccessorEvent event) {
        event.register(ItemInput.class, ItemInput::new);
    }

    @Override
    public Recipe<?> compile(ResourceLocation typeId) {
        return compile(typeId, Platform.getFrozenRegistry());
    }

    @Override
    public Recipe<?> compile(ResourceLocation typeId, HolderLookup.Provider provider) {
        return ExtendedAeRecipeFactory.compile(typeId, this, provider);
    }

    @Override
    public void applyDefaultData(ResourceLocation typeId) {
        switch (typeId.getPath()) {
            case "circuit_cutter" -> {
                items = new ArrayList<>(List.of(item("ae2:quartz_block")));
                result = stack("ae2:printed_calculation_processor").copyWithCount(4);
            }
            case "crystal_assembler" -> {
                items = new ArrayList<>(List.of(item("extendedae:entro_seed"), item("ae2:fluix_block")));
                fluid = FluidIngredientData.fluid(new FluidStack(Fluids.WATER, 200));
                result = stack("extendedae:entro_budding_mostly");
            }
            case "crystal_fixer" -> {
                items = new ArrayList<>(List.of(item("ae2:charged_certus_quartz_crystal")));
                inputBlock = ResourceLocation.parse("ae2:chipped_budding_quartz");
                result = stack("ae2:flawed_budding_quartz");
                chance = 8000;
            }
        }
    }

    private static ItemInput item(String id) {
        return new ItemInput().setIngredient(new NativeIngredientData().setValue(RecipeIngredient.item(stack(id))));
    }

    private static ItemStack stack(String id) {
        return BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)).getDefaultInstance();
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
    }
}
