package dev.hyperspacewormholes.hyperspace;

import com.cobblemon.mod.common.CobblemonEntities;
import com.cobblemon.mod.common.api.pokemon.PokemonProperties;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.pokemon.Pokemon;
import dev.hyperspacewormholes.wormholes.boss.Boss;
import dev.hyperspacewormholes.wormholes.ride.PrizeOwners;
import java.util.*;
import net.minecraft.server.level.*;
import net.minecraft.world.phys.Vec3;

final class HoopaPrizes {
    static final UUID NOBODY = new UUID(0, 0);
    private static final float TURN_STEP = 12;

    private final Map<PokemonEntity, UUID> prizes = new LinkedHashMap<>();

    void spawn(ServerLevel level, PokemonEntity boss, String properties, List<ServerPlayer> players) {
        Vec3 pos = HoopaSpots.findGround(level, boss.position().add(0, 4, 0), boss.position());
        for (ServerPlayer player : players) {
            try {
                PokemonEntity copy = createCopy(level, boss, properties, pos);
                PrizeOwners.add(copy, player.getUUID());
                prizes.put(copy, player.getUUID());
                level.addFreshEntity(copy);
                Hyperspace.LOGGER.debug("[hoopa] little Hoopa for {}: {}", player.getName().getString(), copy.getUUID());
            } catch (RuntimeException ex) {
                Hyperspace.LOGGER.error("[hoopa] couldn't make the Hoopa of {}", player.getName().getString(), ex);
            }
        }
    }

    private static PokemonEntity createCopy(ServerLevel level, PokemonEntity boss, String properties, Vec3 pos) {
        Pokemon pokemon = boss.getPokemon().clone(true, level.registryAccess());
        pokemon.getPersistentData().remove(Boss.DATA_TAG); // or you'd catch something that still thinks it's a boss
        pokemon.heal();
        PokemonEntity copy = new PokemonEntity(level, pokemon, CobblemonEntities.POKEMON);
        copy.moveTo(pos.x, pos.y, pos.z, boss.getYRot(), 0f);
        copy.setNoAi(true);
        HoopaEvent.makeUntouchable(copy);
        PokemonProperties.Companion.parse(properties + " uncatchable=false").apply(copy);
        return copy;
    }

    void tick(ServerLevel level) {
        prizes.entrySet().removeIf(prize -> {
            PokemonEntity copy = prize.getKey();
            ServerPlayer owner = level.getServer().getPlayerList().getPlayer(prize.getValue());
            boolean ownerLeft = owner == null || owner.level() != level;
            if (!ownerLeft && !copy.isRemoved()) {
                HoopaBody.turnTowards(copy, owner.position(), TURN_STEP);
                return false;
            }
            if (!copy.isRemoved()) copy.discard();
            PrizeOwners.remove(copy);
            return true;
        });
    }

    boolean isEmpty() {
        return prizes.isEmpty();
    }

    void remove() {
        for (PokemonEntity copy : prizes.keySet()) {
            PrizeOwners.remove(copy);
            Scenes.remove(copy);
        }
        prizes.clear();
    }
}
