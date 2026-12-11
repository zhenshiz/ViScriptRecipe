package com.viscript_recipe.compat.jei.extendedae;

import com.glodblock.github.extendedae.recipe.CircuitCutterRecipe;
import com.glodblock.github.extendedae.recipe.CrystalAssemblerRecipe;
import com.glodblock.github.extendedae.recipe.CrystalFixerRecipe;
import com.glodblock.github.glodium.recipe.stack.IngredientStack;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.GUIContext;
import com.lowdragmc.lowdraglib2.integration.xei.jei.LDLibJEIPlugin;
import com.viscript_recipe.ViScriptRecipe;
import mezz.jei.api.gui.IRecipeLayoutDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotDrawable;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.List;
import java.util.function.Predicate;

import static com.viscript_recipe.compat.extendedae.ExtendedAeRecipeEditorTypes.*;

/** 绘制当前 JEI 分类的机器面板和动画，材料与产物槽由 VSR 编辑器绘制。 */
public final class ExtendedAeJeiCanvas extends UIElement {
    private IRecipeLayoutDrawable<?> drawable;

    @SuppressWarnings("unchecked")
    public void setRecipe(ResourceLocation typeId, int chance) {
        drawable = null;
        var runtime = LDLibJEIPlugin.jeiRuntime;
        if (runtime == null) return;
        var manager = runtime.getRecipeManager();
        var type = manager.getRecipeType(typeId).orElse(null);
        if (type == null || type.getRecipeClass() != RecipeHolder.class) return;
        var category = (IRecipeCategory<RecipeHolder<?>>) manager.getRecipeCategory(type);
        var holder = new RecipeHolder<>(ViScriptRecipe.id("extendedae_preview"), layoutRecipe(typeId, chance));
        drawable = manager.createRecipeLayoutDrawable(category, holder, runtime.getJeiHelpers().getFocusFactory().getEmptyFocusGroup())
                .orElse(null);
        if (drawable != null) drawable.setPosition(0, 0);
    }

    public boolean isAvailable() {
        return drawable != null;
    }

    public List<Rect2i> itemInputs() {
        return bounds(slot -> slot.getRole() == RecipeIngredientRole.INPUT && !slot.getSlotName().orElse("").equals("fluid_input"));
    }

    public @Nullable Rect2i fluidInput() {
        return bounds(slot -> slot.getSlotName().orElse("").equals("fluid_input"))
                .stream().findFirst().orElse(null);
    }

    public @Nullable Rect2i output() {
        return bounds(slot -> slot.getRole() == RecipeIngredientRole.OUTPUT).stream().findFirst().orElse(null);
    }

    @SuppressWarnings("removal")
    private List<Rect2i> bounds(Predicate<IRecipeSlotDrawable> filter) {
        if (drawable == null) return List.of();
        return drawable.getRecipeSlotsView().getSlotViews().stream()
                .filter(IRecipeSlotDrawable.class::isInstance).map(IRecipeSlotDrawable.class::cast)
                .filter(filter).map(IRecipeSlotDrawable::getRect).toList();
    }

    @Override
    public void drawBackgroundAdditional(GUIContext context) {
        if (drawable == null) return;
        context.pose.pushPose();
        try {
            context.pose.translate(getPositionX(), getPositionY(), 0);
            drawCategory(drawable, context);
        } finally {
            context.pose.popPose();
        }
    }

    private static <T> void drawCategory(IRecipeLayoutDrawable<T> layout, GUIContext context) {
        layout.getRecipeCategory().draw(layout.getRecipe(), layout.getRecipeSlotsView(), context.graphics, -1, -1);
    }

    private static Recipe<?> layoutRecipe(ResourceLocation type, int chance) {
        var item = IngredientStack.of(new ItemStack(Items.IRON_INGOT));
        if (type.equals(CRYSTAL_ASSEMBLER)) {
            return new CrystalAssemblerRecipe(new ItemStack(Items.GOLD_INGOT), Collections.nCopies(ASSEMBLER_SLOTS, item),
                    IngredientStack.of(new FluidStack(Fluids.WATER, 1000)));
        }
        if (type.equals(CRYSTAL_FIXER)) return new CrystalFixerRecipe(Blocks.STONE, Blocks.SMOOTH_STONE, item, chance);
        return new CircuitCutterRecipe(new ItemStack(Items.GOLD_INGOT), item);
    }
}
