package dev.hyperspacewormholes.wormholes;

import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.ModLoader;
import net.neoforged.fml.ModLoadingIssue;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/** Stops the game with a message when no Ultra Beast mod is installed. */
public final class UltraBeastProviders {
    private static final Logger LOGGER = LoggerFactory.getLogger("hyperspace_wormholes");
    private static final String ATM_URL = "https://modrinth.com/mod/allthemons-x-mega-showdown-legacy";
    private static final String CCC_URL = "https://modrinth.com/mod/complete-cobblemon-collection-myths-and-legends-compat";
    private static final String ATM = "z_atm_x_msd";
    private static final List<String> CCC = List.of("modccc", "modcccwlegends", "mr_complete_cobblemoncollectionmythsandlegendscompat");
    private static final List<String> LINES = List.of(
            "Hyperspace & Wormholes needs one of these two mods for its Ultra Beasts, and neither is installed:",
            "- AllTheMons x Mega Showdown: " + ATM_URL,
            "- Complete Cobblemon Collection, the mod version: " + CCC_URL,
            "Put either one in your mods folder, then start the game again.",
            "The datapack version of Complete Cobblemon Collection does not count: it has to be the mod version (a .jar file in your mods folder).");

    private UltraBeastProviders() {}

    private static boolean hasProvider() {
        return ModList.get().isLoaded(ATM) || cccLoaded();
    }

    public static boolean cccLoaded() {
        return CCC.stream().anyMatch(ModList.get()::isLoaded);
    }

    public static boolean check(ModContainer container) {
        if (hasProvider()) return true;
        String message = String.join("\n", LINES);
        LOGGER.error("\n{}", message);
        ModLoader.addLoadingIssue(ModLoadingIssue.error(message).withAffectedMod(container.getModInfo()));
        return false;
    }
}
