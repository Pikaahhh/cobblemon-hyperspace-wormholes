package dev.hyperspacewormholes.wormholes.ride;

import com.cobblemon.mod.common.CobblemonEntities;
import com.cobblemon.mod.common.api.pokemon.PokemonProperties;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.pokemon.Pokemon;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.boss.Boss;
import java.util.*;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.Entity;

final class NecrozmaPrizes {
    private static final String TAG = "hyperspace_wormholes.necrozma_prize";
    private static final int OWNER_GONE_TICKS = 600;

    private final ServerLevel level;
    private final float yaw;
    private final Map<PokemonEntity, UUID> prizes = new LinkedHashMap<>();
    private final Map<UUID, Integer> ticksAway = new HashMap<>();

    NecrozmaPrizes(ServerLevel level, float yaw) {
        this.level = level;
        this.yaw = yaw;
    }

    static boolean isLeftover(Entity entity) {
        return entity.getTags().contains(TAG) && !PrizeOwners.isPrize(entity);
    }

    void spawn(PokemonEntity boss, List<ServerPlayer> winners) {
        for (ServerPlayer player : winners) {
            try {
                Pokemon pokemon = boss.getPokemon().clone(true, level.registryAccess());
                pokemon.getPersistentData().remove(Boss.DATA_TAG);
                PokemonEntity copy = new PokemonEntity(level, pokemon, CobblemonEntities.POKEMON);
                StaticPokemon.standAt(copy, boss.position(), yaw);
                PokemonProperties.Companion.parse("uncatchable=false").apply(copy);
                NecrozmaFight.prepareEntity(level, copy, TAG);
                PrizeOwners.add(copy, player.getUUID());
                prizes.put(copy, player.getUUID());
                level.addFreshEntity(copy);
            } catch (RuntimeException e) {
                Wormholes.LOGGER.error("[necrozma] couldn't make the Necrozma of {}", player.getName().getString(), e);
            }
        }
    }

    void tick() {
        prizes.entrySet().removeIf(prize -> tickPrize(prize.getKey(), prize.getValue()));
    }

    private boolean tickPrize(PokemonEntity copy, UUID owner) {
        // The level doesn't list players on the death screen but the server does
        ServerPlayer player = level.getServer().getPlayerList().getPlayer(owner);
        if (player != null && player.level() == level) {
            ticksAway.remove(owner);
        } else {
            int away = ticksAway.merge(owner, 1, Integer::sum);
            if (away > OWNER_GONE_TICKS && !copy.isRemoved()) copy.discard();
        }

        if (copy.isRemoved()) {
            PrizeOwners.remove(copy);
            ticksAway.remove(owner);
            return true;
        }
        copy.setNoAi(true);
        StaticPokemon.setYaw(copy, yaw);
        return false;
    }

    boolean isEmpty() {
        return prizes.isEmpty();
    }

    void remove() {
        for (PokemonEntity copy : prizes.keySet()) {
            PrizeOwners.remove(copy);
            if (!copy.isRemoved()) copy.discard();
        }
    }
}
