package com.viscript_recipe.data;

import com.google.gson.JsonParser;
import com.lowdragmc.lowdraglib2.Platform;
import com.lowdragmc.lowdraglib2.configurator.IConfigurable;
import com.mojang.serialization.JsonOps;
import com.viscript_recipe.recipe.importer.RecipeImportException;
import com.lowdragmc.lowdraglib2.syncdata.annotation.Persisted;
import com.viscript_lib.util.ISkipDefaultedSerialize;
import com.viscript_recipe.recipe.RecipeHelper;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.crafting.*;

import java.util.Arrays;

@Getter
@Setter
@Accessors(chain = true)
public class FluidIngredientData implements ISkipDefaultedSerialize, IConfigurable {
    @Persisted
    private FluidIngredientKind kind = FluidIngredientKind.FLUID;
    @Persisted
    private FluidStack fluid = new FluidStack(Fluids.WATER, 1000);
    @Persisted
    private ResourceLocation tag = ResourceLocation.fromNamespaceAndPath("c", "water");
    @Persisted
    private String nativeJson = "";
    @Persisted
    private int amount = 1000;

    public int getAmount() {return kind == FluidIngredientKind.FLUID && fluid.isEmpty() ? 0 : amount;}

    public FluidIngredientData setAmount(int amount) {
        amount = Math.max(1, amount);
        this.amount = amount;
        fluid.setAmount(amount);
        return this;
    }

    /**请使用工厂方法*/
    @Deprecated
    public FluidIngredientData() {}

    public static FluidIngredientData of() {return new FluidIngredientData();}
    public static FluidIngredientData empty() {return fluid(FluidStack.EMPTY);}

    public static FluidIngredientData fluid(FluidStack stack) {
        var fluid = stack == null ? FluidStack.EMPTY : stack.copy();
        return of().setKind(FluidIngredientKind.FLUID).setFluid(fluid).setAmount(fluid.getAmount());
    }

    public static FluidIngredientData tag(ResourceLocation tag) {
        return of().setKind(FluidIngredientKind.TAG).setTag(tag);
    }

    /**
     * 导入流体条件及其用量，复合条件使用对应的流体原料编解码器。
     *
     * @param sized 带数量的原生流体材料
     * @return 可保存的编辑器材料
     * @throws RecipeImportException 无法编码匹配条件时抛出
     */
    public static FluidIngredientData from(SizedFluidIngredient sized) throws RecipeImportException {
        if (sized == null || sized.ingredient().isEmpty()) return empty();
        if (sized.ingredient() instanceof TagFluidIngredient tag) return tag(tag.tag().location()).setAmount(sized.amount());
        if (sized.ingredient() instanceof SingleFluidIngredient single) return fluid(new FluidStack(single.fluid(), sized.amount()));
        var ops = RegistryOps.create(JsonOps.INSTANCE, Platform.getFrozenRegistry());
        var json = FluidIngredient.CODEC.encodeStart(ops, sized.ingredient())
                .getOrThrow(error -> new RecipeImportException("viscript_recipe.editor.import_recipe.error.unsupported_fluid_ingredient"));
        return of().setKind(FluidIngredientKind.NATIVE).setNativeJson(json.toString()).setAmount(sized.amount());
    }

    /**
     * 重建保存的原生流体匹配条件。
     *
     * @param provider 流体条件引用的注册表
     * @return 解码后的流体材料
     */
    public FluidIngredient decodeNative(HolderLookup.Provider provider) {
        return FluidIngredient.CODEC.parse(RegistryOps.create(JsonOps.INSTANCE, provider), JsonParser.parseString(nativeJson)).getOrThrow();
    }

    public FluidIngredientData copy() {
        return of().setKind(kind).setFluid(fluid.copy()).setNativeJson(nativeJson).setTag(tag).setAmount(getAmount());
    }

    public boolean isEmpty() {
        if (kind == FluidIngredientKind.NATIVE) return nativeJson.isBlank() || amount <= 0;
        if (kind == FluidIngredientKind.TAG) return tag == null || amount <= 0;
        return fluid.isEmpty() || amount <= 0;
    }

    public FluidStack[] getFluidStacks() {
        return switch (kind) {
            case FLUID -> fluid.isEmpty() ? new FluidStack[0] : new FluidStack[]{fluid.copyWithAmount(getAmount())};
            case TAG -> RecipeHelper.fluidsFromTag(tag, getAmount());
            case NATIVE -> Arrays.stream(decodeNative(Platform.getFrozenRegistry()).getStacks())
                    .map(stack -> stack.copyWithAmount(getAmount())).toArray(FluidStack[]::new);
        };
    }
}
