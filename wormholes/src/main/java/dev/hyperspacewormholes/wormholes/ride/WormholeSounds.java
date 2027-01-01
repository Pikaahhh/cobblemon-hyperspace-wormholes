package dev.hyperspacewormholes.wormholes.ride;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

public final class WormholeSounds {
    public static void playOpen(ServerLevel level, Vec3 pos, float volume, float pitch) {
        playSound(level, SoundEvents.END_PORTAL_SPAWN, pos, volume, pitch, 128);
    }

    public static void playRumble(ServerLevel level, Vec3 pos) {
        playSound(level, SoundEvents.WARDEN_EMERGE, pos, 2f, 0.7f, 160);
    }

    public static void playCry(PokemonEntity entity) {
        entity.cry();
        ResourceLocation cry = entity.getPokemon().getSpecies().getResourceIdentifier().withPath(name -> "pokemon." + name + ".cry");
        OwnEncounters.runForViewerOf(entity, () -> playSound((ServerLevel) entity.level(), SoundEvent.createVariableRangeEvent(cry),
                entity.getEyePosition(), 1.5f, 1f, 96));
    }

    // Minecraft doesn't play sounds from far away but it does play quiet ones next to the player
    private static void playSound(ServerLevel level, SoundEvent sound, Vec3 pos, float volume, float pitch, double range) {
        long seed = level.getRandom().nextLong();
        for (ServerPlayer player : level.players()) {
            double distance = Math.hypot(player.getX() - pos.x, player.getZ() - pos.z);
            if (!OwnEncounters.canHear(player) || distance > range) continue;
            Vec3 ear = player.getEyePosition();
            boolean isFar = ear.distanceTo(pos) > 16 * Math.max(1f, volume) * 0.8;
            Vec3 soundPos = pos;
            float loudness = volume;
            if (isFar) {
                soundPos = ear.add(pos.subtract(ear).normalize().scale(4));
                loudness = Mth.lerp((float) (distance / range), 1f, 0.3f);
            }
            player.connection.send(new ClientboundSoundPacket(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound), SoundSource.NEUTRAL,
                    soundPos.x, soundPos.y, soundPos.z, loudness, pitch, seed));
        }
    }
}
