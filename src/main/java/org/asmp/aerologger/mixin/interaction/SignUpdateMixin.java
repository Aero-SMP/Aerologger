package org.asmp.aerologger.mixin.interaction;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ServerboundSignUpdatePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.asmp.aerologger.db.DatabaseManager;
import org.asmp.aerologger.db.LogRecord;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;

@Mixin(ServerGamePacketListenerImpl.class)
public abstract class SignUpdateMixin {

    @Inject(method = "handleSignUpdate", at = @At("TAIL"))
    private void aerologger$onSignUpdate(ServerboundSignUpdatePacket packet, CallbackInfo ci) {
        ServerGamePacketListenerImpl listener = (ServerGamePacketListenerImpl) (Object) this;
        ServerPlayer player = listener.player;
        if (player == null) return;

        Level level = player.level();
        if (level.isClientSide()) return;

        BlockPos pos = packet.getPos();
        BlockEntity be = level.getBlockEntity(pos);

        if (be instanceof SignBlockEntity) {
            BlockState state = level.getBlockState(pos);
            String blockId = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
            String dimension = level.dimension().location().toString();

            boolean isFront = packet.isFrontText();
            String sideLabel = isFront ? "Front" : "Back";

            String[] lines = packet.getLines();
            List<String> formattedLines = new ArrayList<>();
            for (String line : lines) {
                formattedLines.add("\"" + (line != null ? line : "") + "\"");
            }

            String textSummary = String.join(" ", formattedLines);
            String blockData = "[" + sideLabel + "] " + textSummary;

            DatabaseManager.queueLog(new LogRecord(
                    System.currentTimeMillis(),
                    player.getUUID().toString(),
                    player.getGameProfile().getName(),
                    "sign-edit",
                    dimension,
                    pos.getX(), pos.getY(), pos.getZ(),
                    blockId,
                    blockData
            ));
        }
    }
}