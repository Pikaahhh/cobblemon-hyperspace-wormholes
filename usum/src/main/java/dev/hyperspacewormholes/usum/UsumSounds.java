package dev.hyperspacewormholes.usum;

import com.google.gson.JsonParser;
import java.io.Reader;
import java.nio.file.*;
import java.util.*;
import net.neoforged.fml.ModList;
import org.slf4j.*;

final class UsumSounds {
    static final String NAMESPACE = "horizons_movefx_usum";
    static final Set<String> EVENTS = findEvents();

    private static Set<String> findEvents() {
        Logger log = LoggerFactory.getLogger(MoveFx.NAMESPACE);
        Set<String> found = new HashSet<>();
        Path file = ModList.get().getModFileById("hyperspace_wormholes").getFile()
                .findResource("assets", NAMESPACE, "sounds.json");
        if (Files.exists(file)) {
            try (Reader reader = Files.newBufferedReader(file)) {
                found.addAll(JsonParser.parseReader(reader).getAsJsonObject().keySet());
            } catch (Exception e) {
                log.warn("[movefx] unreadable {} sounds.json", NAMESPACE, e);
            }
        }
        log.info("[movefx] Ultra Sun move sounds: {} events{}", found.size(),
                found.isEmpty() ? " (plain build, stand-in sounds)" : "");
        return found;
    }
}
