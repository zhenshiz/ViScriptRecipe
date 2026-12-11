package com.viscript_recipe.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.lowdragmc.lowdraglib2.Platform;
import com.lowdragmc.lowdraglib2.syncdata.annotation.Persisted;
import com.mojang.serialization.JsonOps;
import com.viscript_recipe.ViScriptRecipe;
import lombok.Getter;
import lombok.Setter;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.crafting.Recipe;
import net.neoforged.neoforge.common.conditions.ConditionalOps;
import net.neoforged.neoforge.common.conditions.ICondition;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 使用配方所属模组的序列化器保存可视字段无法完整表达的配方。 */
@Getter
@Setter
public final class NativeRecipeData implements IVSRecipeData {
    public static final ResourceLocation ID = ViScriptRecipe.id("native_recipe");
    public static final String DATA_NAME = "nativeRecipe";

    @Persisted
    private String definition = "";

    @Override
    public String getDataName() {return DATA_NAME;}

    @Override
    public void applyDefaultData(ResourceLocation typeId) {
        definition = """
                {
                  "type": "minecraft:crafting_shapeless",
                  "ingredients": [{"item": "minecraft:oak_log"}],
                  "result": {"id": "minecraft:oak_planks", "count": 4}
                }""";
    }

    @Override
    public Recipe<?> compile(ResourceLocation typeId) {
        return compile(typeId, Platform.getFrozenRegistry());
    }

    @Override
    public Recipe<?> compile(ResourceLocation typeId, HolderLookup.Provider provider) {
        return compile(provider, null);
    }

    /**
     * 按原生序列化器读取配方，使用当前标签评估材料和副产物的条件。
     *
     * @param provider 配方引用的注册表
     * @param reloadTags 数据包重载期间正在应用的标签上下文，平时使用注册表中的标签
     * @return 该世界条件下的原生配方
     */
    public Recipe<?> compile(HolderLookup.Provider provider, @Nullable ICondition.IContext reloadTags) {
        JsonElement json = JsonParser.parseString(definition);
        var tags = reloadTags == null || reloadTags == ICondition.IContext.EMPTY ? new RegistryTags(provider) : reloadTags;
        var ops = new ConditionalOps<>(RegistryOps.create(JsonOps.INSTANCE, provider), tags);
        return Recipe.CODEC.parse(ops, json).getOrThrow();
    }

    private record RegistryTags(HolderLookup.Provider provider) implements ICondition.IContext {
        @Override
        public <T> Collection<Holder<T>> getTag(TagKey<T> key) {
            return provider.lookup(key.registry()).flatMap(lookup -> lookup.get(key))
                    .map(tag -> tag.stream().toList()).orElseGet(List::of);
        }

        @Override
        public <T> Map<ResourceLocation, Collection<Holder<T>>> getAllTags(ResourceKey<? extends Registry<T>> registry) {
            var tags = new HashMap<ResourceLocation, Collection<Holder<T>>>();
            provider.lookup(registry).ifPresent(lookup -> lookup.listTags()
                    .forEach(tag -> tags.put(tag.key().location(), tag.stream().toList())));
            return Map.copyOf(tags);
        }
    }
}
