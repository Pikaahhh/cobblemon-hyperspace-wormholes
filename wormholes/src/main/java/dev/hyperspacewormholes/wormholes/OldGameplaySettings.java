package dev.hyperspacewormholes.wormholes;

import java.util.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.GameRules;

// These are gamerules now and only stay in the file until a world has taken them over
record OldGameplaySettings(Integer maxDistortionsPerPlayer, Integer distortionMinutes, Integer distortionBaseDistance,
                           Boolean distortionsAvoidBases, Boolean bossHardModeAlwaysOn, Boolean monitorBreaksFromElectricMoves,
                           Boolean monitorBreaksFromOtherMoves, Boolean hyperspaceLegendaries, Boolean wormholeLegendaries) {
    static final OldGameplaySettings NONE = new OldGameplaySettings(null, null, null, null, null, null, null, null, null);

    void moveToGameRules(MinecraftServer server) {
        moveIntRule(server, Wormholes.MAX_DISTORTIONS_PER_PLAYER, maxDistortionsPerPlayer, 2, 0, 16);
        moveIntRule(server, Wormholes.DISTORTION_LIFE_TIME, distortionMinutes, 60, 1, 10080);
        moveIntRule(server, Wormholes.DISTORTION_BASE_DISTANCE, distortionBaseDistance, 128, 0, 1000);
        moveBooleanRule(server, Wormholes.DISTORTION_AVOID_BASES, distortionsAvoidBases, false);
        moveBooleanRule(server, Wormholes.ENABLE_HARD_BOSS_MODE, bossHardModeAlwaysOn, false);
        moveBooleanRule(server, Wormholes.ENABLE_LEGENDARY_HYPERSPACE, hyperspaceLegendaries, true);
        moveBooleanRule(server, Wormholes.ENABLE_LEGENDARY_WORMHOLE, wormholeLegendaries, true);
        // Two settings turned into one gamerule. It's only off if both of them were
        List<Boolean> breaks = Arrays.asList(monitorBreaksFromElectricMoves, monitorBreaksFromOtherMoves);
        moveBooleanRule(server, Wormholes.MOVE_BREAKS_MONITOR, !breaks.equals(List.of(false, false)), true);
    }

    private static void moveIntRule(MinecraftServer server, GameRules.Key<GameRules.IntegerValue> key, Integer value, int defaultValue,
                                   int min, int max) {
        GameRules.IntegerValue rule = server.getGameRules().getRule(key);
        if (value != null && rule.get() == defaultValue) rule.set(Mth.clamp(value, min, max), server);
    }

    private static void moveBooleanRule(MinecraftServer server, GameRules.Key<GameRules.BooleanValue> key, Boolean value,
                                        boolean defaultValue) {
        GameRules.BooleanValue rule = server.getGameRules().getRule(key);
        if (value != null && rule.get() == defaultValue) rule.set(value, server);
    }
}
