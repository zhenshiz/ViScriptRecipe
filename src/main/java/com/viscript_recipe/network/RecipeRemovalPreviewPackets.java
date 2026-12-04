package com.viscript_recipe.network;

import com.lowdragmc.lowdraglib2.networking.rpc.RPCPacket;
import com.lowdragmc.lowdraglib2.networking.rpc.RPCPacketDistributor;
import com.lowdragmc.lowdraglib2.syncdata.rpc.RPCSender;
import com.viscript_recipe.ViScriptRecipe;
import com.viscript_recipe.data.RecipeRemovalRule;
import com.viscript_recipe.gui.editor.RecipePreviewRequest;
import com.viscript_recipe.recipe.RecipeOverrideManager;
import net.minecraft.commands.Commands;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.crafting.RecipeHolder;

import java.util.ArrayList;

/** 按服务端上次加载的文件顺序预览草稿，回复仅包含数量及当前页的配方 ID。 */
public final class RecipeRemovalPreviewPackets {
    public static final String REQUEST = ViScriptRecipe.MOD_ID + ":preview_removal_rules";
    private static final String REPLY = ViScriptRecipe.MOD_ID + ":removal_rule_matches";
    public static final int PAGE_SIZE = 40;

    private RecipeRemovalPreviewPackets() {}

    @RPCPacket(value = REQUEST, modId = ViScriptRecipe.MOD_ID)
    private static void request(RPCSender sender, int ticket, String path, ListTag rules, int selected, int page, String recipeId) {
        var player = sender.asPlayer();
        if (player == null) return;
        var reply = new CompoundTag();
        if (player.hasPermissions(Commands.LEVEL_OWNERS)) {
            reply = preview(player, path, rules, selected, Math.max(0, page), recipeId);
        }
        RPCPacketDistributor.rpcToPlayer(player, REPLY, ticket, reply);
    }

    private static CompoundTag preview(ServerPlayer player, String path, ListTag rules, int selected, int page, String recipeId) {
        var provider = player.registryAccess();
        var candidates = RecipeOverrideManager.recipesBeforeFile(player.server.getRecipeManager(), path);
        var reply = new CompoundTag();
        RecipeHolder<?> existing = null;
        if (!recipeId.isEmpty()) {
            var id = ResourceLocation.tryParse(recipeId);
            existing = candidates.stream().filter(holder -> holder.id().equals(id)).findFirst().orElse(null);
            reply.putBoolean("exists", existing != null);
            if (existing == null) return reply;
        }

        var counts = new int[rules.size()];
        var matches = new ArrayList<String>();
        for (int i = 0; i < rules.size(); i++) {
            var rule = new RecipeRemovalRule();
            try {
                rule.deserializeNBT(provider, rules.getCompound(i));
                var predicate = rule.compile(provider, null);
                if (existing != null) {
                    if (rule.isEnabled() && predicate.test(existing)) {
                        reply.putBoolean("exists", false);
                        break;
                    }
                } else for (var holder : candidates) {
                    if (predicate.test(holder)) {
                        counts[i]++;
                        if (i == selected) matches.add(holder.id().toString());
                    }
                }
            } catch (IllegalArgumentException e) {
                counts[i] = -1;
            }
        }
        if (existing == null) {
            matches.sort(String::compareTo);
            int lastPage = Math.max(0, (matches.size() - 1) / PAGE_SIZE);
            int shown = Math.min(page, lastPage);
            var ids = new ListTag();
            matches.stream().skip((long) shown * PAGE_SIZE).limit(PAGE_SIZE).forEach(id -> ids.add(StringTag.valueOf(id)));
            reply.put("ids", ids);
            reply.putIntArray("counts", counts);
            reply.putInt("page", shown);
        }
        return reply;
    }

    @RPCPacket(value = REPLY, modId = ViScriptRecipe.MOD_ID)
    private static void reply(RPCSender sender, int ticket, CompoundTag result) {
        if (sender.isServer()) RecipePreviewRequest.complete(ticket, result);
    }
}
