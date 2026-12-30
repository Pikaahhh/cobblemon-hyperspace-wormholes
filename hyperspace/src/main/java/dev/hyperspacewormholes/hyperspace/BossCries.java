package dev.hyperspacewormholes.hyperspace;

import com.cobblemon.mod.common.pokemon.Species;
import java.util.*;
import net.minecraft.core.Holder;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.*;
import net.minecraft.util.RandomSource;

class BossCries {
    private static final int LAST_REAL_DEX = 1025;
    private static final int ECHO_TICKS = 8;
    private static final float[] ECHO_VOLUMES = {0.55f, 0.3f, 0.15f};

    private static final List<Echo> echoes = new ArrayList<>();

    private record Echo(ServerPlayer player, Holder<SoundEvent> sound, int playAt, float volume) {}

    static void play(ServerPlayer player, Species species, RandomSource random) {
        // Pokemon from other mods are numbered after the real ones and only have their own cry
        int dex = species.getNationalPokedexNumber();
        ResourceLocation cry = Hyperspace.id("cry." + dex);
        if (dex > LAST_REAL_DEX) {
            String path = species.getResourceIdentifier().getPath();
            cry = ResourceLocation.fromNamespaceAndPath("cobblemon", "pokemon." + path + ".cry");
        }
        Holder<SoundEvent> sound = Holder.direct(SoundEvent.createVariableRangeEvent(cry));
        send(player, sound, 1f, random);
        int now = player.server.getTickCount();
        for (int i = 0; i < ECHO_VOLUMES.length; i++) {
            echoes.add(new Echo(player, sound, now + ECHO_TICKS * (i + 1), ECHO_VOLUMES[i]));
        }
    }

    static void playEchoes(int now) {
        echoes.removeIf(echo -> {
            if (now < echo.playAt) return false;
            if (!echo.player.isRemoved()) send(echo.player, echo.sound, echo.volume, echo.player.getRandom());
            return true;
        });
    }

    static void clear() {
        echoes.clear();
    }

    private static void send(ServerPlayer player, Holder<SoundEvent> sound, float volume, RandomSource random) {
        player.connection.send(new ClientboundSoundPacket(sound, SoundSource.NEUTRAL, player.getX(), player.getY(), player.getZ(),
                volume, 1f, random.nextLong()));
    }
}
