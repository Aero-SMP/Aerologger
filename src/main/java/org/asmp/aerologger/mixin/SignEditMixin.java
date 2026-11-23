package org.asmp.aerologger.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.neoforged.neoforge.common.util.FakePlayer;
import org.asmp.aerologger.db.DatabaseManager;
import org.asmp.aerologger.db.LogRecord;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;
import java.util.Objects;
import java.util.function.UnaryOperator;

@Mixin(SignBlockEntity.class)
public abstract class SignEditMixin {

    @Shadow public abstract SignText getFrontText();
    @Shadow public abstract SignText getBackText();

    @Inject(method = "updateText", at = @At("RETURN"))
    private void aerologger$onSignTextUpdate(UnaryOperator<SignText> updater, boolean isFrontText, CallbackInfoReturnable<Boolean> cir) {
        SignBlockEntity sign = (SignBlockEntity) (Object) this;

        if (sign.getLevel() == null || sign.getLevel().isClientSide() || !cir.getReturnValueZ()) return;

        BlockPos pos = sign.getBlockPos();
        String dimension = sign.getLevel().dimension().location().toString();
        String blockId = BuiltInRegistries.BLOCK.getKey(sign.getBlockState().getBlock()).toString();

        String uuid = "ENVIRONMENT";
        String playerName = "Unknown";
        double minDistSq = 64.0; // 8-block max radius

        List<ServerPlayer> players = Objects.requireNonNull(sign.getLevel().getServer()).getPlayerList().getPlayers();
        for (ServerPlayer p : players) {
            if (p.level().dimension().equals(sign.getLevel().dimension()) && !(p instanceof FakePlayer)) {
                double distSq = p.blockPosition().distSqr(pos);
                if (distSq < minDistSq) {
                    minDistSq = distSq;
                    uuid = p.getUUID().toString();
                    playerName = p.getGameProfile().getName();
                }
            }
        }

        SignText updatedText = isFrontText ? getFrontText() : getBackText();
        StringBuilder lines = new StringBuilder(isFrontText ? "[Front] " : "[Back] ");
        for (int i = 0; i < 4; i++) {
            lines.append("\"").append(updatedText.getMessage(i, false).getString()).append("\" ");
        }

        DatabaseManager.queueLog(new LogRecord(
                System.currentTimeMillis(),
                uuid,
                playerName,
                "sign-edit",
                dimension,
                pos.getX(), pos.getY(), pos.getZ(),
                blockId,
                lines.toString().trim()
        ));
    }
}