package dev.hyperspacewormholes.hyperspace;

import com.cobblemon.mod.common.pokemon.Pokemon;
import com.google.common.collect.Iterables;
import com.google.gson.*;
import java.io.Reader;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

// Whoever beats a Mega gets its stone. Mega Showdown's files say which one that is
final class MegaStones {
    private static final FileToIdConverter FILES = FileToIdConverter.json("mega_showdown/mega");

    static void give(List<ServerPlayer> players, Pokemon pokemon) {
        String aspect = BossSpawns.getMegaAspect(pokemon);
        if (aspect.isEmpty() || players.isEmpty()) return;
        String species = pokemon.getSpecies().getName();
        for (var file : FILES.listMatchingResources(players.getFirst().server.getResourceManager()).entrySet()) {
            try (Reader reader = file.getValue().openAsReader()) {
                JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
                ResourceLocation stone = FILES.fileToId(file.getKey());
                if (!isStoneFor(json, species, aspect) || !BuiltInRegistries.ITEM.containsKey(stone)) continue;
                for (ServerPlayer player : players) Tasks.give(player, new ItemStack(BuiltInRegistries.ITEM.get(stone)));
                return;
            } catch (Exception e) {
                Hyperspace.LOGGER.warn("Couldn't read mega stone file {}", file.getKey(), e);
            }
        }
    }

    private static boolean isStoneFor(JsonObject stone, String species, String megaAspect) {
        if (!Iterables.any(stone.getAsJsonArray("pokemons"), name -> name.getAsString().equalsIgnoreCase(species))) return false;
        JsonArray aspects = stone.getAsJsonObject("aspect_conditions").getAsJsonObject("apply").getAsJsonArray("aspects");
        return aspects.contains(new JsonPrimitive(MegaForm.MEGA_CONDITION + megaAspect));
    }
}
