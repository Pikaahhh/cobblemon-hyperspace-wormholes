package dev.hyperspacewormholes.wormholes.modes;

import java.util.*;
import org.jetbrains.annotations.Nullable;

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
        return Arrays.stream(values()).filter(mode -> id != null && mode.name().equalsIgnoreCase(id.trim())).findFirst().orElse(null);
    }
}
