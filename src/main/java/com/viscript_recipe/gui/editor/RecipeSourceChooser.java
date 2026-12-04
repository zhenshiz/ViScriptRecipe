package com.viscript_recipe.gui.editor;

import com.lowdragmc.lowdraglib2.gui.holder.ModularUIScreen;
import com.lowdragmc.lowdraglib2.gui.texture.Icons;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Dialog;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.viscript_recipe.client.RecipeDeltaClientState;
import com.viscript_recipe.network.RecipeSourcePackets;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/** 列出同一配方的多个来源文件，取消时返回原来的 JEI 配方页。 */
public final class RecipeSourceChooser {
    private RecipeSourceChooser() {}

    public static void show(ResourceLocation id, List<String> paths) {
        if (!RecipeDeltaClientState.canShowEditorButton(id) || paths.isEmpty()) return;
        var minecraft = Minecraft.getInstance();
        var parent = minecraft.screen;
        var root = new UIElement().layout(l -> l.widthPercent(100).heightPercent(100));
        var dialog = new Dialog().setTitle("viscript_recipe.jei.choose_source");
        dialog.setId("recipe_source_chooser");
        dialog.overlay.layout(l -> l.widthPercent(88).maxWidth(340));
        dialog.addContent(RecipeEditorUi.label(Component.literal(id.toString())).layout(l -> l.widthPercent(100)));
        var files = new ScrollerView();
        files.layout(l -> l.widthPercent(100).height(Math.min(paths.size(), 6) * 20 + 4));
        for (int i = 0; i < paths.size(); i++) {
            var path = paths.get(i);
            var label = i == paths.size() - 1 ? Component.translatable("viscript_recipe.jei.effective_source", path)
                    : Component.literal(path);
            var button = RecipeEditorUi.textButton(label, Icons.FILE, event -> {
                dialog.close();
                RecipeSourcePackets.request(id, path);
            });
            button.setId("recipe_source_file_" + i);
            button.layout(l -> l.widthPercent(100).height(20).flexShrink(0));
            button.style(style -> style.tooltips(Component.literal(path)));
            files.addScrollViewChild(button);
        }
        dialog.addContent(files);
        dialog.addButton(new Button().setText(Component.translatable("gui.cancel")).setOnClick(e -> dialog.close())
                .setId("recipe_source_cancel"));
        dialog.setOnClose(() -> minecraft.setScreen(parent));
        dialog.show(root);
        minecraft.setScreen(new ModularUIScreen(ModularUI.of(UI.of(root)), Component.translatable("viscript_recipe.jei.choose_source")) {
            @Override
            public void onClose() {
                minecraft.setScreen(parent);
            }
        });
    }
}
