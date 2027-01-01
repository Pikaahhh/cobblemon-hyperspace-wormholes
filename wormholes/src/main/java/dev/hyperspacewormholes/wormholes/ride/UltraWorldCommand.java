package dev.hyperspacewormholes.wormholes.ride;

import com.google.gson.*;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.*;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.boss.*;
import dev.hyperspacewormholes.wormholes.world.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.*;
import net.minecraft.commands.*;
import net.minecraft.commands.arguments.coordinates.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;

public final class UltraWorldCommand {
    private static final int MAX_BLOCKS = 1_000_000;
    private static final long MAX_VOLUME = 64_000_000;
    private static final Map<String, Integer> TIMES = Map.of("day", 1000, "noon", 6000, "night", 13000, "midnight", 18000);
    private static final String NOT_CUSTOM = "You're not in a custom Ultra Beast world.";
    private static final String NO_WALLS = "There aren't any walls here.";
    private static final String NOT_IN_DATAPACKS =
            "That world's datapack isn't a folder in this world's datapacks folder, so it can't be changed from here.";

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        SuggestionProvider<CommandSourceStack> pokemonNames = (ctx, builder) ->
                SharedSuggestionProvider.suggest(WormholePokemon.getSpeciesNames(), builder);
        SuggestionProvider<CommandSourceStack> worldNames = (ctx, builder) ->
                SharedSuggestionProvider.suggest(UltraWorlds.getDimensions().stream().map(world -> world.location().getPath()), builder);
        SuggestionProvider<CommandSourceStack> bossNames = (ctx, builder) ->
                SharedSuggestionProvider.suggest(BossDefs.getIds().stream().map(UltraWorldCommand::getShortName), builder);

        var create = Commands.argument("name", StringArgumentType.word())
                .executes(ctx -> createWorld(ctx, ""))
                .then(Commands.argument("pokemon", StringArgumentType.greedyString()).suggests(pokemonNames)
                        .executes(ctx -> createWorld(ctx, StringArgumentType.getString(ctx, "pokemon"))));
        var visit = Commands.argument("world", StringArgumentType.greedyString()).suggests(worldNames)
                .executes(UltraWorldCommand::visitWorld);
        var addBoss = Commands.argument("boss", StringArgumentType.greedyString()).suggests(bossNames)
                .executes(UltraWorldCommand::addBoss);
        var addWall = Commands.argument("from", Vec3Argument.vec3(false))
                .then(Commands.argument("to", Vec3Argument.vec3(false)).executes(UltraWorldCommand::addWall));
        var saveBuild = Commands.argument("from", BlockPosArgument.blockPos())
                .then(Commands.argument("to", BlockPosArgument.blockPos()).executes(UltraWorldCommand::saveBuild));

        var setSpawning = Commands.argument("enabled", BoolArgumentType.bool())
                .executes(ctx -> setSpawning(ctx, BoolArgumentType.getBool(ctx, "enabled")));
        var setWeather = Commands.argument("enabled", BoolArgumentType.bool())
                .executes(ctx -> setWeather(ctx, BoolArgumentType.getBool(ctx, "enabled")));
        var setBuilding = Commands.argument("enabled", BoolArgumentType.bool())
                .executes(ctx -> setBuilding(ctx, BoolArgumentType.getBool(ctx, "enabled")));
        var setReset = Commands.argument("enabled", BoolArgumentType.bool())
                .executes(ctx -> setReset(ctx, BoolArgumentType.getBool(ctx, "enabled")));
        var setBeastFacing = Commands.literal("setUltraBeastFacing").executes(UltraWorldCommand::setBeastFacing)
                .then(Commands.literal("normal").executes(UltraWorldCommand::clearBeastFacing));
        var setTime = Commands.literal("setTime")
                .then(Commands.argument("time", IntegerArgumentType.integer(0, UltraWorlds.DAY_LENGTH - 1))
                        .executes(ctx -> setTime(ctx, IntegerArgumentType.getInteger(ctx, "time"))))
                .then(Commands.literal("normal").executes(UltraWorldCommand::clearTime));
        TIMES.forEach((name, time) -> setTime.then(Commands.literal(name).executes(ctx -> setTime(ctx, time))));

        dispatcher.register(Commands.literal("ultraworld").requires(source -> source.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("create").then(create))
                .then(Commands.literal("visit").then(visit))
                .then(Commands.literal("setArrival").executes(ctx -> setPosition(ctx, "arrival", "arrival spot")))
                .then(Commands.literal("setUltraBeast").executes(ctx -> setPosition(ctx, "ultra_beast", "Ultra Beast's spot")))
                .then(setBeastFacing)
                .then(Commands.literal("setWormhole").executes(ctx -> setPosition(ctx, "wormhole", "wormhole home")))
                .then(Commands.literal("addBoss").then(addBoss))
                .then(Commands.literal("removeBoss").executes(UltraWorldCommand::removeBoss))
                .then(Commands.literal("addWall").then(addWall))
                .then(Commands.literal("removeWall").executes(UltraWorldCommand::removeWall))
                .then(Commands.literal("showWalls").executes(UltraWorldCommand::showWalls))
                .then(Commands.literal("saveBuild").then(saveBuild))
                .then(Commands.literal("setSpawning").then(setSpawning))
                .then(Commands.literal("setWeather").then(setWeather))
                .then(Commands.literal("setBuilding").then(setBuilding))
                .then(Commands.literal("setReset").then(setReset))
                .then(setTime));
    }

    private static int fail(CommandContext<CommandSourceStack> ctx, String message) {
        ctx.getSource().sendFailure(Component.literal(message));
        return 0;
    }

    private static int succeed(CommandContext<CommandSourceStack> ctx, String message) {
        ctx.getSource().sendSuccess(() -> Component.literal(message), true);
        return 1;
    }

    private static int createWorld(CommandContext<CommandSourceStack> ctx, String pokemon) {
        MinecraftServer server = ctx.getSource().getServer();
        String name = StringArgumentType.getString(ctx, "name").toLowerCase(Locale.ROOT);
        ResourceLocation id = ResourceLocation.tryBuild(name, name);
        if (id == null || name.equals(ResourceLocation.DEFAULT_NAMESPACE) || name.equals(Wormholes.MOD_ID) || name.startsWith(".")) {
            return fail(ctx, "That name can't be used.");
        }
        Path packFolder = UltraWorldFiles.getDatapackFolder(server).resolve(name);
        if (Files.exists(packFolder) || server.getLevel(ResourceKey.create(Registries.DIMENSION, id)) != null) {
            return fail(ctx, "There's already a datapack or dimension called " + name + ".");
        }
        String species = pokemon.trim().toLowerCase(Locale.ROOT);
        if (!species.contains(":")) species = "cobblemon:" + species;
        if (!pokemon.isEmpty() && !WormholePokemon.isImplemented(species)) return fail(ctx, "Could not find that Pokémon.");
        if (UltraBeasts.getName(species).equals("necrozma")) return fail(ctx, "Necrozma's world can't be changed.");

        try {
            UltraWorldFiles.createPack(packFolder, id);
            if (!pokemon.isEmpty()) UltraWorldFiles.writeBeastFile(server, packFolder, id, species);
        } catch (IOException | RuntimeException e) {
            Wormholes.LOGGER.error("Couldn't make the Ultra Beast world {}", name, e);
            return fail(ctx, "Could not make the datapack. The game log says why.");
        }
        return succeed(ctx, "Created " + name + " in the world's datapacks folder. Restart the world, then use /ultraworld visit "
                + name + ".");
    }

    private static int visitWorld(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        String name = StringArgumentType.getString(ctx, "world").trim().toLowerCase(Locale.ROOT);
        for (ResourceKey<Level> dimension : UltraWorlds.getDimensions()) {
            if (!dimension.location().getPath().equals(name) && !dimension.location().toString().equals(name)) continue;
            ServerLevel level = player.server.getLevel(dimension);
            if (level == null) return fail(ctx, "That world needs a restart first.");
            if (!UltraDimensions.isUltra(player.level())) {
                HomePoint home = new HomePoint(player.level().dimension(), player.position(), player.getYRot());
                player.setAttached(Wormholes.ULTRA_HOME, home);
                player.setAttached(Wormholes.RETURN_POINT, home);
            }
            Zone zone = UltraWorlds.getZone(dimension);
            Vec3 pos = zone.getStandingPos(zone.arrival());
            player.teleportTo(level, pos.x, pos.y, pos.z, zone.yaw(), 0);
            return 1;
        }
        return fail(ctx, "Could not find that world.");
    }

    private static int setPosition(CommandContext<CommandSourceStack> ctx, String key, String label) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        JsonArray position = getStandingPos(player);
        String shown = position.get(0) + ", " + position.get(1) + ", " + position.get(2);
        return changeWorldFile(ctx, "Set the " + label + ". (" + shown + ")", json -> {
            json.add(key, position);
            if (key.equals("arrival")) json.addProperty("facing", getFacing(player));
        });
    }

    private static JsonArray getStandingPos(ServerPlayer player) {
        return UltraWorldFiles.createNumberArray(Mth.floor(player.getX()) + 0.5, player.getY(), Mth.floor(player.getZ()) + 0.5);
    }

    private static int getFacing(ServerPlayer player) {
        return Math.round(Mth.wrapDegrees(player.getYRot()));
    }

    private static String getShortName(ResourceLocation boss) {
        if (boss.getNamespace().equals(Wormholes.MOD_ID)) return boss.getPath();
        return boss.toString();
    }

    private static int addBoss(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        BossDef def = BossDefs.find(StringArgumentType.getString(ctx, "boss").trim().toLowerCase(Locale.ROOT));
        if (def == null) return fail(ctx, "Could not find a boss that fit that title.");
        JsonObject boss = new JsonObject();
        boss.addProperty("boss", def.id.toString());
        boss.add("position", getStandingPos(player));
        boss.addProperty("facing", getFacing(player));
        return changeWorldFile(ctx, "Added the boss " + getShortName(def.id) + ".", json -> addToList(json, "bosses", boss));
    }

    private static void addToList(JsonObject json, String key, JsonObject added) {
        if (!json.has(key)) json.add(key, new JsonArray());
        json.getAsJsonArray(key).add(added);
    }

    private static int removeBoss(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Vec3 pos = ctx.getSource().getPlayerOrException().position();
        UltraWorlds.World world = UltraWorlds.get(ctx.getSource().getLevel().dimension());
        if (world == null) return fail(ctx, NOT_CUSTOM);
        if (world.bosses().isEmpty()) return fail(ctx, "There aren't any bosses in this world's file.");
        int closest = findClosest(world.bosses(), boss -> boss.pos().distanceToSqr(pos));
        return changeWorldFile(ctx, "Removed the boss " + getShortName(world.bosses().get(closest).boss()) + ".",
                json -> json.getAsJsonArray("bosses").remove(closest));
    }

    private static <T> int findClosest(List<T> list, ToDoubleFunction<T> distance) {
        return list.indexOf(Collections.min(list, Comparator.comparingDouble(distance)));
    }

    private static int addWall(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Vec3 from = Vec3Argument.getVec3(ctx, "from"), to = Vec3Argument.getVec3(ctx, "to");
        JsonObject wall = new JsonObject();
        wall.add("from", UltraWorldFiles.createNumberArray(from.x, from.y, from.z));
        wall.add("to", UltraWorldFiles.createNumberArray(to.x, to.y, to.z));
        String message = "Added a wall. You can still walk through it in Creative.";
        if (from.y == to.y) message = "Added a floor. For a normal wall, make one corner higher than the other.";
        int added = changeWorldFile(ctx, message, json -> addToList(json, "walls", wall));
        if (added > 0) showWalls(ctx);
        return added;
    }

    private static int removeWall(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Vec3 pos = ctx.getSource().getPlayerOrException().getEyePosition();
        List<Wall> walls = WallPreview.getWalls(ctx.getSource().getLevel());
        if (walls.isEmpty()) return fail(ctx, NO_WALLS);
        int closest = findClosest(walls, wall -> wall.distanceTo(pos));
        return changeWorldFile(ctx, "Removed the closest wall.", json -> json.getAsJsonArray("walls").remove(closest));
    }

    private static int showWalls(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        if (WallPreview.getWalls(ctx.getSource().getLevel()).isEmpty()) return fail(ctx, NO_WALLS);
        WallPreview.show(player);
        return 1;
    }

    private static int setSpawning(CommandContext<CommandSourceStack> ctx, boolean enabled) {
        String message = enabled ? "Pokémon and mobs can now spawn here." : "Nothing will spawn here by itself anymore.";
        return changeWorldFile(ctx, message, json -> json.addProperty("spawning", enabled));
    }

    private static int setWeather(CommandContext<CommandSourceStack> ctx, boolean enabled) {
        String message = enabled ? "It can now rain here." : "It won't rain here anymore.";
        return changeWorldFile(ctx, message, json -> json.addProperty("weather", enabled));
    }

    private static int setBuilding(CommandContext<CommandSourceStack> ctx, boolean enabled) {
        String message = enabled ? "Players can now build here." : "Only players in Creative can build here now.";
        return changeWorldFile(ctx, message, json -> json.addProperty("building", enabled));
    }

    private static int setReset(CommandContext<CommandSourceStack> ctx, boolean enabled) {
        UltraWorlds.World world = UltraWorlds.get(ctx.getSource().getLevel().dimension());
        if (enabled && world != null && !UltraWorldBuilds.isSaved(ctx.getSource().getServer(), world.build())) {
            return fail(ctx, "Save your build with /ultraworld saveBuild first, or there would be nothing to put back.");
        }
        String message = "This world won't reset anymore.";
        if (enabled) {
            message = "This world will now go back to its saved build on every restart. "
                    + "Anything you change after /ultraworld saveBuild will be lost.";
        }
        return changeWorldFile(ctx, message, json -> json.addProperty("reset", enabled));
    }

    private static int setBeastFacing(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        int facing = getFacing(ctx.getSource().getPlayerOrException());
        return changeWorldFile(ctx, "The Ultra Beast will now face the way you're looking.",
                json -> json.addProperty("ultra_beast_facing", facing));
    }

    private static int clearBeastFacing(CommandContext<CommandSourceStack> ctx) {
        return changeWorldFile(ctx, "The Ultra Beast is back to facing whoever arrives.", json -> json.remove("ultra_beast_facing"));
    }

    private static int setTime(CommandContext<CommandSourceStack> ctx, int time) {
        return changeWorldFile(ctx, "The time here now stays at " + time + ".", json -> json.addProperty("time", time));
    }

    private static int clearTime(CommandContext<CommandSourceStack> ctx) {
        return changeWorldFile(ctx, "The time here is back to normal.", json -> json.remove("time"));
    }

    private static int changeWorldFile(CommandContext<CommandSourceStack> ctx, String message, Consumer<JsonObject> edit) {
        ServerLevel level = ctx.getSource().getLevel();
        UltraWorlds.World world = UltraWorlds.get(level.dimension());
        if (world == null) return fail(ctx, NOT_CUSTOM);
        Path file = UltraWorldFiles.findWorldFile(level.getServer(), world.id());
        if (file == null) return fail(ctx, NOT_IN_DATAPACKS);
        JsonObject json = world.json().deepCopy();
        edit.accept(json);
        try {
            UltraWorlds.World changed = UltraWorlds.parse(world.id(), json);
            UltraWorldFiles.write(file, json);
            UltraWorlds.changeWorld(level.getServer(), changed);
            WaysHome.closeAll(level);
        } catch (IllegalArgumentException e) {
            return fail(ctx, "Could not do that: " + e.getMessage() + ".");
        } catch (IOException e) {
            Wormholes.LOGGER.error("Couldn't write {}", file, e);
            return fail(ctx, "Could not save the file. The game log says why.");
        }
        return succeed(ctx, message);
    }

    private static int saveBuild(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerLevel level = ctx.getSource().getLevel();
        UltraWorlds.World world = UltraWorlds.get(level.dimension());
        if (world == null) return fail(ctx, NOT_CUSTOM);
        Path file = UltraWorldFiles.findWorldFile(level.getServer(), world.id());
        if (file == null) return fail(ctx, NOT_IN_DATAPACKS);

        BlockPos from = BlockPosArgument.getBlockPos(ctx, "from");
        BlockPos to = BlockPosArgument.getBlockPos(ctx, "to");
        BoundingBox box = BoundingBox.fromCorners(from, to);
        if ((long) box.getXSpan() * box.getYSpan() * box.getZSpan() > MAX_VOLUME) return fail(ctx, "That's too big to save.");
        long blocks = BlockPos.betweenClosedStream(box).filter(pos -> !level.getBlockState(pos).isAir())
                .limit(MAX_BLOCKS + 1).count();
        if (blocks > MAX_BLOCKS) return fail(ctx, "That's more than a million blocks, which is too many to save.");
        if (blocks == 0) return fail(ctx, "There's nothing there to save.");

        ResourceLocation build = world.id().withSuffix("_build");
        JsonObject buildJson = new JsonObject();
        buildJson.addProperty("structure", build.toString());
        buildJson.add("position", UltraWorldFiles.createNumberArray(box.minX(), box.minY(), box.minZ()));
        try {
            UltraWorldFiles.saveBuild(level, box, file, world.id(), build);
            String message = "Saved the build. (" + blocks + " blocks)";
            if (changeWorldFile(ctx, message, json -> json.add("build", buildJson)) == 0) return 0;
            UltraWorldBuilds.markPlaced(level, build, box);
        } catch (IOException | RuntimeException e) {
            Wormholes.LOGGER.error("Couldn't save the build for {}", world.id(), e);
            return fail(ctx, "Could not save the build. The game log says why.");
        }
        return 1;
    }
}
