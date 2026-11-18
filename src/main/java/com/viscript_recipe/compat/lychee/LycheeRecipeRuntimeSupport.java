package com.viscript_recipe.compat.lychee;

import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.block.Blocks;
import snownee.lychee.RecipeTypes;
import snownee.lychee.util.CommonProxy;

/** 在增量重载后调用 Lychee 原生缓存构建，覆盖方块索引、实体索引和随机刻状态。 */
public final class LycheeRecipeRuntimeSupport {
    private LycheeRecipeRuntimeSupport() {
    }

    public static void refreshCaches(RecipeManager recipeManager) {
        // Lychee 通过 RecipeManager#replaceRecipes 的 Mixin 维护当前管理器；
        // 这里只处理 VSR 重载和增量同步，数据包加载仍由 Lychee 自己的 updateRegistryTags 钩子处理。
        if (CommonProxy.recipeManager() != recipeManager) {
            return;
        }
        RecipeTypes.buildCache();
        Blocks.rebuildCache();
    }
}
