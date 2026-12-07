package dev.hyperspacewormholes.wormholes.modes;

import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * The two H&W modes: STANDARD, the default rules, and PROGRESSION, where legendaries and Ultra Beasts are earned by
 * beating their bosses. Saved and sent by name.
 */
public enum HwMode {
    STANDARD,
    PROGRESSION;

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public String translationKey() {
        return "mode.hyperspace_wormholes." + id();
    }

    public static @Nullable HwMode byId(@Nullable String id) {
        if (id == null) return null;
        for (HwMode mode : values()) {
            if (mode.id().equals(id.trim().toLowerCase(Locale.ROOT))) return mode;
        }
        return null;
    }
}
