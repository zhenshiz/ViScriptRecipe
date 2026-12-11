package com.viscript_recipe.gui.editor;

import com.lowdragmc.lowdraglib2.gui.ui.elements.ItemSlot;
import com.viscript_recipe.data.IngredientValueKind;
import com.viscript_recipe.data.RecipeIngredient;
import lombok.Getter;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

public class IngredientDisplaySlot extends ItemSlot {
    @Getter
    private RecipeIngredient ingredient = RecipeIngredient.empty();
    private ItemStack[] tagDisplayStacks = new ItemStack[0];
    private int tagDisplayIndex;
    private int tagDisplayTicks;

    public void setIngredient(RecipeIngredient ingredient) {
        this.ingredient = ingredient;
        setTagDisplayStacks(ingredient.getDisplayStacks());
    }

    @Override
    public ItemSlot setValue(@Nullable ItemStack stack, boolean notify) {
        if (notify && ingredient != null && ingredient.getKind() != IngredientValueKind.ITEM &&
                ItemStack.matches(getValue(), stack == null ? ItemStack.EMPTY : stack)) {
            // 玩家也可以用当前预览的物品替换整个条件，父控件会忽略相同物品的通知。
            notifyListeners();
            return this;
        }
        return super.setValue(stack, notify);
    }

    public void setTagDisplayStacks(ItemStack[] stacks) {
        var copies = new ItemStack[stacks == null ? 0 : stacks.length];
        for (int i = 0; i < copies.length; i++) {
            copies[i] = stacks[i] == null ? ItemStack.EMPTY : stacks[i].copy();
        }
        tagDisplayStacks = copies;
        tagDisplayIndex = 0;
        tagDisplayTicks = 0;
        // 预览可能为空或轮换，只有玩家替换材料时才应通知编辑器。
        setItem(copies.length == 0 ? ItemStack.EMPTY : copies[0], false);
    }

    public void clearTagDisplayStacks() {
        setIngredient(RecipeIngredient.empty());
    }

    @Override
    public void screenTick() {
        super.screenTick();
        if (tagDisplayStacks.length <= 1) {
            return;
        }
        tagDisplayTicks++;
        if (tagDisplayTicks < 20) {
            return;
        }
        tagDisplayTicks = 0;
        tagDisplayIndex = (tagDisplayIndex + 1) % tagDisplayStacks.length;
        setItem(tagDisplayStacks[tagDisplayIndex], false);
    }
}
