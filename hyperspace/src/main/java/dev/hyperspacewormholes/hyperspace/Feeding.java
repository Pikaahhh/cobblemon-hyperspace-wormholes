package dev.hyperspacewormholes.hyperspace;

import com.cobblemon.mod.common.Cobblemon;
import com.cobblemon.mod.common.battles.BattleRegistry;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.google.common.collect.Lists;
import dev.hyperspacewormholes.wormholes.*;
import java.util.*;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import org.jetbrains.annotations.Nullable;

public class Feeding {
    private static List<PokemonEntry> feeders = List.of();
    private static final Map<UUID, Integer> LAST_CLICKS = new HashMap<>();

    public static void register() {
        HoopaFeed.register();
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> loadFeeders());
        NeoForge.EVENT_BUS.addListener((OnDatapackSyncEvent event) -> {
            // Fires for every player who joins too
            if (event.getPlayer() == null) loadFeeders();
        });
        NeoForge.EVENT_BUS.addListener(Feeding::clickPokemon);
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.RightClickItem event) -> {
            ItemStack stack = event.getItemStack();
            if (!(stack.getItem() instanceof DonutItem) || !(event.getEntity() instanceof ServerPlayer player)) return;
            event.setCancellationResult(useDonut(player, stack));
            event.setCanceled(true);
        });
    }

    private static void clickPokemon(PlayerInteractEvent.EntityInteract event) {
        ItemStack stack = event.getItemStack();
        if (!(stack.getItem() instanceof DonutItem)) return;
        if (!(event.getTarget() instanceof PokemonEntity hoopa) || !canFeed(hoopa.getPokemon())) return;
        if (event.getEntity() instanceof ServerPlayer player && !clickedTwice(player)) {
            feedHoopa(player, stack, hoopa.getPokemon(), hoopa);
        }
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
    }

    private static @Nullable PokemonEntity findSentOut(List<Pokemon> hoopas, Player player) {
        for (Pokemon hoopa : hoopas) {
            PokemonEntity entity = hoopa.getEntity();
            if (entity == null || entity.isRemoved() || entity.level() != player.level()) continue;
            if (entity.distanceToSqr(player) < 32 * 32) return entity;
        }
        return null;
    }

    private static InteractionResult useDonut(ServerPlayer player, ItemStack stack) {
        if (clickedTwice(player)) return InteractionResult.SUCCESS;
        if (Distortions.findInRange(player) == null) {
            Distortions.sendNoneNearby(player);
            return InteractionResult.SUCCESS;
        }
        List<Pokemon> hoopas = findHoopas(player);
        if (hoopas.isEmpty()) {
            player.displayClientMessage(getErrorMessage("no_hoopa"), true);
            return InteractionResult.FAIL;
        }

        PokemonEntity hoopaEntity = findSentOut(hoopas, player);
        if (hoopaEntity != null) {
            feedHoopa(player, stack, hoopaEntity.getPokemon(), hoopaEntity);
        } else {
            Pokemon hoopa = Collections.min(hoopas, Comparator.comparing(Pokemon::isFainted));
            feedHoopa(player, stack, hoopa, null);
        }
        return InteractionResult.SUCCESS;
    }

    // Clicking Hoopa can count as using the donut too and feed it twice
    private static boolean clickedTwice(Player player) {
        int tick = player.getServer().getTickCount();
        int last = LAST_CLICKS.getOrDefault(player.getUUID(), -100);
        LAST_CLICKS.put(player.getUUID(), tick);
        return tick >= last && tick - last <= 5;
    }

    private static void feedHoopa(ServerPlayer player, ItemStack stack, Pokemon hoopa, @Nullable PokemonEntity hoopaEntity) {
        Distortions.Distortion distortion = Distortions.findInRange(player);
        if (distortion == null) {
            Distortions.sendNoneNearby(player);
            return;
        }
        if (HoopaFeed.isBusy(player, distortion, hoopaEntity)) return;

        boolean playsScene = canPlayScene(player, hoopa, hoopaEntity);
        ItemStack donut = stack.copyWithCount(1);
        if (playsScene) {
            if (!Trips.ready(player.server)) return;
            boolean grounded = Portals.grounded(player.serverLevel(), distortion.base());
            if (!grounded || !Portals.fits(player.serverLevel(), distortion.base(), distortion.normal())) {
                player.sendSystemMessage(getErrorMessage(grounded ? "room" : "ground"));
                return;
            }
        } else if (!Distortions.open(player, distortion, stack)) {
            return;
        }

        if (!player.getAbilities().instabuild) stack.shrink(1);
        if (playsScene) {
            HoopaFeed.start(player, distortion, donut, hoopaEntity, hoopa);
        } else {
            Entity eater = hoopaEntity == null ? player : hoopaEntity;
            playEatEffects(player.serverLevel(), eater.position());
        }
    }

    private static boolean canPlayScene(ServerPlayer player, Pokemon hoopa, @Nullable PokemonEntity hoopaEntity) {
        if (!PokemonEntry.matches(hoopa, "hoopa")) return false;
        if (hoopaEntity != null) return !hoopaEntity.isBattling() && !hoopaEntity.isBusy();
        return !hoopa.isFainted() && BattleRegistry.getBattleByParticipatingPlayer(player) == null;
    }

    private static Component getErrorMessage(String key) {
        return Component.translatable("distortion.hyperspace_wormholes." + key).withStyle(ChatFormatting.RED);
    }

    private static void playEatEffects(ServerLevel level, Vec3 pos) {
        level.sendParticles(ParticleTypes.HEART, pos.x, pos.y + 1, pos.z, 6, 0.4, 0.4, 0.4, 0);
        level.sendParticles(ParticleTypes.PORTAL, pos.x, pos.y + 0.5, pos.z, 30, 0.3, 0.3, 0.3, 0.5);
        level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.GENERIC_EAT, SoundSource.NEUTRAL, 1f, 1.2f);
        level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.NEUTRAL, 1f, 1f);
    }

    private static List<Pokemon> findHoopas(ServerPlayer player) {
        List<Pokemon> party = Lists.newArrayList(Cobblemon.INSTANCE.getStorage().getParty(player)).stream()
                .filter(Feeding::canFeed).toList();
        if (!party.isEmpty()) return party;
        return Lists.newArrayList(Cobblemon.INSTANCE.getStorage().getPC(player)).stream()
                .filter(pokemon -> canFeed(pokemon) && pokemon.getTetheringId() == null).toList();
    }

    private static boolean canFeed(Pokemon pokemon) {
        return !PokemonEntry.matches(pokemon, "hoopa djinn_state=unbound")
                && feeders.stream().anyMatch(entry -> PokemonEntry.matches(pokemon, entry.pokemon()));
    }

    private static void loadFeeders() {
        feeders = PokemonTags.get(Hyperspace.id("can_feed_donut")).stream()
                .filter(entry -> entry.validate("can_feed_donut.json", false)).toList();
    }
}
