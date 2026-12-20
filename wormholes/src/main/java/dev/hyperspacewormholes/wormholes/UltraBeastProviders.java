package dev.hyperspacewormholes.wormholes;

import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;
import net.fabricmc.loader.impl.gui.FabricGuiEntry;
import net.fabricmc.loader.impl.gui.FabricStatusTree;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/**
 * The Ultra Beasts come from another mod, either AllTheMons x Mega Showdown or the mod version of Complete Cobblemon
 * Collection. fabric.mod.json can't ask for "one of these", so this preLaunch entrypoint stops the game when neither is
 * loaded, with Fabric Loader's error window on a client and the same text in the log. A datapack can't be seen this early,
 * so that version of Complete Cobblemon Collection doesn't count. No Minecraft classes here: preLaunch runs before they
 * load. ride.UltraBeasts checks which Ultra Beasts there really are at server start.
 */
public final class UltraBeastProviders implements PreLaunchEntrypoint {
    private static final Logger LOGGER = LoggerFactory.getLogger("hyperspace_wormholes");
    private static final String ATM_URL = "https://modrinth.com/mod/allthemons-x-mega-showdown-legacy";
    private static final String CCC_URL = "https://modrinth.com/mod/complete-cobblemon-collection-myths-and-legends-compat";
    private static final String ATM = "z_atm_x_msd";
    /**
     * Complete Cobblemon Collection's mod ids: modccc, modcccwlegends (its "w Legendary Spawns" edition) and the id Modrinth
     * gave its older builds (2.21 and before).
     */
    private static final List<String> CCC = List.of("modccc", "modcccwlegends", "mr_complete_cobblemoncollectionmythsandlegendscompat");
    private static final String TITLE = "Hyperspace & Wormholes needs another mod";
    private static final List<String> LINES = List.of(
            "Hyperspace & Wormholes needs one of these two mods for its Ultra Beasts, and neither is installed:",
            "- AllTheMons x Mega Showdown: " + ATM_URL,
            "- Complete Cobblemon Collection, the mod version: " + CCC_URL,
            "Put either one in your mods folder, then start the game again.",
            "The datapack version of Complete Cobblemon Collection does not count: it has to be the mod version (a .jar file in your mods folder).");

    private static boolean present() {
        return FabricLoader.getInstance().isModLoaded(ATM) || cccLoaded();
    }

    /** Whether a Complete Cobblemon Collection mod is loaded. */
    public static boolean cccLoaded() {
        return CCC.stream().anyMatch(FabricLoader.getInstance()::isModLoaded);
    }

    @Override
    public void onPreLaunch() {
        if (present()) return;
        String message = String.join("\n", LINES);
        LOGGER.error("\n{}", message);
        if (FabricLoader.getInstance().getEnvironmentType() == EnvType.CLIENT) showWindow();
        throw new IllegalStateException(message);
    }

    private static void showWindow() {
        try {
            ErrorWindow.show();
        } catch (Throwable e) {
            LOGGER.warn("Couldn't open Fabric Loader's error window", e);
        }
    }

    /** In its own class because the window is internal to Fabric Loader: if a version doesn't have it, only showWindow fails. */
    private static final class ErrorWindow {
        static void show() {
            FabricGuiEntry.displayError(TITLE, null, tree -> {
                FabricStatusTree.FabricStatusTab tab = tree.addTab("Missing Mod");
                for (String line : LINES) tab.node.addMessage(line, FabricStatusTree.FabricTreeWarningLevel.ERROR);
                tree.tabs.removeIf(other -> other != tab);
                tree.addButton("Copy AllTheMons x Mega Showdown Link", FabricStatusTree.FabricBasicButtonType.CLICK_MANY).withClipboard(ATM_URL);
                tree.addButton("Copy Complete Cobblemon Collection Link", FabricStatusTree.FabricBasicButtonType.CLICK_MANY).withClipboard(CCC_URL);
            }, true);
        }
    }
}
