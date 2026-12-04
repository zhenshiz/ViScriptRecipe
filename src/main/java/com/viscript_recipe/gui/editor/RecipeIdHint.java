package com.viscript_recipe.gui.editor;

import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.viscript_recipe.data.RecipeEntry;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.Objects;

public final class RecipeIdHint extends Label {
    private final RecipeProject project;
    private final RecipeEntry entry;
    private final RecipePreviewRequest request = new RecipePreviewRequest(tag -> setHint(tag.contains("exists")
            ? tag.getBoolean("exists") ? "id_replace" : "id_add" : "id_auto"));
    private ResourceLocation lastId;
    private long refreshAt;

    public RecipeIdHint(RecipeProject project, RecipeEntry entry) {
        this.project = project;
        this.entry = entry;
        setId("recipe_entry_id_hint");
        setHint("id_auto");
    }

    @Override
    public void screenTick() {
        super.screenTick();
        if (!Objects.equals(lastId, entry.getRecipeId())) {
            lastId = entry.getRecipeId();
            request.cancel();
            setHint("id_auto");
            refreshAt = System.currentTimeMillis() + 250;
        }
        if (refreshAt == 0 || System.currentTimeMillis() < refreshAt) return;
        refreshAt = 0;
        var file = project.getRecipeFile();
        for (var previous : file.getEntries()) {
            if (previous == entry) break;
            if (previous.isEnabled() && Objects.equals(previous.getRecipeId(), lastId)) {
                setHint("id_duplicate");
                return;
            }
        }
        request.send(project, file.getRemovalRules(), -1, 0, lastId.toString());
    }

    private void setHint(String key) {
        setText(Component.translatable("viscript_recipe.rules." + key));
    }
}
