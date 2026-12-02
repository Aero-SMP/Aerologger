package org.asmp.aerologger.mixin.interaction;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.network.FilteredText;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import org.asmp.aerologger.db.DatabaseManager;
import org.asmp.aerologger.db.LogRecord;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Rewrite sign edit logging into a smaller targeted mixin
 */
@Mixin(SignBlockEntity.class)
public abstract class SignTextMixin {

    @Inject(method = "updateSignText", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/entity/SignBlockEntity;updateText(Ljava/util/function/UnaryOperator;Z)Z", shift = At.Shift.AFTER))
    private void aerologger$onSignEdit(Player player, boolean isFrontText, List<FilteredText> filteredText, CallbackInfo ci) {
        SignBlockEntity sign = (SignBlockEntity) (Object) this;
        BlockPos pos = sign.getBlockPos();
        String lines = filteredText.stream().map(text -> "\"" + text.raw() + "\"").collect(Collectors.joining(" "));

        DatabaseManager.queueLog(new LogRecord(
                System.currentTimeMillis(),
                player.getUUID().toString(),
                player.getGameProfile().getName(),
                "sign-edit",
                sign.getLevel().dimension().location().toString(),
                pos.getX(), pos.getY(), pos.getZ(),
                BuiltInRegistries.BLOCK.getKey(sign.getBlockState().getBlock()).toString(),
                (isFrontText ? "[Front] " : "[Back] ") + lines
        ));
    }
}
