package dev.hyperspacewormholes.wormholes.client;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;

/** Only loaded with Mod Menu installed. */
public final class GameplayConfigMenu implements ModMenuApi {
    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return GameplayConfigScreen::new;
    }
}
