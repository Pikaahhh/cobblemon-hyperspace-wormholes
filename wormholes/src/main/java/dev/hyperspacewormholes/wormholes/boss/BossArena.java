package dev.hyperspacewormholes.wormholes.boss;

import com.cobblemon.mod.common.api.Priority;
import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.battles.BattleRegistry;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.cobblemon.mod.common.util.PlayerExtensionsKt;
import com.google.common.collect.Iterables;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.network.BossTransitionPayload;
import java.util.List;
import java.util.function.Predicate;
import kotlin.Unit;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

public final class BossArena {
    public static final double POKEMON_SPREAD = 1.25;
    private static final int FLASH_TICKS = 8;
    private static final int CLOSE_TICKS = 12;
    private static final int OPEN_TICKS = 12;

    private BossArena() {}

    public static BossDef getDef(ResourceLocation id) {
        BossDef def = BossDefs.get(id);
        if (def != null) return def;
        Wormholes.LOGGER.error("No boss data {}, it fights with the defaults", id);
        return BossDef.createEmpty(id);
    }

    public static boolean canReadyUp(ServerPlayer player) {
        if (player.isSpectator() || !player.isAlive() || isInBattle(player)) return false;
        if (canBattle(player)) return true;
        player.sendSystemMessage(Component.translatable("hyperspace_wormholes.boss.no_pokemon").withStyle(ChatFormatting.RED));
        return false;
    }

    public static boolean canBattle(ServerPlayer player) {
        return !isInBattle(player) && Iterables.any(PlayerExtensionsKt.party(player), pokemon -> !pokemon.isFainted());
    }

    private static boolean isInBattle(ServerPlayer player) {
        return BattleRegistry.getBattleByParticipatingPlayer(player) != null;
    }

    public static void announceReady(List<ServerPlayer> players, ServerPlayer player, int ready, int needed) {
        if (ready >= needed) return;
        Component message = Component.translatable("hyperspace_wormholes.boss.ready", player.getName(), ready, needed)
                .withStyle(ChatFormatting.GOLD);
        players.forEach(each -> each.sendSystemMessage(message));
    }

    public static BossTransitionPayload createOpening(BossDef def, int defaultHoldTicks) {
        int totalTicks = (int) Math.round(def.openingSeconds * 20);
        int holdTicks = defaultHoldTicks;
        if (totalTicks > 0) holdTicks = Math.max(1, totalTicks - FLASH_TICKS - CLOSE_TICKS - OPEN_TICKS);
        return new BossTransitionPayload(false, FLASH_TICKS, CLOSE_TICKS, holdTicks, OPEN_TICKS, 0);
    }

    public static void blockSendOuts(Predicate<ServerPlayer> isOpening) {
        CobblemonEvents.POKEMON_SENT_PRE.subscribe(Priority.HIGHEST, event -> {
            ServerPlayer owner = event.getPokemon().getOwnerPlayer();
            if (owner != null && !isInBattle(owner) && isOpening.test(owner)) event.cancel();
            return Unit.INSTANCE;
        });
    }

    public static void recallPokemon(List<ServerPlayer> players) {
        for (ServerPlayer player : players) {
            for (Pokemon pokemon : PlayerExtensionsKt.party(player)) {
                PokemonEntity entity = pokemon.getEntity();
                if (entity != null && !entity.isRemoved()) entity.recallWithAnimation();
            }
        }
    }
}
