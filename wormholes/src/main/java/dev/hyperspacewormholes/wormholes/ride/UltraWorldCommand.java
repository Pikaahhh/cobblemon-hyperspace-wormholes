package dev.hyperspacewormholes.wormholes.ride;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.boss.BossDef;
import dev.hyperspacewormholes.wormholes.boss.BossDefs;
import dev.hyperspacewormholes.wormholes.world.Wall;
import dev.hyperspacewormholes.wormholes.world.Zone;
import net.minecraft.SharedConstants;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Stream;

/** The /ultraworld command, for making an Ultra Beast world in game. */
public final class UltraWorldCommand {
    private static final int MAX_BLOCKS = 1_000_000;
    private static final long MAX_VOLUME = 64_000_000;
    private static final Set<String> NOT_SAVED = Set.of("cobblemon", "hyperspace_wormholes");
    private static final String NOT_IN_DATAPACKS =
            "That world's datapack isn't a folder in this world's datapacks folder, so it can't be changed from here.";

    private static final int SHOW_TICKS = 200, SHOW_EVERY = 20, SHOW_MOST = 64, SHOW_RANGE = 32, SHOW_HEIGHT = 10;
    private static final Map<UUID, Integer> SHOWING = new HashMap<>();

    private UltraWorldCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("ultraworld").requires(source -> source.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("create").then(Commands.argument("name", StringArgumentType.word())
                        .executes(ctx -> create(ctx, null))
                        .then(Commands.argument("pokemon", StringArgumentType.greedyString())
                                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(WormholePokemon.speciesNames(), builder))
                                .executes(ctx -> create(ctx, StringArgumentType.getString(ctx, "pokemon"))))))
                .then(Commands.literal("visit").then(Commands.argument("world", StringArgumentType.greedyString())
                        .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(UltraWorlds.all().stream()
                                .map(world -> world.location().getPath()), builder))
                        .executes(UltraWorldCommand::visit)))
                .then(Commands.literal("setArrival").executes(ctx -> set(ctx, "arrival", "arrival spot")))
                .then(Commands.literal("setUltraBeast").executes(ctx -> set(ctx, "ultra_beast", "Ultra Beast's spot")))
                .then(Commands.literal("setWormhole").executes(ctx -> set(ctx, "wormhole", "wormhole home")))
                .then(Commands.literal("addBoss").then(Commands.argument("boss", StringArgumentType.greedyString())
                        .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(BossDefs.ids().stream()
                                .map(UltraWorldCommand::shortName), builder))
                        .executes(UltraWorldCommand::addBoss)))
                .then(Commands.literal("removeBoss").executes(UltraWorldCommand::removeBoss))
                .then(Commands.literal("addWall").then(Commands.argument("from", Vec3Argument.vec3(false))
                        .then(Commands.argument("to", Vec3Argument.vec3(false)).executes(UltraWorldCommand::addWall))))
                .then(Commands.literal("removeWall").executes(UltraWorldCommand::removeWall))
                .then(Commands.literal("showWalls").executes(UltraWorldCommand::showWalls))
                .then(Commands.literal("saveBuild").then(Commands.argument("from", BlockPosArgument.blockPos())
                        .then(Commands.argument("to", BlockPosArgument.blockPos()).executes(UltraWorldCommand::saveBuild)))));
    }

    private static int fail(CommandContext<CommandSourceStack> ctx, String message) {
        ctx.getSource().sendFailure(Component.literal(message));
        return 0;
    }

    private static int done(CommandContext<CommandSourceStack> ctx, String message) {
        ctx.getSource().sendSuccess(() -> Component.literal(message), true);
        return 1;
    }

    private static Path datapacks(MinecraftServer server) {
        return server.getWorldPath(LevelResource.DATAPACK_DIR);
    }

    private static int create(CommandContext<CommandSourceStack> ctx, @Nullable String pokemon) {
        MinecraftServer server = ctx.getSource().getServer();
        String name = StringArgumentType.getString(ctx, "name").toLowerCase(Locale.ROOT);
        ResourceLocation id = ResourceLocation.tryBuild(name, name);
        if (id == null || name.equals(ResourceLocation.DEFAULT_NAMESPACE) || name.equals(Wormholes.MOD_ID)
                || name.startsWith(".")) {
            return fail(ctx, "That name can't be used.");
        }
        Path pack = datapacks(server).resolve(name);
        if (Files.exists(pack) || server.getLevel(ResourceKey.create(Registries.DIMENSION, id)) != null) {
            return fail(ctx, "There's already a datapack or dimension called " + name + ".");
        }
        UltraBeasts.Beast beast = null;
        if (pokemon != null) {
            pokemon = pokemon.trim().toLowerCase(Locale.ROOT);
            if (!pokemon.contains(":")) pokemon = "cobblemon:" + pokemon;
            if (!WormholePokemon.known(pokemon)) return fail(ctx, "Could not find that Pokémon.");
            if (UltraBeasts.nameOf(pokemon).equals(UltraBeasts.NECROZMA.name())) {
                return fail(ctx, "Necrozma's world can't be changed.");
            }
            beast = UltraBeasts.named(pokemon);
        }
        try {
            Path data = pack.resolve("data");
            JsonObject meta = new JsonObject();
            JsonObject about = new JsonObject();
            about.addProperty("pack_format", SharedConstants.getCurrentVersion().getPackVersion(PackType.SERVER_DATA));
            about.addProperty("description", "Ultra Beast world: " + name);
            meta.add("pack", about);
            write(pack.resolve("pack.mcmeta"), meta);
            write(data.resolve(name + "/dimension/" + name + ".json"), JsonParser.parseString("""
                    {"type": "minecraft:overworld", "generator": {"type": "minecraft:flat", "settings":
                    {"biome": "minecraft:the_void", "layers": [], "lakes": false, "features": false, "structure_overrides": []}}}
                    """).getAsJsonObject());
            JsonObject world = new JsonObject();
            world.add("arrival", numbers(0.5, 65, 0.5));
            world.addProperty("facing", 0);
            world.add("ultra_beast", numbers(0.5, 65, 12.5));
            world.add("wormhole", numbers(0.5, 65, -11.5));
            write(data.resolve(name + "/" + UltraWorlds.DIRECTORY + "/" + name + ".json"), world);
            if (pokemon != null) {
                JsonObject file = beast == null ? newBeast(pokemon) : beastFile(server, beast);
                file.addProperty("home", id.toString());
                ResourceLocation at;
                if (beast == null) {
                    at = ResourceLocation.fromNamespaceAndPath(name,
                            "hyperspace_wormholes/ultra_beasts/" + UltraBeasts.nameOf(pokemon) + ".json");
                } else {
                    at = UltraBeasts.file(beast);
                }
                write(data.resolve(at.getNamespace() + "/" + at.getPath()), file);
            }
        } catch (IOException | RuntimeException e) {
            Wormholes.LOGGER.error("Couldn't make the Ultra Beast world {}", name, e);
            return fail(ctx, "Could not make the datapack. The game log says why.");
        }
        return done(ctx, "Created " + name + " in the world's datapacks folder. Restart the world, then use /ultraworld visit "
                + name + ".");
    }

    private static JsonObject newBeast(String species) {
        JsonObject json = new JsonObject();
        json.addProperty("species", species);
        json.add("white_wormhole_odds", numbers(5, 5, 5, 5));
        return json;
    }

    private static JsonObject beastFile(MinecraftServer server, UltraBeasts.Beast beast) throws IOException {
        ResourceLocation file = UltraBeasts.file(beast);
        Resource resource = server.getResourceManager().getResource(file).orElseThrow(() -> new IOException("there's no " + file));
        try (Reader reader = resource.openAsReader()) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    private static int visit(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        String name = StringArgumentType.getString(ctx, "world").trim().toLowerCase(Locale.ROOT);
        for (ResourceKey<Level> dimension : UltraWorlds.all()) {
            if (!dimension.location().getPath().equals(name) && !dimension.location().toString().equals(name)) continue;
            ServerLevel level = ctx.getSource().getServer().getLevel(dimension);
            if (level == null) return fail(ctx, "That world needs a restart first.");
            if (!UltraDimensions.isUltra(player.level())) {
                HomePoint home = new HomePoint(player.level().dimension(), player.position(), player.getYRot());
                player.setAttached(Wormholes.ULTRA_HOME, home);
                player.setAttached(Wormholes.RETURN_POINT, home);
            }
            Zone zone = UltraWorlds.zone(dimension);
            Vec3 at = zone.standOn(zone.arrival());
            player.teleportTo(level, at.x, at.y, at.z, zone.yaw(), 0);
            return 1;
        }
        return fail(ctx, "Could not find that world.");
    }

    private static int set(CommandContext<CommandSourceStack> ctx, String key, String label) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        Vec3 at = player.position();
        JsonArray position = numbers(Mth.floor(at.x) + 0.5, at.y, Mth.floor(at.z) + 0.5);
        return change(ctx, "Set the " + label + ". (" + spaced(position).replaceAll("[\\[\\]]", "") + ")", json -> {
            json.add(key, position);
            if (key.equals("arrival")) json.addProperty("facing", Math.round(Mth.wrapDegrees(player.getYRot())));
        });
    }

    private static String shortName(ResourceLocation boss) {
        return boss.getNamespace().equals(Wormholes.MOD_ID) ? boss.getPath() : boss.toString();
    }

    private static int addBoss(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        BossDef def = BossDefs.find(StringArgumentType.getString(ctx, "boss").trim().toLowerCase(Locale.ROOT));
        if (def == null) return fail(ctx, "Could not find a boss that fit that title.");
        Vec3 at = player.position();
        JsonObject boss = new JsonObject();
        boss.addProperty("boss", def.id.toString());
        boss.add("position", numbers(Mth.floor(at.x) + 0.5, at.y, Mth.floor(at.z) + 0.5));
        boss.addProperty("facing", Math.round(Mth.wrapDegrees(player.getYRot())));
        return change(ctx, "Added the boss " + shortName(def.id) + ".", json -> {
            if (!json.has("bosses")) json.add("bosses", new JsonArray());
            json.getAsJsonArray("bosses").add(boss);
        });
    }

    private static int removeBoss(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Vec3 at = ctx.getSource().getPlayerOrException().position();
        UltraWorlds.World world = UltraWorlds.get(ctx.getSource().getLevel().dimension());
        if (world == null) return fail(ctx, "You're not in a custom Ultra Beast world.");
        List<UltraWorldBosses.Spot> bosses = world.bosses();
        if (bosses.isEmpty()) return fail(ctx, "There aren't any bosses in this world's file.");
        int closest = 0;
        for (int i = 1; i < bosses.size(); i++) {
            if (bosses.get(i).at().distanceToSqr(at) < bosses.get(closest).at().distanceToSqr(at)) closest = i;
        }
        int index = closest;
        return change(ctx, "Removed the boss " + shortName(bosses.get(index).boss()) + ".",
                json -> json.getAsJsonArray("bosses").remove(index));
    }

    private static int addWall(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Vec3 from = Vec3Argument.getVec3(ctx, "from"), to = Vec3Argument.getVec3(ctx, "to");
        JsonObject wall = new JsonObject();
        wall.add("from", numbers(from.x, from.y, from.z));
        wall.add("to", numbers(to.x, to.y, to.z));
        int added = change(ctx, "Added a wall.", json -> {
            if (!json.has("walls")) json.add("walls", new JsonArray());
            json.getAsJsonArray("walls").add(wall);
        });
        if (added > 0) showWalls(ctx);
        return added;
    }

    private static int removeWall(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Vec3 at = ctx.getSource().getPlayerOrException().getEyePosition();
        List<Wall> walls = walls(ctx);
        if (walls.isEmpty()) return fail(ctx, "There aren't any walls here.");
        int closest = 0;
        for (int i = 1; i < walls.size(); i++) {
            if (walls.get(i).distanceTo(at) < walls.get(closest).distanceTo(at)) closest = i;
        }
        int index = closest;
        return change(ctx, "Removed the closest wall.", json -> json.getAsJsonArray("walls").remove(index));
    }

    private static List<Wall> walls(CommandContext<CommandSourceStack> ctx) {
        Zone zone = UltraZones.of(ctx.getSource().getLevel());
        return zone == null || zone.walls() == null ? List.of() : zone.walls();
    }

    private static int showWalls(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        if (walls(ctx).isEmpty()) return fail(ctx, "There aren't any walls here.");
        SHOWING.put(player.getUUID(), SHOW_TICKS);
        return 1;
    }

    static void tick(MinecraftServer server) {
        if (SHOWING.isEmpty()) return;
        SHOWING.replaceAll((id, left) -> left - 1);
        SHOWING.forEach((id, left) -> {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            Zone zone = player == null ? null : UltraZones.of(player.level());
            if (zone == null || zone.walls() == null || left % SHOW_EVERY != 0) return;
            Vec3 offset = zone.fromWalls(player.position());
            for (Wall wall : zone.walls()) {
                int wide = Math.clamp((int) Math.ceil(wall.width()), 1, SHOW_MOST);
                int high = Math.clamp((int) Math.ceil(wall.height()), 1, SHOW_MOST);
                for (int i = 0; i <= wide; i++) {
                    for (int j = 0; j <= high; j++) {
                        Vec3 at = wall.point((double) i / wide, (double) j / high).add(offset);
                        if (at.distanceToSqr(player.position()) > SHOW_RANGE * SHOW_RANGE) continue;
                        if (Math.abs(at.y - player.getY()) > SHOW_HEIGHT) continue;
                        ((ServerLevel) player.level()).sendParticles(player, ParticleTypes.END_ROD, true, at.x, at.y, at.z,
                                1, 0, 0, 0, 0);
                    }
                }
            }
        });
        SHOWING.values().removeIf(left -> left <= 0);
    }

    private static int change(CommandContext<CommandSourceStack> ctx, String message, Consumer<JsonObject> edit) {
        ServerLevel level = ctx.getSource().getLevel();
        UltraWorlds.World world = UltraWorlds.get(level.dimension());
        if (world == null) return fail(ctx, "You're not in a custom Ultra Beast world.");
        Path file = file(level.getServer(), world.id());
        if (file == null) return fail(ctx, NOT_IN_DATAPACKS);
        JsonObject json = world.json().deepCopy();
        edit.accept(json);
        try {
            UltraWorlds.World changed = UltraWorlds.parse(world.id(), json);
            write(file, json);
            UltraWorlds.change(level.getServer(), changed);
            WaysHome.closeAll(level);
        } catch (IllegalArgumentException e) {
            return fail(ctx, "Could not do that: " + e.getMessage() + ".");
        } catch (IOException e) {
            Wormholes.LOGGER.error("Couldn't write {}", file, e);
            return fail(ctx, "Could not save the file. The game log says why.");
        }
        return done(ctx, message);
    }

    private static @Nullable Path file(MinecraftServer server, ResourceLocation world) {
        try (Stream<Path> packs = Files.list(datapacks(server))) {
            String path = "data/" + world.getNamespace() + "/" + UltraWorlds.DIRECTORY + "/" + world.getPath() + ".json";
            return packs.map(pack -> pack.resolve(path))
                    .filter(Files::isRegularFile).findFirst().orElse(null);
        } catch (IOException e) {
            return null;
        }
    }

    private static int saveBuild(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerLevel level = ctx.getSource().getLevel();
        MinecraftServer server = level.getServer();
        UltraWorlds.World world = UltraWorlds.get(level.dimension());
        if (world == null) return fail(ctx, "You're not in a custom Ultra Beast world.");
        Path file = file(server, world.id());
        if (file == null) return fail(ctx, NOT_IN_DATAPACKS);
        BoundingBox box = BoundingBox.fromCorners(BlockPosArgument.getBlockPos(ctx, "from"),
                BlockPosArgument.getBlockPos(ctx, "to"));
        if ((long) box.getXSpan() * box.getYSpan() * box.getZSpan() > MAX_VOLUME) return fail(ctx, "That's too big to save.");
        BlockPos from = new BlockPos(box.minX(), box.minY(), box.minZ());
        int blocks = 0;
        for (BlockPos pos : BlockPos.betweenClosed(from, new BlockPos(box.maxX(), box.maxY(), box.maxZ()))) {
            if (level.getBlockState(pos).isAir()) continue;
            blocks++;
            if (blocks > MAX_BLOCKS) return fail(ctx, "That's more than a million blocks, which is too many to save.");
        }
        if (blocks == 0) return fail(ctx, "There's nothing there to save.");
        ResourceLocation build = world.id().withSuffix("_build");
        try {
            StructureTemplate template = new StructureTemplate();
            template.fillFromWorld(level, from, box.getLength().offset(1, 1, 1), true, Blocks.AIR);
            CompoundTag tag = NbtUtils.addCurrentDataVersion(template.save(new CompoundTag()));
            ListTag kept = new ListTag();
            for (Tag entity : tag.getList("entities", Tag.TAG_COMPOUND)) {
                String type = ((CompoundTag) entity).getCompound("nbt").getString("id");
                if (!NOT_SAVED.contains(type.split(":")[0])) kept.add(entity);
            }
            tag.put("entities", kept);
            Path structure = file.getParent().getParent().getParent().resolve("structure/" + build.getPath() + ".nbt");
            Files.createDirectories(structure.getParent());
            NbtIo.writeCompressed(tag, structure);
            JsonObject placed = new JsonObject();
            placed.addProperty("structure", build.toString());
            placed.add("position", numbers(from.getX(), from.getY(), from.getZ()));
            if (change(ctx, "Saved the build. (" + blocks + " blocks)", json -> json.add("build", placed)) == 0) return 0;
            UltraWorlds.built(server, level, build);
        } catch (IOException | RuntimeException e) {
            Wormholes.LOGGER.error("Couldn't save the build for {}", world.id(), e);
            return fail(ctx, "Could not save the build. The game log says why.");
        }
        return 1;
    }

    private static JsonArray numbers(double... values) {
        JsonArray list = new JsonArray();
        for (double value : values) {
            double rounded = Math.round(value * 100) / 100.0;
            if (rounded == Math.rint(rounded)) list.add((long) rounded);
            else list.add(rounded);
        }
        return list;
    }

    private static String spaced(JsonElement value) {
        return value.toString().replace(",", ", ").replace("\":", "\": ");
    }

    private static void write(Path file, JsonObject json) throws IOException {
        List<String> lines = new ArrayList<>();
        for (Map.Entry<String, JsonElement> entry : json.entrySet()) {
            lines.add("  \"" + entry.getKey() + "\": " + spaced(entry.getValue()));
        }
        Files.createDirectories(file.getParent());
        Files.writeString(file, "{\n" + String.join(",\n", lines) + "\n}\n");
    }
}
