package dev.hyperspacewormholes.wormholes;

import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.ModLoader;
import net.neoforged.fml.ModLoadingIssue;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/**
 * The Ultra Beasts come from another mod, either AllTheMons x Mega Showdown or the mod version of Complete Cobblemon
 * Collection. neoforge.mods.toml can't ask for "one of these", so the mod's constructor calls check first. When neither is
 * loaded it adds a loading error, which NeoForge shows on its error screen (or in the log on a server). A datapack can't
 * be seen this early, so that version of Complete Cobblemon Collection doesn't count. ride.UltraBeasts checks which Ultra
 * Beasts there really are at server start.
 * FML formats the message like a translation, so it can't have apostrophes, braces or percent signs.
 */
public final class UltraBeastProviders {
    private static final Logger LOGGER = LoggerFactory.getLogger("hyperspace_wormholes");
    private static final String ATM_URL = "https://modrinth.com/mod/allthemons-x-mega-showdown-legacy";
    private static final String CCC_URL = "https://modrinth.com/mod/complete-cobblemon-collection-myths-and-legends-compat";
    private static final String ATM = "z_atm_x_msd";
    /**
     * Complete Cobblemon Collection's mod ids: modccc, modcccwlegends (its "w Legendary Spawns" edition) and the id Modrinth
     * gave its older builds (2.21 and before).
     */
    private static final List<String> CCC = List.of("modccc", "modcccwlegends", "mr_complete_cobblemoncollectionmythsandlegendscompat");
    private static final List<String> LINES = List.of(
            "Hyperspace & Wormholes needs one of these two mods for its Ultra Beasts, and neither is installed:",
            "- AllTheMons x Mega Showdown: " + ATM_URL,
            "- Complete Cobblemon Collection, the mod version: " + CCC_URL,
            "Put either one in your mods folder, then start the game again.",
            "The datapack version of Complete Cobblemon Collection does not count: it has to be the mod version (a .jar file in your mods folder).");

    private UltraBeastProviders() {}

    private static boolean present() {
        return ModList.get().isLoaded(ATM) || cccLoaded();
    }

    /** Whether a Complete Cobblemon Collection mod is loaded. */
    public static boolean cccLoaded() {
        return CCC.stream().anyMatch(ModList.get()::isLoaded);
    }

    /** True if one of them is loaded. Otherwise adds the loading error, and the mod shouldn't set anything up. */
    public static boolean check(ModContainer container) {
        if (present()) return true;
        String message = String.join("\n", LINES);
        LOGGER.error("\n{}", message);
        ModLoader.addLoadingIssue(ModLoadingIssue.error(message).withAffectedMod(container.getModInfo()));
        return false;
    }
}
