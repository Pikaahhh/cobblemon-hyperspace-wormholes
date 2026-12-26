package dev.hyperspacewormholes.hyperspace;

import com.cobblemon.mod.common.Cobblemon;
import com.cobblemon.mod.common.battles.BattleRegistry;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.pokemon.Pokemon;
import dev.hyperspacewormholes.wormholes.PokemonEntry;
import dev.hyperspacewormholes.wormholes.PokemonTags;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Lets players feed a donut to Hoopa at a spatial distortion. */
public class Feeding {
    private static List<PokemonEntry> feeders = List.of();
    private static final Map<UUID, Integer> lastClick = new HashMap<>();

    public static void register() {
        HoopaFeed.register();
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> feeders = loadFeeders());
        NeoForge.EVENT_BUS.addListener((OnDatapackSyncEvent event) -> {
            if (event.getPlayer() == null) feeders = loadFeeders();
        });
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.EntityInteract event) -> {
            InteractionResult result = useOn(event.getEntity(), event.getLevel(), event.getHand(), event.getTarget());
            if (result == InteractionResult.PASS) return;
            event.setCancellationResult(result);
            event.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.RightClickItem event) -> {
            InteractionResultHolder<ItemStack> result = use(event.getEntity(), event.getLevel(), event.getHand());
            if (result.getResult() == InteractionResult.PASS) return;
            event.setCancellationResult(result.getResult());
            event.setCanceled(true);
        });
    }

    private static InteractionResult useOn(Player player, Level world, InteractionHand hand, Entity entity) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(stack.getItem() instanceof DonutItem) || !canFeed(entity)) return InteractionResult.PASS;
        if (world.isClientSide()) return InteractionResult.SUCCESS;
        if (clickedTwice(player) || !(player instanceof ServerPlayer serverPlayer)) return InteractionResult.SUCCESS;
        feedAt(serverPlayer, stack, (PokemonEntity) entity, null);
        return InteractionResult.SUCCESS;
    }

    private static InteractionResultHolder<ItemStack> use(Player player, Level world, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (world.isClientSide() || !(stack.getItem() instanceof DonutItem) || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResultHolder.pass(stack);
        }
        if (clickedTwice(player)) return InteractionResultHolder.success(stack);
        if (Distortions.near(serverPlayer) == null) {
            Distortions.noneNearby(serverPlayer);
            return InteractionResultHolder.success(stack);
        }
        PokemonEntity hoopa = hoopaOut(serverPlayer);
        Pokemon party = hoopa == null ? partyHoopa(serverPlayer) : null;
        if (hoopa == null && party == null) {
            serverPlayer.displayClientMessage(Component.translatable("distortion.hyperspace_wormholes.no_hoopa").withStyle(ChatFormatting.RED), true);
            return InteractionResultHolder.fail(stack);
        }
        feedAt(serverPlayer, stack, hoopa, party);
        return InteractionResultHolder.success(stack);
    }

    private static boolean clickedTwice(Player player) {
        int tick = player.getServer().getTickCount();
        Integer last = lastClick.put(player.getUUID(), tick);
        return last != null && tick >= last && tick - last <= 5;
    }

    private static void feedAt(ServerPlayer player, ItemStack stack, PokemonEntity out, Pokemon party) {
        Distortions.Distortion here = Distortions.near(player);
        if (here == null) {
            Distortions.noneNearby(player);
            return;
        }
        if (HoopaFeed.busy(player, here, out)) return;
        boolean isHoopa = PokemonEntry.is(out != null ? out.getPokemon() : party, "hoopa");
        boolean canAnimate = isHoopa && (out != null ? !out.isBattling() && !out.isBusy()
                : !party.isFainted() && BattleRegistry.getBattleByParticipatingPlayer(player) == null);
        if (!canAnimate) {
            if (open(player, stack)) eatEffects(player.serverLevel(), out != null ? out.position() : player.position());
            return;
        }
        if (!Trips.ready(player.server)) return;
        if (!Portals.grounded(player.serverLevel(), here.base())) {
            refuse(player, "ground");
            return;
        }
        if (!Portals.fits(player.serverLevel(), here.base(), here.normal())) {
            refuse(player, "room");
            return;
        }
        ItemStack donut = stack.copyWithCount(1);
        if (!player.getAbilities().instabuild) stack.shrink(1);
        HoopaFeed.start(player, here, donut, out, party);
    }

    private static void refuse(ServerPlayer player, String why) {
        player.sendSystemMessage(Component.translatable("distortion.hyperspace_wormholes." + why).withStyle(ChatFormatting.RED));
    }

    private static boolean open(ServerPlayer player, ItemStack stack) {
        Distortions.Distortion here = Distortions.near(player);
        if (here == null) {
            Distortions.noneNearby(player);
            return false;
        }
        if (!Distortions.open(player, here, stack)) return false;
        if (!player.getAbilities().instabuild) stack.shrink(1);
        return true;
    }

    private static void eatEffects(ServerLevel level, Vec3 at) {
        double x = at.x, y = at.y, z = at.z;
        level.sendParticles(ParticleTypes.HEART, x, y + 1, z, 6, 0.4, 0.4, 0.4, 0);
        level.sendParticles(ParticleTypes.PORTAL, x, y + 0.5, z, 30, 0.3, 0.3, 0.3, 0.5);
        level.playSound(null, x, y, z, SoundEvents.GENERIC_EAT, SoundSource.NEUTRAL, 1f, 1.2f);
        level.playSound(null, x, y, z, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.NEUTRAL, 1f, 1f);
    }

    private static boolean canFeed(Entity entity) {
        return entity instanceof PokemonEntity pokemon && feeds(pokemon.getPokemon());
    }

    private static Pokemon partyHoopa(ServerPlayer player) {
        Pokemon fainted = null;
        for (Pokemon pokemon : Cobblemon.INSTANCE.getStorage().getParty(player)) {
            if (!feeds(pokemon)) continue;
            if (!pokemon.isFainted()) return pokemon;
            if (fainted == null) fainted = pokemon;
        }
        return fainted;
    }

    private static PokemonEntity hoopaOut(ServerPlayer player) {
        for (Pokemon pokemon : Cobblemon.INSTANCE.getStorage().getParty(player)) {
            PokemonEntity entity = pokemon.getEntity();
            if (entity != null && !entity.isRemoved() && entity.level() == player.level() && canFeed(entity)
                    && entity.distanceToSqr(player) < 32 * 32) {
                return entity;
            }
        }
        return null;
    }

    private static boolean feeds(Pokemon pokemon) {
        if (PokemonEntry.is(pokemon, "hoopa djinn_state=unbound")) return false;
        return feeders.stream().anyMatch(entry -> PokemonEntry.is(pokemon, entry.pokemon()));
    }

    private static List<PokemonEntry> loadFeeders() {
        return PokemonTags.get(Hyperspace.id("can_feed_donut")).stream().filter(entry -> entry.check("can_feed_donut.json", false)).toList();
    }
}
