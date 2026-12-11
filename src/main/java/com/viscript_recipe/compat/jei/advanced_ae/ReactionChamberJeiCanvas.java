package com.viscript_recipe.compat.jei.advanced_ae;

import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.GUIContext;
import com.lowdragmc.lowdraglib2.integration.xei.jei.LDLibJEIPlugin;
import mezz.jei.api.gui.IRecipeLayoutDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotDrawable;
import mezz.jei.api.neoforge.NeoForgeTypes;
import mezz.jei.api.recipe.RecipeIngredientRole;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.pedroksl.advanced_ae.recipes.ReactionChamberRecipe;
import net.pedroksl.advanced_ae.xmod.jei.ReactionChamberCategory;
import net.pedroksl.ae2addonlib.recipes.IngredientStack;

import java.util.Collections;
import java.util.List;

import static com.viscript_recipe.compat.advanced_ae.data.ReactionChamberRecipeData.ITEM_SLOTS;

/** 绘制原生 JEI 的反应仓面板、进度动画和能量。 */
public final class ReactionChamberJeiCanvas extends UIElement {
    private IRecipeLayoutDrawable<ReactionChamberRecipe> drawable;

    public void setRecipe(int energy, boolean fluidResult) {
        var runtime = LDLibJEIPlugin.jeiRuntime;
        if (runtime == null) {
            drawable = null;
            return;
        }
        var manager = runtime.getRecipeManager();
        var type = ReactionChamberCategory.RECIPE_TYPE;
        if (manager.getRecipeType(type.getUid()).isEmpty()) {
            drawable = null;
            return;
        }
        var output = fluidResult ? new GenericStack(AEFluidKey.of(Fluids.LAVA), 1000)
                : new GenericStack(AEItemKey.of(Items.GOLD_INGOT), 1);
        // 布局模板填满原料槽，空草稿也能使用原生坐标。
        var inputs = Collections.nCopies(ITEM_SLOTS, IngredientStack.of(Items.IRON_INGOT.getDefaultInstance()));
        var template = new ReactionChamberRecipe(output, inputs, IngredientStack.of(new FluidStack(Fluids.WATER, 1000)), energy);
        drawable = manager.createRecipeLayoutDrawable(manager.getRecipeCategory(type), template,
                runtime.getJeiHelpers().getFocusFactory().getEmptyFocusGroup()).orElse(null);
        if (drawable != null) drawable.setPosition(0, 0);
    }

    public boolean isAvailable() {
        return drawable != null;
    }

    @SuppressWarnings("removal")
    public List<Rect2i> slots(boolean input, boolean fluid) {
        if (drawable == null) return List.of();
        var role = input ? RecipeIngredientRole.INPUT : RecipeIngredientRole.OUTPUT;
        return drawable.getRecipeSlotsView().getSlotViews().stream()
                .filter(slot -> slot.getRole() == role && slot.getIngredients(NeoForgeTypes.FLUID_STACK).findAny().isPresent() == fluid)
                .filter(IRecipeSlotDrawable.class::isInstance).map(IRecipeSlotDrawable.class::cast)
                .map(IRecipeSlotDrawable::getRect).toList();
    }

    @Override
    public void drawBackgroundAdditional(GUIContext context) {
        if (drawable == null) return;
        context.pose.pushPose();
        try {
            context.pose.translate(getPositionX(), getPositionY(), 0);
            drawable.getRecipeCategory().draw(drawable.getRecipe(), drawable.getRecipeSlotsView(), context.graphics, -1, -1);
        } finally {
            context.pose.popPose();
        }
    }
}
