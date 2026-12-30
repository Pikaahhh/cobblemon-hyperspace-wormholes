package dev.hyperspacewormholes.wormholes.client;

import com.terraformersmc.modmenu.api.*;

public final class GameplayConfigMenu implements ModMenuApi {
    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return GameplayConfigScreen::new;
    }
}
