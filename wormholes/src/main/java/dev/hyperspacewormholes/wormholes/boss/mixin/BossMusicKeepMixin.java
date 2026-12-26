package dev.hyperspacewormholes.wormholes.boss.mixin;

import com.cobblemon.mod.common.client.net.battle.BattleMusicHandler;
import com.cobblemon.mod.common.client.sound.BattleMusicController;
import com.cobblemon.mod.common.client.sound.instances.BattleMusicInstance;
import com.cobblemon.mod.common.net.messages.client.battle.BattleMusicPacket;
import dev.hyperspacewormholes.wormholes.Wormholes;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Stops a boss theme from restarting while it's already playing. */
@Mixin(value = BattleMusicHandler.class, remap = false)
public abstract class BossMusicKeepMixin {
    @Inject(method = "handle", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$keepBossTheme(BattleMusicPacket packet, Minecraft client, CallbackInfo ci) {
        ResourceLocation music = packet.getMusic();
        if (music == null || !music.getNamespace().equals(Wormholes.MOD_ID)) return;
        BattleMusicInstance current = BattleMusicController.INSTANCE.getMusic();
        if (music.equals(current.getLocation()) && !current.isFading() && client.getSoundManager().isActive(current)) ci.cancel();
    }
}
