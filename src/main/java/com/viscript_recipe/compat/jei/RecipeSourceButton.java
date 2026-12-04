package com.viscript_recipe.compat.jei;

import com.viscript_recipe.client.RecipeDeltaClientState;
import com.viscript_recipe.network.RecipeSourcePackets;
import mezz.jei.api.gui.IRecipeLayoutDrawable;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.buttons.IButtonState;
import mezz.jei.api.gui.buttons.IIconButtonController;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.inputs.IJeiUserInput;
import mezz.jei.api.recipe.advanced.IRecipeButtonControllerFactory;
import mezz.jei.api.registration.IAdvancedRegistration;
import mezz.jei.api.runtime.IRecipesGui;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.jetbrains.annotations.Nullable;

/** 为有 VSR 来源的 JEI 配方提供编辑入口。 */
record RecipeSourceButton(IDrawable icon) implements IRecipeButtonControllerFactory {
    private static boolean layoutRefreshQueued;

    static void register(IAdvancedRegistration registration) {
        var texture = ResourceLocation.fromNamespaceAndPath("ldlib2", "textures/gui/icon/edit_file.png");
        var icon = registration.getJeiHelpers().getGuiHelper().drawableBuilder(texture, 0, 0, 10, 10)
                .setTextureSize(10, 10).build();
        registration.addRecipeButtonFactory(new RecipeSourceButton(icon));
    }

    @Override
    public <T> @Nullable IIconButtonController createButtonController(IRecipeLayoutDrawable<T> layout) {
        var recipe = layout.getRecipe();
        var id = recipe instanceof RecipeHolder<?> holder ? holder.id() : layout.getRecipeCategory().getRegistryName(recipe);
        Recipe<?> nativeRecipe = recipe instanceof Recipe<?> value ? value : null;
        if (id == null && nativeRecipe == null) return null;
        var canonical = id == null ? null : RecipeDeltaJeiSynchronizer.canonicalRecipeId(id);
        return new IIconButtonController() {
            private boolean visible;

            private @Nullable ResourceLocation sourceId() {
                var nativeId = nativeRecipe == null ? null : RecipeDeltaClientState.editorRecipeId(nativeRecipe);
                if (RecipeDeltaClientState.canShowEditorButton(nativeId)) return nativeId;
                if (RecipeDeltaClientState.canShowEditorButton(id)) return id;
                if (canonical != id && RecipeDeltaClientState.canShowEditorButton(canonical)) return canonical;
                return null;
            }

            @Override
            public void initState(IButtonState state) {
                state.setIcon(icon);
                visible = sourceId() != null;
                updateState(state);
            }

            @Override
            public void updateState(IButtonState state) {
                boolean show = sourceId() != null;
                state.setVisible(show);
                state.setActive(show);
                if (show != visible) {
                    visible = show;
                    refreshButtonPositions();
                }
            }

            @Override
            public boolean onPress(IJeiUserInput input) {
                var source = sourceId();
                if (source == null) return false;
                if (!input.isSimulate()) RecipeSourcePackets.request(source, "");
                return true;
            }

            @Override
            public void getTooltips(ITooltipBuilder tooltip) {
                tooltip.add(Component.translatable("viscript_recipe.jei.open_source"));
            }
        };
    }

    private static void refreshButtonPositions() {
        var client = Minecraft.getInstance();
        var screen = client.screen;
        if (!(screen instanceof IRecipesGui) || layoutRefreshQueued) return;
        // JEI 只在排版时给可见按钮分配位置。等本轮所有控制器更新后一起重新排版。
        layoutRefreshQueued = true;
        client.tell(() -> {
            layoutRefreshQueued = false;
            if (client.screen == screen) screen.resize(client, screen.width, screen.height);
        });
    }
}
