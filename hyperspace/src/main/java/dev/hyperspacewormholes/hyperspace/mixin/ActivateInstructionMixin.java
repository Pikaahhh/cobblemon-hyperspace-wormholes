package dev.hyperspacewormholes.hyperspace.mixin;

import com.cobblemon.mod.common.api.battles.interpreter.BattleMessage;
import com.cobblemon.mod.common.api.battles.model.PokemonBattle;
import com.cobblemon.mod.common.battles.interpreter.instructions.ActivateInstruction;
import dev.hyperspacewormholes.hyperspace.BossSpawns;
import kotlin.Unit;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// hyperspaceguard.js sends an Endure message with our marker on it, and this says what really happened
@Mixin(value = ActivateInstruction.class, remap = false)
public abstract class ActivateInstructionMixin {
    @Shadow @Final private BattleMessage message;

    @Inject(method = "postActionEffect", at = @At("TAIL"))
    private void hyperspace_wormholes$guardMessage(PokemonBattle battle, CallbackInfo ci) {
        if (!message.getRawMessage().contains("move: Endure|" + BossSpawns.GUARD_MARKER)) return;
        battle.dispatchGo(() -> {
            battle.broadcastChatMessage(Component.literal("A powerful force prevents you from knocking out this Pokemon!")
                    .withStyle(ChatFormatting.RED));
            return Unit.INSTANCE;
        });
    }
}
