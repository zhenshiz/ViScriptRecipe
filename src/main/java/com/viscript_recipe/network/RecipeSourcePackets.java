package com.viscript_recipe.network;

import com.lowdragmc.lowdraglib2.networking.rpc.RPCPacket;
import com.lowdragmc.lowdraglib2.networking.rpc.RPCPacketDistributor;
import com.lowdragmc.lowdraglib2.syncdata.rpc.RPCSender;
import com.viscript_recipe.Config;
import com.viscript_recipe.ViScriptRecipe;
import com.viscript_recipe.command.ViScriptRecipeCommands;
import com.viscript_recipe.gui.editor.RecipeSourceChooser;
import com.viscript_recipe.recipe.RecipeOverrideManager;
import net.minecraft.commands.Commands;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** 客户端按配方 ID 请求来源。文件路径只在多来源选择时发送。 */
public final class RecipeSourcePackets {
    private static final String OPEN = ViScriptRecipe.MOD_ID + ":request_recipe_source";
    private static final String CHOOSE = ViScriptRecipe.MOD_ID + ":choose_recipe_source";

    private RecipeSourcePackets() {}

    public static void request(ResourceLocation id, String selectedFile) {
        RPCPacketDistributor.rpcToServer(OPEN, id, selectedFile);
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
