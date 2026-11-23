package org.asmp.aerologger.mixin.interaction;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ServerboundEditBookPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.item.ItemStack;
import org.asmp.aerologger.db.DatabaseManager;
import org.asmp.aerologger.db.LogRecord;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
public abstract class BookInteractionMixin {

    @Shadow public ServerPlayer player;

    @Inject(method = "handleEditBook", at = @At("RETURN"))
    private void aerologger$onBookEdit(ServerboundEditBookPacket packet, CallbackInfo ci) {
        if (player == null || player.level().isClientSide()) return;

        int slot = packet.slot();
        ItemStack stack = player.getInventory().getItem(slot);

        if (!stack.isEmpty()) {
            String dimension = player.level().dimension().location().toString();
            String itemId = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();

            String action = packet.title().isPresent() ? "book-sign" : "book-edit";
            String title = packet.title().orElse("Untitled");
            int pages = packet.pages().size();

            DatabaseManager.queueLog(new LogRecord(System.currentTimeMillis(), player.getUUID().toString(), player.getGameProfile().getName(), action, dimension, player.getBlockX(), player.getBlockY(), player.getBlockZ(), itemId, "Title: \"" + title + "\" | Pages: " + pages));
        }
    }
}