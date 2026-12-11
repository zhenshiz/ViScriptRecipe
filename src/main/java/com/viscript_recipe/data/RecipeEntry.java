package com.viscript_recipe.data;

import com.lowdragmc.lowdraglib2.Platform;
import com.lowdragmc.lowdraglib2.configurator.IConfigurable;
import com.lowdragmc.lowdraglib2.syncdata.annotation.Persisted;
import com.viscript_lib.util.ISkipDefaultedSerialize;
import com.viscript_recipe.ViScriptRecipe;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Recipe;
import org.jetbrains.annotations.NotNull;

import java.util.HashMap;

@Getter
@Setter
@Accessors(chain = true)
@SuppressWarnings("unchecked")
public class RecipeEntry implements ISkipDefaultedSerialize, IConfigurable {
    private final HashMap<Class<? extends IVSRecipeData>, IVSRecipeData> recipeData = new HashMap<>();

    private NativeRecipeData nativeData;

    @Persisted
    private boolean enabled = true;
    @Persisted
    private ResourceLocation recipeId = ViScriptRecipe.id("example");
    @Persisted
    private ResourceLocation type = RecipeEditorTypes.CRAFTING_SHAPED;

    @Override
    public CompoundTag serializeNBT(HolderLookup.@NotNull Provider provider) {
        var tag = ISkipDefaultedSerialize.super.serializeNBT(provider);
        var data = getData();
        if (data instanceof MissingRecipeTypeHolder holder) tag.put(holder.missingDataName, holder.missingData);
        else tag.put(data.getDataName(), data.serializeNBT(provider));
        return tag;
    }

    @Override
    public void deserializeNBT(HolderLookup.@NotNull Provider provider, @NotNull CompoundTag tag) {
        ISkipDefaultedSerialize.super.deserializeNBT(provider, tag);
        nativeData = tag.contains(NativeRecipeData.DATA_NAME, Tag.TAG_COMPOUND) ? new NativeRecipeData() : null;
        getData().deserializeNBT(provider, tag);
    }

    public <T extends IVSRecipeData> Class<T> getDataClass() {
        return (Class<T>) (nativeData == null ? RecipeEditorTypes.require(getType()).dataClass() : NativeRecipeData.class);
    }

    public <T extends IVSRecipeData> T getData() {
        if (nativeData != null) return (T) nativeData;
        var clazz = getDataClass();
        if (!recipeData.containsKey(clazz)) recipeData.put(clazz, RecipeEditorTypes.require(getType()).dataSupplier().get());
        return (T) recipeData.get(clazz);
    }

    public RecipeEntry setData(IVSRecipeData data) {
        if (data instanceof NativeRecipeData nativeRecipe) {
            nativeData = nativeRecipe;
        } else if (data != null && data.getClass().equals(RecipeEditorTypes.require(getType()).dataClass())) {
            nativeData = null;
            recipeData.put(data.getClass(), data);
        }
        return this;
    }

    public Recipe<?> compile() {return getData().compile(getType());}

    public Recipe<?> compile(HolderLookup.Provider provider) {return getData().compile(getType(), provider);}

    public ResourceLocation getType() {
        return type == null ? RecipeEditorTypes.CRAFTING_SHAPED : type;
    }

    public RecipeEntry setType(ResourceLocation type) {
        if (!getType().equals(type)) nativeData = null;
        this.type = type == null ? RecipeEditorTypes.CRAFTING_SHAPED : type;
        return this;
    }

    public boolean isType(ResourceLocation type) {
        return getType().equals(type);
    }

    public void applyDefaultData() {getData().applyDefaultData(getType());}

    public RecipeEntry copy() {
        return copy(Platform.getFrozenRegistry());
    }

    /**
     * 在给定注册表上下文中复制工程条目及其全部配方数据。
     *
     * @param provider 条目引用的注册表
     * @return 可独立修改的条目副本
     */
    public RecipeEntry copy(HolderLookup.Provider provider) {
        var copy = new RecipeEntry();
        copy.deserializeNBT(provider, serializeNBT(provider).copy());
        return copy;
    }
}
