package dev.hyperspacewormholes.hyperspace;

import static com.mojang.brigadier.arguments.BoolArgumentType.getBool;
import static com.mojang.brigadier.arguments.IntegerArgumentType.getInteger;
import static com.mojang.brigadier.arguments.StringArgumentType.getString;
import static net.minecraft.commands.arguments.EntityArgument.getPlayers;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.*;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import dev.hyperspacewormholes.wormholes.*;
import java.util.*;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.*;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.*;
import net.minecraft.server.level.*;
import net.minecraft.world.level.Level;

public class HyperspaceCommand {
    private static final int CLEAR_RADIUS = 128;
    private static final int LOCATE_RANGE = 500;

    private interface PlayerCommand {
        int run(CommandContext<CommandSourceStack> ctx, CommandSourceStack source, ServerPlayer player);
    }

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registries, env) -> {
            dispatcher.register(Commands.literal("hyperspace")
                    .requires(source -> source.hasPermission(Commands.LEVEL_GAMEMASTERS))
                    .then(createDistortionNode())
                    .then(clearDistortionsNode())
                    .then(Commands.literal("locateDistortion")
                            .executes(playerOnly((ctx, source, player) -> locateDistortion(source, player))))
                    .then(bossClearedNode())
                    .then(pityNode()));
            dispatcher.register(Commands.literal("stuck").executes(ctx -> freePlayer(ctx.getSource().getPlayerOrException())));
        });
    }

    private static LiteralArgumentBuilder<CommandSourceStack> createDistortionNode() {
        return Commands.literal("createDistortion")
                .executes(playerOnly((ctx, source, player) -> createDistortion(source, player, "")))
                .then(Commands.argument("options", StringArgumentType.greedyString())
                        .suggests((ctx, builder) -> DistortionOptions.suggest(builder))
                        .executes(playerOnly((ctx, source, player) ->
                                createDistortion(source, player, getString(ctx, "options")))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> clearDistortionsNode() {
        return Commands.literal("clearDistortions")
                .executes(ctx -> clearDistortions(ctx.getSource(), CLEAR_RADIUS))
                .then(Commands.argument("radius", IntegerArgumentType.integer())
                        .executes(ctx -> clearDistortions(ctx.getSource(), getInteger(ctx, "radius"))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> bossClearedNode() {
        return Commands.literal("bossCleared")
                .then(Commands.argument("cleared", BoolArgumentType.bool())
                        .executes(playerOnly((ctx, source, player) -> setBossCleared(ctx, List.of(player))))
                        .then(Commands.argument("targets", EntityArgument.players())
                                .executes(ctx -> setBossCleared(ctx, getPlayers(ctx, "targets")))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> pityNode() {
        return Commands.literal("pity")
                .executes(playerOnly((ctx, source, player) -> {
                    int pity = player.getAttachedOrElse(Wormholes.SPLICES_WITHOUT_HOOPA, 0);
                    return succeed(source, "Your pity is " + pity + ".", false, pity);
                }))
                .then(Commands.literal("set")
                        .executes(ctx -> fail(ctx.getSource(), "A pity amount is required."))
                        .then(Commands.argument("amount", IntegerArgumentType.integer())
                                .executes(playerOnly((ctx, source, player) ->
                                        setPity(source, player, getInteger(ctx, "amount"))))))
                .then(Commands.literal("clear")
                        .executes(playerOnly((ctx, source, player) -> clearPity(source, player))));
    }

    private static Command<CommandSourceStack> playerOnly(PlayerCommand command) {
        return ctx -> {
            ServerPlayer player = ctx.getSource().getPlayer();
            if (player == null) return fail(ctx.getSource(), "This command can only be run by a player.");
            return command.run(ctx, ctx.getSource(), player);
        };
    }

    private static int createDistortion(CommandSourceStack source, ServerPlayer player, String text) {
        DistortionOptions options = new DistortionOptions(text);
        String problem = options.findProblem(player);
        if (problem != null) return fail(source, problem);

        Distortions.Distortion placed = options.place(player);
        if (placed == null) return fail(source, "Requires 3x3 area in front of player to place.");
        String description = placed.describe(null, player.level().getGameTime());
        return succeed(source, "Created a spatial distortion: " + description, true, 1);
    }

    private static int clearDistortions(CommandSourceStack source, int radius) {
        if (radius < 0) return fail(source, "Cannot clear distortions in a negative radius.");
        boolean inOverworld = source.getLevel().dimension().equals(Level.OVERWORLD);
        int cleared = inOverworld ? Distortions.clear(source.getLevel(), source.getPosition(), radius) : 0;
        if (cleared == 0) return fail(source, "There are no distortions nearby.");
        return succeed(source, "Cleared " + cleared + (cleared == 1 ? " distortion." : " distortions."), true, cleared);
    }

    private static int locateDistortion(CommandSourceStack source, ServerPlayer player) {
        boolean inOverworld = player.level().dimension().equals(Level.OVERWORLD);
        Distortions.Distortion nearest = inOverworld ? Distortions.findNearest(player) : null;
        if (nearest == null || nearest.distanceTo(player) > LOCATE_RANGE) {
            return fail(source, "There are no distortions within " + LOCATE_RANGE + " blocks of you.");
        }

        String pos = nearest.x + ", " + nearest.y + ", " + nearest.z;
        Component coordinates = ComponentUtils.wrapInSquareBrackets(Component.literal(pos))
                .withStyle(style -> style.withColor(ChatFormatting.GREEN)
                        .withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, "/tp @s " + pos.replace(",", "")))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                                Component.translatable("chat.coordinates.tooltip"))));
        long blocks = Math.round(nearest.distanceTo(player));
        source.sendSuccess(() -> Component.literal("The nearest distortion is at ").append(coordinates)
                .append(" (" + blocks + " blocks away)"), false);
        return (int) blocks;
    }

    private static int setBossCleared(CommandContext<CommandSourceStack> ctx, Collection<ServerPlayer> players) {
        boolean cleared = getBool(ctx, "cleared");
        for (ServerPlayer player : players) player.setAttached(Wormholes.HOOPA_BEATEN, cleared);
        String who = players.size() == 1 ? players.iterator().next().getScoreboardName() : players.size() + " players";
        return succeed(ctx.getSource(), "Set boss cleared to " + cleared + " for " + who + ".", true, players.size());
    }

    private static int setPity(CommandSourceStack source, ServerPlayer player, int amount) {
        int max = GameplayConfig.get().hoopaPity;
        if (amount < 0) return fail(source, "Cannot set pity to a negative number.");
        if (amount > max) return fail(source, "Cannot set pity above " + max + ".");
        player.setAttached(Wormholes.SPLICES_WITHOUT_HOOPA, amount);
        return succeed(source, "Set your pity to " + amount + ".", false, amount);
    }

    private static int clearPity(CommandSourceStack source, ServerPlayer player) {
        int pity = player.getAttachedOrElse(Wormholes.SPLICES_WITHOUT_HOOPA, 0);
        if (pity == 0) return fail(source, "You have no pity to clear.");
        player.setAttached(Wormholes.SPLICES_WITHOUT_HOOPA, 0);
        return succeed(source, "Cleared your pity.", false, 1);
    }

    private static int freePlayer(ServerPlayer player) {
        if (!Hyperspace.inHyperspace(player)) {
            player.sendSystemMessage(Component.literal("You can only use this inside Hyperspace.").withStyle(ChatFormatting.RED));
            return 0;
        }
        if (WorldData.trip(player) != WorldData.Trip.NONE) {
            Trips.leave(player, true);
            return 1;
        }

        // They're in here without a trip and there's no portal to send them back to. Spawn will have to do
        ServerLevel overworld = player.server.overworld();
        BlockPos spawn = overworld.getSharedSpawnPos();
        Trips.recallParty(player);
        player.teleportTo(overworld, spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, player.getYRot(), player.getXRot());
        return 1;
    }

    private static int fail(CommandSourceStack source, String message) {
        source.sendFailure(Component.literal(message));
        return 0;
    }

    private static int succeed(CommandSourceStack source, String message, boolean tellOperators, int result) {
        source.sendSuccess(() -> Component.literal(message), tellOperators);
        return result;
    }
}
