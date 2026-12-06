package org.asmp.aerologger.mixin.interaction;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.network.FilteredText;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import org.asmp.aerologger.db.Action;
import org.asmp.aerologger.db.DatabaseManager;
import org.asmp.aerologger.db.LogRecord;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * Rewrite sign edit logging into a smaller targeted mixin
 * with a small check to deduplicate rows in the case of some
 * dumdums opening and closing the sign
 */
@Mixin(SignBlockEntity.class)
public abstract class SignTextMixin {

    @Inject(method = "updateSignText", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/entity/SignBlockEntity;updateText(Ljava/util/function/UnaryOperator;Z)Z"))
    private void aerologger$onSignEdit(Player player, boolean isFrontText, List<FilteredText> filteredText, CallbackInfo ci) {
        SignBlockEntity sign = (SignBlockEntity) (Object) this;
        SignText old = sign.getText(isFrontText);
        if (IntStream.range(0, filteredText.size()).allMatch(i -> old.getMessage(i, false).getString().equals(filteredText.get(i).raw()))) return;

        BlockPos pos = sign.getBlockPos();
        String lines = filteredText.stream().map(text -> "\"" + text.raw() + "\"").collect(Collectors.joining(" "));

        DatabaseManager.queueLog(new LogRecord(
                System.currentTimeMillis(),
                player.getUUID(),
                player.getGameProfile().getName(),
                sign.getLevel().dimension().location().toString(),
                pos.getX(), pos.getY(), pos.getZ(),
                Action.SIGN_EDIT,
                BuiltInRegistries.BLOCK.getKey(sign.getBlockState().getBlock()).toString(),
                null,
                null,
                (isFrontText ? "[Front] " : "[Back] ") + lines
        ));
    }
}
