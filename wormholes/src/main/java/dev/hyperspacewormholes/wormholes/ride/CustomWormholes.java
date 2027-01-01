package dev.hyperspacewormholes.wormholes.ride;

import com.google.gson.*;
import dev.hyperspacewormholes.wormholes.Wormholes;
import java.io.*;
import java.util.*;
import java.util.function.DoubleFunction;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.util.ExtraCodecs.TagOrElementLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

// Wormholes from datapacks. A file named after one of our own colours, like hyperspace_wormholes:red, changes how that one
// looks and any other file adds a new Wormhole
public final class CustomWormholes {
    private static final FileToIdConverter FILES = FileToIdConverter.json(Wormholes.MOD_ID + "/wormholes");
    private static final String CAME_THROUGH = "hyperspace_wormholes.came_through_custom";
    private static final int CHECK_EVERY = 40;
    private static volatile Map<ResourceLocation, String> files = Map.of();
    private static volatile List<CustomWormhole> wormholes = List.of();
    private static volatile Map<String, float[]> newColours = Map.of();

    static void load(MinecraftServer server) {
        Map<ResourceLocation, String> loaded = new HashMap<>();
        FILES.listMatchingResources(server.getResourceManager()).forEach((file, resource) -> {
            ResourceLocation id = FILES.fileToId(file);
            try (Reader reader = resource.openAsReader()) {
                JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
                check(server, id, json);
                loaded.put(id, json.toString());
            } catch (IOException | RuntimeException e) {
                Wormholes.LOGGER.error("Skipping Wormhole file {} from {}: {}", file, resource.sourcePackId(), e.getMessage());
            }
        });
        receive(loaded);
        if (!loaded.isEmpty()) Wormholes.LOGGER.info("Loaded Wormholes from datapacks: {}", loaded.keySet());
    }

    private static void check(MinecraftServer server, ResourceLocation id, JsonObject json) {
        if (!isOurs(id)) {
            CustomWormhole wormhole = CustomWormhole.parse(id, json);
            if (server.getLevel(wormhole.dimension()) == null) {
                throw new IllegalArgumentException("there's no dimension called " + wormhole.dimension().location());
            }
            for (TagOrElementLocation structure : wormhole.structures()) {
                if (StructureWormholes.generates(server, structure)) continue;
                Wormholes.LOGGER.warn("Wormhole {} can't lead to {} because it doesn't generate anywhere. Is its mod installed?",
                        id, structure);
            }
            return;
        }
        readColour(json);
        if (Arrays.stream(WormholeType.values()).noneMatch(type -> type.colourName().equals(id.getPath()))) {
            throw new IllegalArgumentException("there's no Wormhole called " + id.getPath() + " to change");
        }
    }

    public static void receive(Map<ResourceLocation, String> newFiles) {
        List<CustomWormhole> custom = new ArrayList<>();
        Map<String, float[]> colours = new HashMap<>();
        // Sorted because the server and every player need them in the same order
        new TreeMap<>(newFiles).forEach((id, text) -> {
            JsonObject json = JsonParser.parseString(text).getAsJsonObject();
            if (isOurs(id)) colours.put(id.getPath(), readColour(json));
            else custom.add(CustomWormhole.parse(id, json));
        });
        files = Map.copyOf(newFiles);
        newColours = Map.copyOf(colours);
        wormholes = List.copyOf(custom);
    }

    static Map<ResourceLocation, String> getFiles() {
        return files;
    }

    private static boolean isOurs(ResourceLocation id) {
        return id.getNamespace().equals(Wormholes.MOD_ID);
    }

    static float[] readColour(JsonObject json) {
        String key = json.has("color") ? "color" : "colour";
        int rgb = TextColor.parseColor(GsonHelper.getAsString(json, key)).getOrThrow().getValue();
        return new float[]{(rgb >> 16 & 0xFF) / 255f, (rgb >> 8 & 0xFF) / 255f, (rgb & 0xFF) / 255f};
    }

    static float[] getColour(WormholeType type) {
        return newColours.getOrDefault(type.colourName(), new float[]{type.r, type.g, type.b});
    }

    public static WormholeKind byId(String id) {
        for (CustomWormhole wormhole : wormholes) {
            if (wormhole.getId().equals(id)) return wormhole;
        }
        return Arrays.stream(WormholeType.values()).filter(type -> type.getId().equals(id)).findFirst().orElse(WormholeType.BLUE);
    }

    static List<ResourceKey<Level>> getWorlds() {
        return wormholes.stream().filter(wormhole -> !wormhole.leadsToStructures()).map(CustomWormhole::dimension).distinct().toList();
    }

    static @Nullable CustomWormhole getLeadingTo(ResourceKey<Level> world) {
        return wormholes.stream().filter(wormhole -> !wormhole.leadsToStructures() && wormhole.dimension() == world)
                .findFirst().orElse(null);
    }

    public static boolean isCustomWorld(Level level) {
        boolean isVanilla = level.dimension().location().getNamespace().equals("minecraft");
        return !isVanilla && getLeadingTo(level.dimension()) != null;
    }

    // Without any datapacks our own ones get the same roll as before
    static WormholeKind pick(double roll, double lightYears, DoubleFunction<WormholeKind> pickOurs) {
        List<CustomWormhole> possible = wormholes.stream().filter(wormhole -> lightYears >= wormhole.fromLightYears()).toList();
        double total = possible.stream().mapToDouble(CustomWormhole::chance).sum();
        double remaining = roll * Math.max(1, total);
        for (CustomWormhole wormhole : possible) {
            if (remaining < wormhole.chance()) return wormhole;
            remaining -= wormhole.chance();
        }
        if (total >= 1) return possible.getLast();
        return pickOurs.apply(remaining / (1 - total));
    }

    static void onArrived(ServerPlayer player, List<ServerPlayer> passengers) {
        player.addTag(CAME_THROUGH);
        passengers.forEach(passenger -> passenger.addTag(CAME_THROUGH));
    }

    // The way home isn't saved, so anyone who logs back in there needs a new one
    static void tick(MinecraftServer server) {
        if (server.getTickCount() % CHECK_EVERY != 0 || wormholes.isEmpty()) return;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (!player.getTags().contains(CAME_THROUGH) || !isCustomWorld(player.level())) continue;
            if (!player.isAlive() || UltraWarpRide.isRiding(player) || WaysHome.hasOpen(player)) continue;
            HomePoint home = player.getExistingData(Wormholes.ULTRA_HOME).orElse(HomePoint.worldSpawn(server));
            WormholeExits.openWayHomeBeside(player, home);
        }
    }
}
