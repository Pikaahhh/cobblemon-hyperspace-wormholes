package dev.hyperspacewormholes.wormholes;

import java.util.List;
import net.neoforged.fml.*;
import org.slf4j.*;

public final class UltraBeastProviders {
    private static final Logger LOGGER = LoggerFactory.getLogger("hyperspace_wormholes");
    private static final String ATM_URL = "https://modrinth.com/mod/allthemons-x-mega-showdown-legacy";
    private static final String CCC_URL = "https://modrinth.com/mod/complete-cobblemon-collection-myths-and-legends-compat";
    private static final List<String> CCC_IDS = List.of("modccc", "modcccwlegends", "mr_complete_cobblemoncollectionmythsandlegendscompat");
    private static final List<String> MESSAGE_LINES = List.of(
            "Hyperspace & Wormholes needs one of these two mods for its Ultra Beasts, and neither is installed:",
            "- AllTheMons x Mega Showdown: " + ATM_URL,
            "- Complete Cobblemon Collection, the mod version: " + CCC_URL,
            "Put either one in your mods folder, then start the game again.",
            "The datapack version of Complete Cobblemon Collection does not count: it has to be the mod version "
                    + "(a .jar file in your mods folder).");

    public static boolean isCccLoaded() {
        return CCC_IDS.stream().anyMatch(ModList.get()::isLoaded);
    }

    public static boolean checkInstalled(ModContainer container) {
        if (ModList.get().isLoaded("z_atm_x_msd") || isCccLoaded()) return true;
        String message = String.join("\n", MESSAGE_LINES);
        LOGGER.error("\n{}", message);
        ModLoader.addLoadingIssue(ModLoadingIssue.error(message).withAffectedMod(container.getModInfo()));
        return false;
    }
}
