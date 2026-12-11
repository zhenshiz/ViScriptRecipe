package com.viscript_recipe.network;

import com.lowdragmc.lowdraglib2.networking.rpc.RPCPacket;
import com.lowdragmc.lowdraglib2.networking.rpc.RPCPacketDistributor;
import com.lowdragmc.lowdraglib2.syncdata.rpc.RPCSender;
import com.viscript_recipe.Config;
import com.viscript_recipe.ViScriptRecipe;
import com.viscript_recipe.command.ViScriptRecipeCommands;
import com.viscript_recipe.gui.editor.RecipeSourceChooser;
import com.viscript_recipe.network.s2c.RecipeEditorS2CPayload;
import com.viscript_recipe.recipe.RecipeOverrideManager;
import com.viscript_recipe.recipe.importer.RecipeImportResult;
import com.viscript_recipe.recipe.importer.RecipeImporter;
import net.minecraft.commands.Commands;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** 客户端按配方 ID 请求来源。文件路径只在多来源选择时发送。 */
public final class RecipeSourcePackets {
    private static final String OPEN = ViScriptRecipe.MOD_ID + ":request_recipe_source";
    private static final String CHOOSE = ViScriptRecipe.MOD_ID + ":choose_recipe_source";
    private static final String CATALOG = ViScriptRecipe.MOD_ID + ":request_import_catalog";
    private static final String IMPORT = ViScriptRecipe.MOD_ID + ":request_recipe_import";

    private RecipeSourcePackets() {}

    public static void request(ResourceLocation id, String selectedFile) {
        RPCPacketDistributor.rpcToServer(OPEN, id, selectedFile);
    }

    /**
     * 获取服务端当前可导入的配方标识和类型，用于编辑器搜索。
     *
     * @param request 接收目录的视图请求标识
     */
    public static void requestCatalog(String request) {
        RPCPacketDistributor.rpcToServer(CATALOG, request);
    }

    @RPCPacket(value = CATALOG, modId = ViScriptRecipe.MOD_ID)
    private static void catalog(RPCSender sender, String request) {
        var player = sender.asPlayer();
        if (player == null || !player.hasPermissions(Commands.LEVEL_OWNERS)) return;
        var batch = new CompoundTag();
        int count = 0;
        var manager = player.server.getRecipeManager();
        for (var holder : manager.getRecipes()) {
            if (!RecipeImporter.canImport(manager, holder)) continue;
            var type = RecipeImporter.recipeTypeName(holder);
            if (!batch.contains(type)) batch.put(type, new ListTag());
            batch.getList(type, Tag.TAG_STRING).add(StringTag.valueOf(holder.id().toString()));
            if (++count == 512) {
                RPCPacketDistributor.rpcToPlayer(player, RecipeEditorS2CPayload.IMPORT_CATALOG, request, batch, false);
                batch = new CompoundTag();
                count = 0;
            }
        }
        RPCPacketDistributor.rpcToPlayer(player, RecipeEditorS2CPayload.IMPORT_CATALOG, request, batch, true);
    }

    /**
     * 从服务器导入原始配方，保留客户端配方同步时可能展开的标签和省略的字段。
     *
     * @param id 已加载配方的标识
     * @param request 当前编辑视图的请求标识
     */
    public static void requestImport(ResourceLocation id, String request) {
        RPCPacketDistributor.rpcToServer(IMPORT, id, request);
    }

    @RPCPacket(value = IMPORT, modId = ViScriptRecipe.MOD_ID)
    private static void importRecipe(RPCSender sender, ResourceLocation id, String request) {
        var player = sender.asPlayer();
        if (player == null) return;
        var provider = player.registryAccess();
        var manager = player.server.getRecipeManager();
        var result = player.hasPermissions(Commands.LEVEL_OWNERS)
                ? manager.byKey(id).map(holder -> RecipeImporter.importHolder(manager, holder, provider))
                        .orElseGet(() -> RecipeImportResult.failure("viscript_recipe.editor.import_recipe.error.not_found", id.toString()))
                : RecipeImportResult.failure("commands.generic.permission");
        var entries = new ListTag();
        for (var entry : result.entries()) entries.add(entry.serializeNBT(provider));
        RPCPacketDistributor.rpcToPlayer(player, RecipeEditorS2CPayload.IMPORTED_RECIPE, request, entries, result.message());
    }

    @RPCPacket(value = OPEN, modId = ViScriptRecipe.MOD_ID)
    private static void open(RPCSender sender, ResourceLocation id, String selectedFile) {
        var player = sender.asPlayer();
        if (player == null || !player.hasPermissions(Commands.LEVEL_OWNERS) || !Config.JEI_EDITOR_BUTTON.get()) return;
        var sources = RecipeOverrideManager.editorSources(player.server.getRecipeManager(), id);
        if (selectedFile.isEmpty() && sources.size() > 1) {
            var paths = new ListTag();
            sources.keySet().forEach(path -> paths.add(StringTag.valueOf(path)));
            RPCPacketDistributor.rpcToPlayer(player, CHOOSE, id, paths);
            return;
        }
        String path = selectedFile.isEmpty() && sources.size() == 1 ? sources.keySet().iterator().next() : selectedFile;
        var index = sources.get(path);
        if (index == null) {
            player.sendSystemMessage(Component.translatable("viscript_recipe.jei.source_changed"));
            return;
        }
        ViScriptRecipeCommands.openSourceFile(player, path, id, index);
    }

    @RPCPacket(value = CHOOSE, modId = ViScriptRecipe.MOD_ID)
    private static void choose(RPCSender sender, ResourceLocation id, ListTag paths) {
        if (sender.isServer()) RecipeSourceChooser.show(id, paths.stream().map(Tag::getAsString).toList());
    }
}
