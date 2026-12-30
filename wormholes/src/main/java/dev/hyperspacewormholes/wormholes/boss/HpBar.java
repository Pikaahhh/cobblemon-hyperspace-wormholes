package dev.hyperspacewormholes.wormholes.boss;

import com.cobblemon.mod.common.net.messages.client.battle.BattleHealthChangePacket;
import net.minecraft.util.Mth;

final class HpBar {
    private static final int CATCH_UP_TICKS = 6;

    float progress = -1;
    private int calmTicks;

    void set(float newProgress) {
        progress = Mth.clamp(newProgress, 0f, 1f);
        calmTicks = 0;
    }

    void catchUp(float target, boolean isBusy) {
        if (progress < 0) {
            set(target);
            return;
        }
        if (progress == target || isBusy) {
            calmTicks = 0;
            return;
        }
        calmTicks++;
        if (calmTicks >= CATCH_UP_TICKS) set(target);
    }

    void onHit(BattleHealthChangePacket ally, Object opponent, float maxHp) {
        // The other side's packet already has HP as a fraction
        if (opponent instanceof BattleHealthChangePacket other && other.getNewMaxHealth() == null) {
            set(other.getNewHealth());
            return;
        }
        Float newMaxHp = ally.getNewMaxHealth();
        if (newMaxHp != null && newMaxHp > 0) maxHp = newMaxHp;
        set(ally.getNewHealth() / maxHp);
    }
}
