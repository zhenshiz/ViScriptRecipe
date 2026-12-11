package com.viscript_recipe.compat.advanced_ae;

import appeng.hooks.ticking.TickHandler;
import com.viscript_recipe.mixin.AdvancedAeReactionChamberAccessor;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.item.crafting.RecipeManager;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.pedroksl.advanced_ae.common.entities.ReactionChamberEntity;
import net.pedroksl.advanced_ae.recipes.ReactionChamberRecipe;
import net.pedroksl.advanced_ae.recipes.ReactionChamberRecipeSerializer;

import java.util.Collections;
import java.util.IdentityHashMap;

/** 更新已放置反应仓缓存中的配方。 */
final class AdvancedAeRecipeRuntime {
    private AdvancedAeRecipeRuntime() {}

    static void onDatapackSync(OnDatapackSyncEvent event) {
        if (event.getPlayer() == null) refresh(event.getPlayerList().getServer().getRecipeManager());
    }

    static void refresh(RecipeManager manager) {
        var current = Collections.newSetFromMap(new IdentityHashMap<ReactionChamberRecipe, Boolean>());
        manager.getAllRecipesFor(ReactionChamberRecipe.TYPE).forEach(holder -> current.add(holder.value()));
        for (var grid : TickHandler.instance().getGridList()) {
            for (var machine : grid.getMachines(ReactionChamberEntity.class)) {
                var level = machine.getLevel();
                if (level == null || level.isClientSide || level.getRecipeManager() != manager || machine.isRemoved()) continue;
                var cache = (AdvancedAeReactionChamberAccessor) machine;
                var previous = cache.viscriptRecipe$getCachedTask();
                if (previous != null && !current.contains(previous)) {
                    var next = cache.viscriptRecipe$findRecipe(level);
                    cache.viscriptRecipe$setCachedTask(next);
                    if (next == null || !sameRecipe(previous, next, level.registryAccess())) {
                        cache.viscriptRecipe$setProcessingTime(0);
                        machine.setWorking(false);
                    }
                    machine.setChanged();
                }
                machine.onChangeTank();
            }
        }
    }

    private static boolean sameRecipe(ReactionChamberRecipe first, ReactionChamberRecipe second, HolderLookup.Provider provider) {
        var codec = ReactionChamberRecipeSerializer.CODEC.codec();
        var ops = provider.createSerializationContext(NbtOps.INSTANCE);
        var previous = codec.encodeStart(ops, first).result();
        return previous.isPresent() && previous.equals(codec.encodeStart(ops, second).result());
    }
}
