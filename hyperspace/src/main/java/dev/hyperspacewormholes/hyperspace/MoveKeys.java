package dev.hyperspacewormholes.hyperspace;

import net.minecraft.client.KeyMapping;

/** Holds the quick battle move keys so mixins can check them. */
public final class MoveKeys {
    public static KeyMapping[] keys = new KeyMapping[0];

    private MoveKeys() {}

    public static boolean isMoveKey(KeyMapping mapping) {
        for (KeyMapping key : keys) if (key == mapping) return true;
        return false;
    }
}
