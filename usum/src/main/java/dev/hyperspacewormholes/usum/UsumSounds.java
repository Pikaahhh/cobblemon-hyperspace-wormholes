package dev.hyperspacewormholes.usum;

import com.google.gson.JsonParser;
import java.io.Reader;
import java.nio.file.Files;
import java.util.*;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.*;

final class UsumSounds {
    static final String NAMESPACE = "horizons_movefx_usum";
    static final Set<String> EVENTS = findEvents();

    private static Set<String> findEvents() {
        Logger log = LoggerFactory.getLogger(MoveFx.NAMESPACE);
        Set<String> found = new HashSet<>();
        FabricLoader.getInstance().getModContainer("hyperspace_wormholes")
                .flatMap(mod -> mod.findPath("assets/" + NAMESPACE + "/sounds.json")).ifPresent(file -> {
                    try (Reader reader = Files.newBufferedReader(file)) {
                        found.addAll(JsonParser.parseReader(reader).getAsJsonObject().keySet());
                    } catch (Exception e) {
                        log.warn("[movefx] unreadable {} sounds.json", NAMESPACE, e);
                    }
                });
        log.info("[movefx] Ultra Sun move sounds: {} events{}", found.size(),
                found.isEmpty() ? " (plain build, stand-in sounds)" : "");
        return found;
    }
}
