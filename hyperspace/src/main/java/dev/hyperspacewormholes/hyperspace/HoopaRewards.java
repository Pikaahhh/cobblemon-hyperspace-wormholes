package dev.hyperspacewormholes.hyperspace;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.hyperspacewormholes.wormholes.*;
import dev.hyperspacewormholes.wormholes.boss.*;
import dev.hyperspacewormholes.wormholes.modes.HwModes;
import dev.hyperspacewormholes.wormholes.ride.PrizeOwners;
import java.util.*;
import net.minecraft.server.level.ServerPlayer;

final class HoopaRewards {
    private static final int TIME_LIMIT = 20 * 180;
    private static final int BATTLE_CLOSE_LIMIT = 100;
    private static final int BOTTLE_AT = 20;
    private static final int PRIZES_AT = BOTTLE_AT + 40;

    private final HoopaSpots spots;
    private final HoopaTrainers trainers;
    private final PrisonBottles bottles = new PrisonBottles();
    private final HoopaPrizes prizes = new HoopaPrizes();
    private int settledAt = -1;

    HoopaRewards(HoopaSpots spots, HoopaTrainers trainers) {
        this.spots = spots;
        this.trainers = trainers;
    }

    static void saveWin(Boss boss) {
        for (ServerPlayer player : boss.getPlayers()) {
            player.setAttached(Wormholes.HOOPA_BEATEN, true);
            HwModes.beatHoopa(player);
        }
    }

    void start(Boss boss) {
        List<ServerPlayer> players = trainers.getPresent();
        for (ServerPlayer player : players) {
            player.setAttached(Wormholes.HOOPA_BEATEN, true);
            HyperspaceAdvancements.fire(player, "hoopa");
        }
        saveWin(boss);
        bottles.place(spots.level, players, side -> spots.findGroundPos(5, side, 4));
    }

    void tickBottles(int ticks) {
        bottles.tick(spots.level, ticks);
    }

    boolean tickUntilCaught(PokemonEntity hoopa, HoopaSkyRing skyRing, int ticks) {
        if (settledAt < 0) {
            Boss boss = Bosses.get(hoopa);
            if (boss != null && !boss.getBattles().isEmpty() && ticks < BATTLE_CLOSE_LIMIT) return false;
            settledAt = ticks;
            BossArena.recallPokemon(trainers.getPresent());
            Bosses.release(hoopa);
        }

        int ticksSettled = ticks - settledAt;
        if (ticksSettled == BOTTLE_AT) PrisonBottles.playBottleEffect(hoopa);
        if (ticksSettled == PRIZES_AT && GameplayConfig.get().bossCatches) swapForPrizes(hoopa, skyRing);
        if (ticksSettled <= PRIZES_AT) return false;

        prizes.tick(spots.level);
        return prizes.isEmpty() || ticks >= TIME_LIMIT;
    }

    private void swapForPrizes(PokemonEntity hoopa, HoopaSkyRing skyRing) {
        String properties = Objects.requireNonNullElse(HoopaFight.getBossDef().defeatedProperties, "djinn_state=confined");
        prizes.spawn(spots.level, hoopa, properties, trainers.getPresent());

        hoopa.setInvisible(true);
        skyRing.hideHoopa();
        // The real one is still there and balls bounce off it if someone else owns it
        PrizeOwners.add(hoopa, HoopaPrizes.NOBODY);
    }

    void removePrizes() {
        prizes.remove();
    }

    void removeBottles() {
        bottles.remove();
    }
}
