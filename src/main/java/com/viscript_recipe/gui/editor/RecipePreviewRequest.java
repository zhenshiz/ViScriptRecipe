package com.viscript_recipe.gui.editor;

import com.lowdragmc.lowdraglib2.networking.rpc.RPCPacketDistributor;
import com.viscript_recipe.data.RecipeRemovalRule;
import com.viscript_recipe.network.RecipeRemovalPreviewPackets;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Consumer;

public final class RecipePreviewRequest {
    private static final Map<RecipePreviewRequest, Integer> PENDING = new WeakHashMap<>();
    private static int nextTicket;
    private final Consumer<CompoundTag> onReply;

    RecipePreviewRequest(Consumer<CompoundTag> onReply) {
        this.onReply = onReply;
    }

    void cancel() {
        PENDING.remove(this);
    }

    void send(RecipeProject project, List<RecipeRemovalRule> rules, int selected, int page, String id) {
        cancel();
        var client = Minecraft.getInstance();
        if (client.level == null || client.getConnection() == null) {
            onReply.accept(new CompoundTag());
            return;
        }
        var tags = new ListTag();
        for (var rule : rules) tags.add(rule.serializeNBT(client.level.registryAccess()));
        int ticket = ++nextTicket;
        PENDING.put(this, ticket);
        RPCPacketDistributor.rpcToServer(RecipeRemovalPreviewPackets.REQUEST, ticket, project.previewPath(), tags, selected, page, id);
    }

    public static void complete(int ticket, CompoundTag result) {
        var owner = PENDING.entrySet().stream().filter(e -> e.getValue() == ticket)
                .map(Map.Entry::getKey).findFirst().orElse(null);
        if (owner != null) {
            owner.cancel();
            owner.onReply.accept(result);
        }
    }
}
