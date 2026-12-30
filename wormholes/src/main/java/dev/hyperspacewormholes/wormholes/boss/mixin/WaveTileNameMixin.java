package dev.hyperspacewormholes.wormholes.boss.mixin;

import com.cobblemon.mod.common.api.battles.model.actor.ActorType;
import com.cobblemon.mod.common.client.battle.*;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.network.chat.MutableComponent;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "com.cobblemon.mod.common.client.gui.battle.subscreen.BattleTargetSelection$TargetTile", remap = false)
public abstract class WaveTileNameMixin {
    @Shadow
    @Final
    private ActiveClientBattlePokemon target;

    @ModifyExpressionValue(method = "render", at = @At(value = "INVOKE",
            target = "Lcom/cobblemon/mod/common/client/battle/ClientBattleActor;getDisplayName"))
    private MutableComponent hyperspace_wormholes$ownName(MutableComponent actorName) {
        ClientBattlePokemon pokemon = target.getBattlePokemon();
        boolean isWild = target.getActor().getType() == ActorType.WILD;
        return pokemon != null && isWild ? pokemon.getDisplayName() : actorName;
    }
}
