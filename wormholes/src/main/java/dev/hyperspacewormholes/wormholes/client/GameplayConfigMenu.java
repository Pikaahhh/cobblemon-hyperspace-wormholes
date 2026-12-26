package dev.hyperspacewormholes.wormholes.client;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;

/** Opens the mod's settings screen from Mod Menu. */
public final class GameplayConfigMenu implements ModMenuApi {
    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return GameplayConfigScreen::new;
    }
}
