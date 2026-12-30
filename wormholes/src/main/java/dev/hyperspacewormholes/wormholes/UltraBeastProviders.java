package dev.hyperspacewormholes.wormholes;

import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;
import net.fabricmc.loader.impl.gui.*;
import org.slf4j.*;

public final class UltraBeastProviders implements PreLaunchEntrypoint {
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
        return CCC_IDS.stream().anyMatch(FabricLoader.getInstance()::isModLoaded);
    }

    @Override
    public void onPreLaunch() {
        if (FabricLoader.getInstance().isModLoaded("z_atm_x_msd") || isCccLoaded()) return;
        String message = String.join("\n", MESSAGE_LINES);
        LOGGER.error("\n{}", message);
        try {
            if (FabricLoader.getInstance().getEnvironmentType() == EnvType.CLIENT) ErrorWindow.show();
        } catch (Throwable e) {
            LOGGER.warn("Couldn't open Fabric Loader's error window", e);
        }
        throw new IllegalStateException(message);
    }

    // Kept separate because a Fabric Loader without this window crashes before the message
    private static final class ErrorWindow {
        static void show() {
            FabricGuiEntry.displayError("Hyperspace & Wormholes needs another mod", null, tree -> {
                FabricStatusTree.FabricStatusTab tab = tree.addTab("Missing Mod");
                for (String line : MESSAGE_LINES) tab.node.addMessage(line, FabricStatusTree.FabricTreeWarningLevel.ERROR);
                tree.tabs.removeIf(other -> other != tab);
                addCopyButton(tree, "AllTheMons x Mega Showdown", ATM_URL);
                addCopyButton(tree, "Complete Cobblemon Collection", CCC_URL);
            }, true);
        }

        private static void addCopyButton(FabricStatusTree tree, String mod, String url) {
            tree.addButton("Copy " + mod + " Link", FabricStatusTree.FabricBasicButtonType.CLICK_MANY).withClipboard(url);
        }
    }
}
