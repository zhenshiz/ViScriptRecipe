package com.viscript_recipe.command;

import com.lowdragmc.lowdraglib2.gui.factory.PlayerUIMenuType;
import com.lowdragmc.lowdraglib2.networking.rpc.RPCPacketDistributor;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegister;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.viscript_lib.gui.editor.EditorAssetFiles;
import com.viscript_lib.register.ICommand;
import com.viscript_recipe.Config;
import com.viscript_recipe.ViScriptRecipe;
import com.viscript_recipe.data.RecipeFile;
import com.viscript_recipe.gui.editor.RecipeEditor;
import com.viscript_recipe.gui.editor.RecipeProjectType;
import com.viscript_recipe.network.RecipeRegistrySnapshot;
import com.viscript_recipe.network.StructureTagSnapshot;
import com.viscript_recipe.network.s2c.RecipeEditorS2CPayload;
import com.viscript_recipe.recipe.RecipeOverrideManager;
import com.viscript_recipe.recipe.RecipeReloadSyncService;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;

@LDLRegister(registry = ICommand.COMMAND_ID, name = "recipe")
public class ViScriptRecipeCommands implements ICommand {

    @Override
    public void register(CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext commandBuildContext, Commands.CommandSelection commandSelection) {
        dispatcher.register(Commands.literal(ViScriptRecipe.MOD_ID)
                .requires(source -> source.hasPermission(Commands.LEVEL_OWNERS))
                .then(Commands.literal("editor")
                        .executes(context -> openEditor(context.getSource(), null))
                        .then(Commands.argument("file", StringArgumentType.greedyString())
                                .suggests(ViScriptRecipeCommands::suggestRecipeFiles)
                                .executes(context -> openEditor(
                                        context.getSource(),
                                        StringArgumentType.getString(context, "file")
                                ))))
                .then(Commands.literal("reload")
                        .executes(context -> reloadRecipes(context.getSource(), false))
                        .then(Commands.literal("delta")
                                .executes(context -> reloadRecipeDelta(context.getSource())))
                        .then(Commands.literal("full")
                                .executes(context -> reloadRecipes(context.getSource(), true))))
                .then(Commands.literal("status")
                        .executes(context -> showStatus(context.getSource()))));
    }

    private static int openEditor(CommandSourceStack source, String filePath) {
        return openEditor(source, filePath == null ? "" : cleanFilePathArgument(filePath), null, -1);
    }

    /**
     * 打开已由服务端来源索引确认的配方文件，并选中对应条目。
     *
     * @param player 请求打开编辑器的玩家
     * @param path 配方目录中的相对路径
     * @param recipeId 上次重载时的配方 ID
     * @param index 在该文件内成功写入此配方的条目下标
     */
    public static void openSourceFile(ServerPlayer player, String path, ResourceLocation recipeId, int index) {
        var source = player.createCommandSourceStack();
        if (source.hasPermission(Commands.LEVEL_OWNERS)) openEditor(source, path, recipeId, index);
    }

    private static boolean openEditorMenu(ServerPlayer player) {
        var server = player.server;
        RPCPacketDistributor.rpcToPlayer(player, RecipeEditorS2CPayload.SYNC_STRUCTURE_TAGS,
                StructureTagSnapshot.create(server.registryAccess()));
        RPCPacketDistributor.rpcToPlayer(player, RecipeEditorS2CPayload.SYNC_RECIPE_REGISTRIES,
                RecipeRegistrySnapshot.create(server.registryAccess()));
        return PlayerUIMenuType.openUI(player, RecipeEditor.WINDOW_ID);
    }

    private static int openEditor(CommandSourceStack source, String filePath, @Nullable ResourceLocation recipeId, int index) {
        var player = source.getPlayer();
        if (player == null) return 0;
        if (filePath.isBlank()) return openEditorMenu(player) ? 1 : 0;

        var root = RecipeProjectType.FORMAT.functionDirectory().toPath().toAbsolutePath().normalize();
        Path target;
        try {
            // 来源路径经过服务端索引核对，须保留磁盘上的空格和标点。
            target = recipeId == null ? EditorAssetFiles.resolveRuntimeFile(RecipeProjectType.FORMAT, filePath, true)
                    : root.resolve(filePath).normalize();
            if (!target.startsWith(root)) throw new IllegalArgumentException("Path outside recipe directory");
        } catch (IllegalArgumentException e) {
            source.sendFailure(Component.translatable("commands.viscript_recipe.editor.invalid_path", filePath));
            return 0;
        }

        var relativePath = normalize(root.relativize(target));
        try {
            var recipeFile = loadRecipeFile(target, player.server);
            if (recipeId != null) {
                var entries = recipeFile.getEntries();
                if (!relativePath.equals(filePath) || index < 0 || index >= entries.size() || !entries.get(index).isEnabled()
                        || !recipeId.equals(entries.get(index).getRecipeId())) {
                    source.sendFailure(Component.translatable("viscript_recipe.jei.source_changed"));
                    return 0;
                }
            }
            var tag = recipeFile.serializeNBT(player.registryAccess());
            if (!openEditorMenu(player)) return 0;
            if (recipeId == null) {
                RPCPacketDistributor.rpcToPlayer(player, RecipeEditorS2CPayload.OPEN_RECIPE_EDITOR_FILE, relativePath, tag);
            } else {
                RPCPacketDistributor.rpcToPlayer(player, RecipeEditorS2CPayload.OPEN_RECIPE_SOURCE, relativePath, tag, index);
            }
            source.sendSuccess(() -> Component.translatable(
                    Files.exists(target)
                            ? "commands.viscript_recipe.editor.opened"
                            : "commands.viscript_recipe.editor.opened_new",
                    relativePath
            ), false);
            return 1;
        } catch (Exception e) {
            ViScriptRecipe.LOGGER.error("Failed to open recipe editor file {}", target, e);
            source.sendFailure(Component.translatable("commands.viscript_recipe.editor.load_failed", relativePath));
            return 0;
        }
    }

    private static CompletableFuture<Suggestions> suggestRecipeFiles(
            CommandContext<CommandSourceStack> context,
            SuggestionsBuilder builder) {
        for (var file : EditorAssetFiles.listRuntimeFiles(RecipeProjectType.FORMAT, true)) {
            builder.suggest(file);
        }
        return builder.buildFuture();
    }

    private static String cleanFilePathArgument(String filePath) {
        var path = filePath == null ? "" : filePath.trim();
        if (path.length() >= 2) {
            var first = path.charAt(0);
            var last = path.charAt(path.length() - 1);
            if ((first == '"' && last == '"') || (first == '\'' && last == '\'')) {
                return path.substring(1, path.length() - 1).trim();
            }
        }
        return path;
    }

    private static RecipeFile loadRecipeFile(Path path, MinecraftServer server) throws IOException {
        if (!Files.exists(path)) {
            return new RecipeFile();
        }
        CompoundTag tag;
        try {
            tag = NbtIo.read(path);
        } catch (IOException rawReadError) {
            try {
                tag = NbtIo.readCompressed(path, NbtAccounter.unlimitedHeap());
            } catch (Exception compressedReadError) {
                throw rawReadError;
            }
        }
        if (tag == null) {
            try {
                tag = NbtIo.readCompressed(path, NbtAccounter.unlimitedHeap());
            } catch (Exception ignored) {
                tag = null;
            }
        }
        if (tag == null) {
            return new RecipeFile();
        }
        var recipeFile = new RecipeFile();
        recipeFile.deserializeNBT(server.registryAccess(), tag);
        return recipeFile;
    }

    private static String normalize(Path path) {
        return path.toString().replace('\\', '/');
    }

    private static int reloadRecipes(CommandSourceStack source, boolean syncTags) {
        var server = source.getServer();
        Config.reloadRuntimeConfigFromDisk();
        var result = RecipeOverrideManager.reload(server.getRecipeManager(), server.registryAccess());
        RecipeReloadSyncService.syncFullToPlayers(server, syncTags);
        source.sendSuccess(() -> Component.translatable(
                "commands.viscript_recipe.reload.success",
                result.fileCount(),
                result.entryCount(),
                result.enabledEntryCount(),
                result.appliedEntryCount(),
                result.skippedEntryCount(),
                result.failedEntryCount(),
                result.resultRecipeCount()
        ), true);
        return 1;
    }

    private static int reloadRecipeDelta(CommandSourceStack source) {
        var server = source.getServer();
        Config.reloadRuntimeConfigFromDisk();
        var deltaResult = RecipeOverrideManager.reloadDelta(server.getRecipeManager(), server.registryAccess());
        var result = deltaResult.applyResult();
        if (deltaResult.requiresFullSync()) {
            RecipeReloadSyncService.syncFullToPlayers(server, false);
            var reason = deltaResult.fallbackReason() == null
                    ? Component.translatable("commands.viscript_recipe.reload.delta.fallback.unknown")
                    : Component.translatable(deltaResult.fallbackReason().translationKey());
            source.sendSuccess(() -> Component.translatable(
                    "commands.viscript_recipe.reload.delta.fallback",
                    reason,
                    result.resultRecipeCount()
            ), true);
            return 1;
        }

        var delta = deltaResult.delta();
        RecipeReloadSyncService.syncDeltaToPlayers(server, delta);
        source.sendSuccess(() -> Component.translatable(
                "commands.viscript_recipe.reload.delta.success",
                result.fileCount(),
                result.entryCount(),
                result.enabledEntryCount(),
                result.appliedEntryCount(),
                result.skippedEntryCount(),
                result.failedEntryCount(),
                result.resultRecipeCount()
        ), true);
        return 1;
    }

    private static int showStatus(CommandSourceStack source) {
        var result = RecipeOverrideManager.getLastResult();
        source.sendSuccess(() -> Component.translatable(
                "commands.viscript_recipe.reload.status",
                result.fileCount(),
                result.entryCount(),
                result.enabledEntryCount(),
                result.appliedEntryCount(),
                result.skippedEntryCount(),
                result.failedEntryCount(),
                result.baseRecipeCount(),
                result.resultRecipeCount()
        ), false);
        return 1;
    }
}
