package dev.hyperspacewormholes.wormholes.boss;

import dev.hyperspacewormholes.wormholes.WormholeConfig;

public final class BossConfig {
    private static BossConfig instance = new BossConfig();

    public double hpPerTrainer = 5.0;
    public float scale = 1.5f;
    public int maxTrainers = 4;
    public double catchBelow = 0.0; // Part of its HP, 0 means it has to be at 1 HP
    public int catchSeconds = 180;
    public int aiSkill = 5;
    public int emptyHealSeconds = 120;

    public static BossConfig get() {
        return instance;
    }

    public static void load() {
        instance = WormholeConfig.read("_boss.json", instance);
    }
}
