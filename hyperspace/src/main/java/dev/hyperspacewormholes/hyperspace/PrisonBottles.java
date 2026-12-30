package dev.hyperspacewormholes.hyperspace;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.pokemon.Pokemon;
import dev.hyperspacewormholes.wormholes.Wormholes;
import java.util.*;
import java.util.function.DoubleFunction;
import net.minecraft.core.particles.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.Vec3;

final class PrisonBottles {
    private static final ResourceLocation ITEM_ID = ResourceLocation.fromNamespaceAndPath("mega_showdown", "prison_bottle");
    private static final String MSD_EFFECT = "com.github.yajatkaul.mega_showdown.api.codec.Effect";
    private static final String BOTTLE_EFFECT = "mega_showdown:prison_bottle";
    private static final int SPARKLE_EVERY = 4;

    private final Map<UUID, ItemEntity> bottles = new LinkedHashMap<>();

    void place(ServerLevel level, List<ServerPlayer> players, DoubleFunction<Vec3> findSpot) {
        Item bottle = BuiltInRegistries.ITEM.get(ITEM_ID);
        if (bottle == Items.AIR) {
            Hyperspace.LOGGER.warn("[hoopa] no {} item, so no Prison Bottles", ITEM_ID);
            return;
        }
        for (ServerPlayer player : players) {
            if (player.getExistingData(Wormholes.PRISON_BOTTLE_TAKEN).orElse(false)) continue;
            Vec3 pos = findSpot.apply((bottles.size() - (players.size() - 1) / 2.0) * 1.5);
            ItemEntity item = new ItemEntity(level, pos.x, pos.y + 0.1, pos.z, new ItemStack(bottle));
            item.setDeltaMovement(Vec3.ZERO);
            item.setTarget(player.getUUID());
            item.setUnlimitedLifetime();
            item.setGlowingTag(true);
            level.addFreshEntity(item);
            bottles.put(player.getUUID(), item);
            Hyperspace.LOGGER.debug("[hoopa] a Prison Bottle for {}", player.getName().getString());
        }
    }

    void tick(ServerLevel level, int ticks) {
        bottles.entrySet().removeIf(entry -> {
            ItemEntity item = entry.getValue();
            if (!item.isRemoved()) {
                if (ticks % SPARKLE_EVERY == 0) sparkle(level, item, ticks);
                return false;
            }
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(entry.getKey());
            if (player != null && player.getInventory().hasAnyMatching(stack -> stack.is(BuiltInRegistries.ITEM.get(ITEM_ID)))) {
                player.setData(Wormholes.PRISON_BOTTLE_TAKEN, true);
                Hyperspace.LOGGER.debug("[hoopa] {} took their Prison Bottle", player.getName().getString());
            }
            return true;
        });
    }

    private static void sparkle(ServerLevel level, ItemEntity item, int ticks) {
        ParticleOptions particle = ticks % (SPARKLE_EVERY * 2) == 0 ? ParticleTypes.WAX_ON : ParticleTypes.END_ROD;
        level.sendParticles(particle, item.getX(), item.getY() + 0.4, item.getZ(), 2, 0.2, 0.25, 0.2, 0.01);
    }

    static void playBottleEffect(PokemonEntity hoopa) {
        try {
            Class<?> type = Class.forName(MSD_EFFECT);
            Object effect = type.getMethod("getEffect", String.class).invoke(null, BOTTLE_EFFECT);
            type.getMethod("revertEffects", Pokemon.class, List.class, Optional.class, PokemonEntity.class)
                    .invoke(effect, hoopa.getPokemon(), List.of("djinn_state=confined"), Optional.empty(), null);
            Hyperspace.LOGGER.debug("[hoopa] Prison Bottle effect: {}", hoopa.getPokemon().getAspects());
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ex) {
            Hyperspace.LOGGER.warn("[hoopa] couldn't play the Prison Bottle effect", ex);
        }
    }

    void remove() {
        bottles.values().forEach(Entity::discard);
        bottles.clear();
    }
}
