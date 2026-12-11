package com.viscript_recipe.network.s2c;

import com.lowdragmc.lowdraglib2.Platform;
import com.lowdragmc.lowdraglib2.editor.ui.EditorWindow;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerMenu;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerScreen;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIScreen;
import com.lowdragmc.lowdraglib2.networking.rpc.RPCPacket;
import com.lowdragmc.lowdraglib2.syncdata.rpc.RPCSender;
import com.viscript_recipe.ViScriptRecipe;
import com.viscript_recipe.gui.editor.RecipeProject;
import com.viscript_recipe.gui.editor.RecipeRegistryClientData;
import com.viscript_recipe.gui.editor.StructureTagClientData;
import com.viscript_recipe.gui.views.NavigationView;
import com.viscript_recipe.recipe.RecipeAssetPaths;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;

import java.util.Optional;

public final class RecipeEditorS2CPayload {
    public static final String OPEN_RECIPE_EDITOR_FILE = ViScriptRecipe.MOD_ID + ":open_recipe_editor_file";
    public static final String OPEN_RECIPE_SOURCE = ViScriptRecipe.MOD_ID + ":open_recipe_source";
    public static final String SYNC_STRUCTURE_TAGS = ViScriptRecipe.MOD_ID + ":sync_structure_tags";
    public static final String SYNC_RECIPE_REGISTRIES = ViScriptRecipe.MOD_ID + ":sync_recipe_registries";
    public static final String IMPORT_CATALOG = ViScriptRecipe.MOD_ID + ":import_catalog";
    public static final String IMPORTED_RECIPE = ViScriptRecipe.MOD_ID + ":imported_recipe";

    private RecipeEditorS2CPayload() {
    }

    @RPCPacket(value = IMPORT_CATALOG, modId = ViScriptRecipe.MOD_ID)
    private static void catalog(RPCSender sender, String request, CompoundTag batch, boolean complete) {
        if (sender.isServer()) currentNavigation().ifPresent(view -> view.receiveCatalog(request, batch, complete));
    }

    @RPCPacket(value = IMPORTED_RECIPE, modId = ViScriptRecipe.MOD_ID)
    private static void imported(RPCSender sender, String request, ListTag entries, Component message) {
        if (sender.isServer()) currentNavigation().ifPresent(view -> view.finishImport(request, entries, message));
    }

    private static Optional<NavigationView> currentNavigation() {
        var window = getCurrentEditorWindow();
        if (window == null || window.getCurrentEditor() == null) return Optional.empty();
        return window.getCurrentEditor().select("*", NavigationView.class).findFirst();
    }

    /** 用服务端快照整体替换客户端结构标签目录；快照包含各标签及其成员结构标识。 */
    @RPCPacket(value = SYNC_STRUCTURE_TAGS, modId = ViScriptRecipe.MOD_ID)
    public static void syncStructureTags(RPCSender sender, CompoundTag snapshot) {
        StructureTagClientData.updateFromServer(snapshot);
    }

    @RPCPacket(value = SYNC_RECIPE_REGISTRIES, modId = ViScriptRecipe.MOD_ID)
    public static void syncRecipeRegistries(RPCSender sender, CompoundTag snapshot) {
        RecipeRegistryClientData.updateFromServer(snapshot);
    }

    @RPCPacket(value = OPEN_RECIPE_EDITOR_FILE, modId = ViScriptRecipe.MOD_ID)
    public static void openRecipeEditorFile(RPCSender sender, String relativePath, CompoundTag fileTag) {
        if (sender.isServer()) loadProject(relativePath, fileTag, -1);
    }

    @RPCPacket(value = OPEN_RECIPE_SOURCE, modId = ViScriptRecipe.MOD_ID)
    private static void openRecipeSource(RPCSender sender, String relativePath, CompoundTag fileTag, int index) {
        if (sender.isServer()) loadProject(relativePath, fileTag, index);
    }

    private static void loadProject(String relativePath, CompoundTag fileTag, int index) {
        var editorWindow = getCurrentEditorWindow();
        if (editorWindow == null) {
            return;
        }
        var editor = editorWindow.getCurrentEditor();
        if (editor == null) {
            return;
        }

        var project = new RecipeProject();
        project.deserializeProject(Platform.getFrozenRegistry(), fileTag == null ? new CompoundTag() : fileTag);
        var file = RecipeAssetPaths.recipeDirectory().resolve(relativePath).normalize().toFile();
        try {
            editor.loadProject(project, file);
            var entries = project.getRecipeFile().getEntries();
            if (index >= 0 && index < entries.size()) project.selectEntry(entries.get(index));
        } catch (Exception e) {
            ViScriptRecipe.LOGGER.error("Failed to load recipe editor project from {}", file, e);
        }
    }

    private static EditorWindow getCurrentEditorWindow() {
        var screen = Minecraft.getInstance().screen;
        if (screen instanceof ModularUIContainerScreen containerScreen
                && containerScreen.getMenu() instanceof ModularUIContainerMenu menu
                && menu.getModularUI().ui.rootElement instanceof EditorWindow editorWindow) {
            return editorWindow;
        }
        if (screen instanceof ModularUIScreen modularUIScreen
                && modularUIScreen.modularUI.ui.rootElement instanceof EditorWindow editorWindow) {
            return editorWindow;
        }
        return null;
    }
}
