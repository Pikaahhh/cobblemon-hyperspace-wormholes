package dev.hyperspacewormholes.hyperspace;

import net.minecraft.client.KeyMapping;

/**
 * The quick battle move keys, kept apart so a mixin can look at them without loading QuickBattleTargeting too
 * early.
 */
public final class MoveKeys {
    public static KeyMapping[] keys = new KeyMapping[0];

    private MoveKeys() {}

    public static boolean is(KeyMapping mapping) {
        for (KeyMapping key : keys) if (key == mapping) return true;
        return false;
    }
}
