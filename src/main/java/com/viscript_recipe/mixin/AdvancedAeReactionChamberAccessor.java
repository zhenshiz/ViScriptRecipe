package com.viscript_recipe.mixin;

import net.minecraft.world.level.Level;
import net.pedroksl.advanced_ae.recipes.ReactionChamberRecipe;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Pseudo
@Mixin(targets = "net.pedroksl.advanced_ae.common.entities.ReactionChamberEntity", remap = false)
public interface AdvancedAeReactionChamberAccessor {
    @Accessor("cachedTask")
    @Nullable ReactionChamberRecipe viscriptRecipe$getCachedTask();

    @Accessor("cachedTask")
    void viscriptRecipe$setCachedTask(@Nullable ReactionChamberRecipe recipe);

    @Invoker("findRecipe")
    @Nullable ReactionChamberRecipe viscriptRecipe$findRecipe(Level level);

    @Invoker("setProcessingTime")
    void viscriptRecipe$setProcessingTime(int ticks);
}
