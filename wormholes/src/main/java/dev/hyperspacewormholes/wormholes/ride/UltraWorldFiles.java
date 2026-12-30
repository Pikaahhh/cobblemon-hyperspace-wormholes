package dev.hyperspacewormholes.wormholes.ride;

import com.google.gson.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Stream;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.storage.LevelResource;
import org.jetbrains.annotations.Nullable;

final class UltraWorldFiles {
    private static final Set<String> UNSAVED_ENTITY_MODS = Set.of("cobblemon", "hyperspace_wormholes");

    static Path getDatapackFolder(MinecraftServer server) {
        return server.getWorldPath(LevelResource.DATAPACK_DIR);
    }

    static void createPack(Path packFolder, ResourceLocation id) throws IOException {
        String name = id.getPath();
        Path dataFolder = packFolder.resolve("data");
        write(packFolder.resolve("pack.mcmeta"), """
                {"pack": {"pack_format": %s, "description": "Ultra Beast world: %s"}}
                """.formatted(SharedConstants.getCurrentVersion().getPackVersion(PackType.SERVER_DATA), name));
        write(dataFolder.resolve(name + "/dimension/" + name + ".json"), """
                {"type": "minecraft:overworld", "generator": {"type": "minecraft:flat", "settings":
                {"biome": "minecraft:the_void", "layers": [], "lakes": false, "features": false, "structure_overrides": []}}}
                """);
        write(getDataFile(dataFolder, UltraWorlds.FILES.idToFile(id)), """
                {"arrival": [0.5, 65, 0.5], "facing": 0, "ultra_beast": [0.5, 65, 12.5], "wormhole": [0.5, 65, -11.5]}
                """);
    }

    static void writeBeastFile(MinecraftServer server, Path packFolder, ResourceLocation world, String species) throws IOException {
        UltraBeasts.Beast beast = UltraBeasts.getBeast(species);
        ResourceLocation id = world.withPath(UltraBeasts.getName(species));
        if (beast != null) id = beast.id();
        ResourceLocation file = UltraBeasts.FILES.idToFile(id);
        JsonObject json = new JsonObject();
        if (beast == null) {
            json.addProperty("species", species);
            json.add("white_wormhole_odds", createNumberArray(5, 5, 5, 5));
        } else {
            Resource resource = server.getResourceManager().getResource(file).orElseThrow(() -> new IOException("there's no " + file));
            try (Reader reader = resource.openAsReader()) {
                json = JsonParser.parseReader(reader).getAsJsonObject();
            }
        }
        json.addProperty("home", world.toString());
        write(getDataFile(packFolder.resolve("data"), file), json);
    }

    static @Nullable Path findWorldFile(MinecraftServer server, ResourceLocation world) {
        try (Stream<Path> packs = Files.list(getDatapackFolder(server))) {
            return packs.map(pack -> getDataFile(pack.resolve("data"), UltraWorlds.FILES.idToFile(world)))
                    .filter(Files::isRegularFile).findFirst().orElse(null);
        } catch (IOException e) {
            return null;
        }
    }

    private static Path getDataFile(Path data, ResourceLocation file) {
        return data.resolve(file.getNamespace() + "/" + file.getPath());
    }

    static void saveBuild(ServerLevel level, BoundingBox box, Path worldFile, ResourceLocation world, ResourceLocation build)
            throws IOException {
        Path file = getNamespaceFolder(worldFile, world).resolve("structure/" + build.getPath() + ".nbt");
        StructureTemplate template = new StructureTemplate();
        BlockPos from = new BlockPos(box.minX(), box.minY(), box.minZ());
        template.fillFromWorld(level, from, box.getLength().offset(1, 1, 1), true, Blocks.AIR);
        CompoundTag tag = NbtUtils.addCurrentDataVersion(template.save(new CompoundTag()));
        tag.getList("entities", Tag.TAG_COMPOUND).removeIf(entity -> {
            String id = ((CompoundTag) entity).getCompound("nbt").getString("id");
            return UNSAVED_ENTITY_MODS.contains(id.split(":")[0]);
        });
        Files.createDirectories(file.getParent());
        NbtIo.writeCompressed(tag, file);
    }

    private static Path getNamespaceFolder(Path worldFile, ResourceLocation world) {
        int parts = UltraWorlds.FILES.idToFile(world).getPath().split("/").length;
        Path folder = worldFile;
        for (int i = 0; i < parts; i++) folder = folder.getParent();
        return folder;
    }

    static JsonArray createNumberArray(double... values) {
        JsonArray list = new JsonArray();
        for (double value : values) {
            double rounded = Math.round(value * 100) / 100.0;
            if (rounded == Math.rint(rounded)) list.add((long) rounded);
            else list.add(rounded);
        }
        return list;
    }

    private static String addSpaces(JsonElement value) {
        return value.toString().replace(",", ", ").replace("\":", "\": ");
    }

    private static void write(Path file, String json) throws IOException {
        write(file, JsonParser.parseString(json).getAsJsonObject());
    }

    // One line for each key. Gson's own pretty printing puts every single number of a position on its own line
    static void write(Path file, JsonObject json) throws IOException {
        List<String> lines = new ArrayList<>();
        json.entrySet().forEach(entry -> lines.add("  \"" + entry.getKey() + "\": " + addSpaces(entry.getValue())));
        Files.createDirectories(file.getParent());
        Files.writeString(file, "{\n" + String.join(",\n", lines) + "\n}\n");
    }
}
