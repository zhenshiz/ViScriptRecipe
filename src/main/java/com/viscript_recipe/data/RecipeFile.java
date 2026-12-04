package com.viscript_recipe.data;

import com.lowdragmc.lowdraglib2.configurator.IConfigurable;
import com.lowdragmc.lowdraglib2.syncdata.IPersistedSerializable;
import com.lowdragmc.lowdraglib2.syncdata.annotation.Persisted;
import com.viscript_recipe.ViScriptRecipe;
import com.viscript_recipe.recipe.RecipeCompatibility;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

@Getter
@Setter
@Accessors(chain = true)
public class RecipeFile implements IPersistedSerializable, IConfigurable {
    public static final int CURRENT_FORMAT_VERSION = 2;
    private static final String VERSION_TAG = "formatVersion";
    private static final ResourceLocation V1_DEFAULT_RECIPE_ID = ViScriptRecipe.id("example");

    @Persisted(key = VERSION_TAG)
    private int formatVersion = CURRENT_FORMAT_VERSION;
    @Persisted
    private String packId = "";
    @Persisted
    private String recipeNamespace = ViScriptRecipe.MOD_ID;
    @Persisted
    private List<RecipeEntry> entries = new ArrayList<>();

    @Persisted
    private List<RecipeRemovalRule> removalRules = new ArrayList<>();

    @Override
    public void deserializeNBT(HolderLookup.@NotNull Provider provider, @NotNull CompoundTag tag) {
        IPersistedSerializable.super.deserializeNBT(provider, migrateToCurrentFormat(tag));
    }

    private static CompoundTag migrateToCurrentFormat(CompoundTag source) {
        int version = Math.max(1, source.getInt(VERSION_TAG));
        if (version >= CURRENT_FORMAT_VERSION) return source;

        var migrated = source.copy();
        while (version < CURRENT_FORMAT_VERSION) {
            switch (version) {
                case 1 -> migrateV1ToV2(migrated);
                default -> throw new IllegalStateException("Missing recipe file migration from version " + version);
            }
            migrated.putInt(VERSION_TAG, ++version);
        }
        return migrated;
    }

    private static void migrateV1ToV2(CompoundTag fileTag) {
        var entries = fileTag.getList("entries", Tag.TAG_COMPOUND);
        var writes = new ListTag();
        var rules = fileTag.getList("removalRules", Tag.TAG_COMPOUND);
        var earlierWrites = new HashMap<ResourceLocation, List<CompoundTag>>();
        for (int index = 0; index < entries.size(); index++) {
            var entry = entries.getCompound(index);
            var recipeId = readV1Id(entry, "recipeId", V1_DEFAULT_RECIPE_ID);
            if (!"remove".equalsIgnoreCase(entry.getString("operation"))) {
                entry.remove("operation");
                writes.add(entry);
                earlierWrites.computeIfAbsent(recipeId, ignored -> new ArrayList<>()).add(entry);
                continue;
            }
            var type = readV1Id(entry, "type", RecipeEditorTypes.CRAFTING_SHAPED);
            boolean enabled = (!entry.contains("enabled") || entry.getBoolean("enabled"))
                    && RecipeEditorTypes.get(type).isPresent();
            for (var id : RecipeCompatibility.removalIds(type, recipeId)) {
                rules.add(v2ExactIdRule(id, enabled));
                if (enabled) {
                    // v2 先删后写。v1 中排在这次删除之前的同 ID 写入需要保留内容并停用。
                    var superseded = earlierWrites.remove(id);
                    if (superseded != null) superseded.forEach(write -> write.putBoolean("enabled", false));
                }
            }
        }
        fileTag.put("entries", writes);
        fileTag.put("removalRules", rules);
    }

    private static ResourceLocation readV1Id(CompoundTag entry, String key, ResourceLocation defaultId) {
        var value = entry.get(key);
        return value == null ? defaultId : ResourceLocation.CODEC.parse(NbtOps.INSTANCE, value).getOrThrow();
    }

    private static CompoundTag v2ExactIdRule(ResourceLocation id, boolean enabled) {
        var condition = new CompoundTag();
        condition.putString("kind", "id");
        condition.putString("value", id.toString());
        condition.putBoolean("negated", false);
        var conditions = new ListTag();
        conditions.add(condition);
        var rule = new CompoundTag();
        rule.putBoolean("enabled", enabled);
        rule.put("conditions", conditions);
        return rule;
    }

    public static boolean isValidRecipeNamespace(String namespace) {
        return namespace != null && !namespace.isEmpty() && ResourceLocation.tryBuild(namespace, "recipe") != null;
    }

    public String getRecipeNamespace() {
        return isValidRecipeNamespace(recipeNamespace) ? recipeNamespace : ViScriptRecipe.MOD_ID;
    }

    public RecipeFile setRecipeNamespace(String recipeNamespace) {
        if (isValidRecipeNamespace(recipeNamespace)) {
            this.recipeNamespace = recipeNamespace;
        }
        return this;
    }
}
