package dev.hyperspacewormholes.hyperspace;

import com.cobblemon.mod.common.api.moves.Move;
import com.google.gson.JsonParser;
import java.io.Reader;
import java.nio.file.Files;
import java.util.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforgespi.locating.IModFile;

public class MoveSounds {
    private static final Set<String> cobblemonSounds = new HashSet<>();

    static void playUse(ServerLevel level, Vec3 pos, Move move) {
        String sound = "move." + move.getName().toLowerCase(Locale.ROOT) + ".actor";
        if (!exists(sound)) sound += "_1";
        if (exists(sound)) play(level, pos, sound);
    }

    static void playHit(ServerLevel level, Vec3 pos, Move move) {
        String sound = "move." + move.getName().toLowerCase(Locale.ROOT) + ".target";
        if (!exists(sound)) sound = "impact." + move.getType().getName().toLowerCase(Locale.ROOT);
        play(level, pos, sound);
    }

    private static void play(ServerLevel level, Vec3 pos, String sound) {
        SoundEvent event = SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath("cobblemon", sound));
        level.playSound(null, pos.x, pos.y, pos.z, event, SoundSource.NEUTRAL, 1f, 1f);
    }

    // Servers don't load sounds and have to read Cobblemon's own file instead
    private static boolean exists(String sound) {
        if (cobblemonSounds.isEmpty()) {
            IModFile cobblemon = ModList.get().getModFileById("cobblemon").getFile();
            try (Reader reader = Files.newBufferedReader(cobblemon.findResource("assets", "cobblemon", "sounds.json"))) {
                cobblemonSounds.addAll(JsonParser.parseReader(reader).getAsJsonObject().keySet());
            } catch (Exception ignored) {}
        }
        return cobblemonSounds.contains(sound);
    }
}
