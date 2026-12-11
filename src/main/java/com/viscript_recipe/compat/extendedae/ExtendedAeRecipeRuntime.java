package com.viscript_recipe.compat.extendedae;

import appeng.api.networking.IGrid;
import appeng.hooks.ticking.TickHandler;
import com.glodblock.github.extendedae.api.IRecipeMachine;
import com.glodblock.github.extendedae.common.tileentities.TileCircuitCutter;
import com.glodblock.github.extendedae.common.tileentities.TileCrystalAssembler;
import com.glodblock.github.extendedae.common.tileentities.TileCrystalFixer;
import com.viscript_recipe.network.RecipeDeltaSnapshot;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;

import java.util.IdentityHashMap;
import java.util.Map;

/** 通过 AE2 已加载的网络节点刷新设备缓存。 */
final class ExtendedAeRecipeRuntime {
    private ExtendedAeRecipeRuntime() {}

    static void onDatapackSync(OnDatapackSyncEvent event) {
        if (event.getPlayer() == null) refresh(event.getPlayerList().getServer().getRecipeManager());
    }

    static void refresh(RecipeManager manager) {
        var changed = new IdentityHashMap<RecipeHolder<?>, Boolean>();
        for (var grid : TickHandler.instance().getGridList()) {
            refresh(grid, TileCircuitCutter.class, manager, changed);
            refresh(grid, TileCrystalAssembler.class, manager, changed);
            refresh(grid, TileCrystalFixer.class, manager, changed);
        }
    }

    private static <T extends BlockEntity & IRecipeMachine<?, ?>> void refresh(IGrid grid, Class<T> type, RecipeManager manager,
                                                                                Map<RecipeHolder<?>, Boolean> changed) {
        for (var machine : grid.getMachines(type)) {
            var level = machine.getLevel();
            if (level == null || level.isClientSide || level.getRecipeManager() != manager || machine.isRemoved()) continue;
            var context = machine.getContext();
            if (context.lastRecipe != null && changed.computeIfAbsent(context.lastRecipe,
                    holder -> isChanged(holder, manager, level.registryAccess()))) {
                context.lastRecipe = null;
            }
            if (context.currentRecipe != null && changed.computeIfAbsent(context.currentRecipe,
                    holder -> isChanged(holder, manager, level.registryAccess()))) {
                context.currentRecipe = null;
                machine.setProgress(0);
                machine.setWorking(false);
                machine.setChanged();
            }
            context.onInvChange();
        }
    }

    private static boolean isChanged(RecipeHolder<?> previous, RecipeManager manager, HolderLookup.Provider provider) {
        var current = manager.byKey(previous.id()).orElse(null);
        if (current == previous) return false;
        if (current == null || previous.value().getType() != current.value().getType()) return true;
        try {
            return !RecipeDeltaSnapshot.encodeRecipe(provider, previous).equals(RecipeDeltaSnapshot.encodeRecipe(provider, current));
        } catch (IllegalArgumentException exception) {
            // 数据包可能已移除旧配方引用的注册内容。
            return true;
        }
    }
}
