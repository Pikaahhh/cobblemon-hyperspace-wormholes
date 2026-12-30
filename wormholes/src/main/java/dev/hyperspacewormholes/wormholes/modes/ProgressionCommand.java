package dev.hyperspacewormholes.wormholes.modes;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.*;
import com.mojang.brigadier.builder.*;
import com.mojang.brigadier.context.CommandContext;
import java.util.*;
import java.util.function.*;
import java.util.stream.Stream;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.*;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

final class ProgressionCommand {
    private interface PlayersAction {
        int run(CommandContext<CommandSourceStack> ctx, Collection<ServerPlayer> players);
    }

    static LiteralArgumentBuilder<CommandSourceStack> createNode() {
        return Commands.literal("progression").requires(source -> source.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .executes(ctx -> show(ctx, List.of(ctx.getSource().getPlayerOrException())))
                .then(createModeNode())
                .then(createPlayerNode());
    }

    private static ArgumentBuilder<CommandSourceStack, ?> createModeNode() {
        var targets = Commands.argument("targets", EntityArgument.players()).executes(forTargets(ProgressionCommand::showMode))
                .then(Commands.literal("reset").executes(forTargets(ProgressionCommand::resetMode)));
        for (HwMode mode : HwMode.values()) {
            targets.then(Commands.literal(mode.id()).executes(forTargets((ctx, players) -> setMode(ctx, players, mode))));
        }
        return Commands.literal("mode").executes(ctx -> showMode(ctx, List.of(ctx.getSource().getPlayerOrException()))).then(targets);
    }

    private static ArgumentBuilder<CommandSourceStack, ?> createPlayerNode() {
        return Commands.argument("targets", EntityArgument.players()).executes(forTargets(ProgressionCommand::show))
                .then(createBeastNode("beat", true))
                .then(createBeastNode("unbeat", false))
                .then(createBossNode("Necrozma", Progression.Progress::withNecrozma))
                .then(createBossNode("Hoopa", Progression.Progress::withHoopa))
                .then(Commands.literal("reset").executes(forTargets(ProgressionCommand::resetProgress)));
    }

    private static ArgumentBuilder<CommandSourceStack, ?> createBeastNode(String name, boolean beaten) {
        return Commands.literal(name).then(Commands.argument("ultraBeast", StringArgumentType.word())
                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(
                        Stream.concat(Progression.getRequired().stream(), Stream.of("all")), builder))
                .executes(forTargets((ctx, players) -> markBeasts(ctx, players, beaten))));
    }

    private static ArgumentBuilder<CommandSourceStack, ?> createBossNode(String name,
            BiFunction<Progression.Progress, Boolean, Progression.Progress> change) {
        return Commands.literal(name.toLowerCase(Locale.ROOT)).then(Commands.argument("beaten", BoolArgumentType.bool())
                .executes(forTargets((ctx, players) -> {
                    boolean beaten = BoolArgumentType.getBool(ctx, "beaten");
                    for (ServerPlayer player : players) {
                        Progression.save(player, change.apply(Progression.getProgress(player), beaten));
                    }
                    return reply(ctx, players, "Marked " + name + getMarkText(beaten) + " in Progression for " + getNames(players) + ".");
                })));
    }

    private static Command<CommandSourceStack> forTargets(PlayersAction action) {
        return ctx -> action.run(ctx, EntityArgument.getPlayers(ctx, "targets"));
    }

    private static int reply(CommandContext<CommandSourceStack> ctx, Collection<ServerPlayer> players, String text) {
        ctx.getSource().sendSuccess(() -> Component.literal(text), true);
        return players.size();
    }

    private static int showEach(CommandContext<CommandSourceStack> ctx, Collection<ServerPlayer> players,
            Function<ServerPlayer, String> text) {
        for (ServerPlayer player : players) {
            ctx.getSource().sendSuccess(() -> Component.literal(getName(player) + text.apply(player)), false);
        }
        return players.size();
    }

    private static String getName(ServerPlayer player) {
        return player.getGameProfile().getName();
    }

    private static String getNames(Collection<ServerPlayer> players) {
        return players.size() == 1 ? getName(players.iterator().next()) : players.size() + " players";
    }

    private static String getModeName(HwMode mode) {
        return mode == HwMode.STANDARD ? "Standard" : "Progression";
    }

    private static String getMarkText(boolean beaten) {
        return beaten ? " as beaten" : " as not beaten";
    }

    private static int showMode(CommandContext<CommandSourceStack> ctx, Collection<ServerPlayer> players) {
        return showEach(ctx, players, player -> {
            HwMode picked = HwModes.getChosenMode(player);
            if (HwModes.isProgressionForced(player.server)) {
                String pick = "they haven't picked a mode";
                if (picked != null) pick = "their own pick is " + getModeName(picked);
                return " plays Progression, forced by the forceProgressionMode gamerule (" + pick + ").";
            }
            if (picked == null) return " hasn't picked an H&W mode yet, so they play Standard.";
            return " plays " + getModeName(picked) + ".";
        });
    }

    private static int setMode(CommandContext<CommandSourceStack> ctx, Collection<ServerPlayer> players, HwMode mode) {
        for (ServerPlayer player : players) {
            HwModes.setMode(player, mode);
            player.sendSystemMessage(HwModes.addForcedNote(player, HwModes.createChosenMessage(mode)).withStyle(ChatFormatting.GRAY));
        }

        String text = getNames(players) + (players.size() == 1 ? " now plays " : " now play ") + getModeName(mode) + ".";
        if (HwModes.isProgressionForced(ctx.getSource().getServer())) {
            text += " forceProgressionMode is on, so everyone plays Progression until it's turned off. This pick comes back then.";
        }
        return reply(ctx, players, text);
    }

    private static int resetMode(CommandContext<CommandSourceStack> ctx, Collection<ServerPlayer> players) {
        players.forEach(HwModes::reset);
        boolean isOne = players.size() == 1;
        boolean isForced = HwModes.isProgressionForced(ctx.getSource().getServer());
        boolean isAsked = HwModes.isModeScreenShown();
        String who = getNames(players);
        if (isAsked && !isForced) return reply(ctx, players, who + (isOne ? " is" : " are") + " asked to pick an H&W mode again.");
        return reply(ctx, players, who + (isOne ? " has" : " have") + " no H&W mode now." + describeWithoutMode(isForced, isAsked));
    }

    private static String describeWithoutMode(boolean isForced, boolean isAsked) {
        if (!isForced) return " The mode screen is off, so they play Standard.";
        if (isAsked) return " forceProgressionMode is on, so they play Progression and are asked to pick once it's off.";
        return " forceProgressionMode is on, so they play Progression, and Standard once it's off (the mode screen is off).";
    }

    private static int resetProgress(CommandContext<CommandSourceStack> ctx, Collection<ServerPlayer> players) {
        players.forEach(Progression::reset);
        return reply(ctx, players, "Reset the Progression progress of " + getNames(players) + ".");
    }

    private static int show(CommandContext<CommandSourceStack> ctx, Collection<ServerPlayer> players) {
        return showEach(ctx, players, player -> " " + String.join("\n  ", describeProgress(player)));
    }

    private static List<String> describeProgress(ServerPlayer player) {
        Progression.Progress progress = Progression.getProgress(player);
        List<String> required = Progression.getRequired();
        List<String> remaining = Progression.getRemaining(player);
        List<String> beaten = required.stream().filter(progress::hasBeaten).toList();
        String beatenNames = beaten.isEmpty() ? "" : " (" + String.join(", ", beaten) + ")";
        String necrozma = progress.necrozma() ? "beaten (legendaries and Ultra Beasts can be caught)" : "not beaten";
        String hoopa = progress.hoopa() ? "beaten (Hyperspace legendaries come and can be caught)" : "not beaten (no Hyperspace legendaries)";
        return List.of(
                describeMode(player) + ".",
                "Ultra Beasts beaten: " + beaten.size() + " of " + required.size() + beatenNames,
                "Still to beat: " + (remaining.isEmpty() ? "none" : String.join(", ", remaining)),
                "Post-game Ultra Beasts (after Necrozma): " + String.join(", ", Progression.getPostGame()),
                "Necrozma: " + necrozma,
                "White wormholes: " + describeWhiteWormholes(progress, remaining),
                "Hoopa: " + hoopa,
                "Latest ride counts for them: " + Progression.didRideCount(player));
    }

    private static String describeMode(ServerPlayer player) {
        if (HwModes.isProgressionForced(player.server)) return "plays Progression (forced by the forceProgressionMode gamerule)";
        if (HwModes.playsProgression(player)) return "plays Progression";
        HwMode picked = HwModes.getChosenMode(player);
        String pick = picked == null ? "hasn't picked" : picked.id();
        return "doesn't play Progression (" + pick + "), so none of this applies yet";
    }

    private static String describeWhiteWormholes(Progression.Progress progress, List<String> remaining) {
        if (progress.necrozma()) return "the game's odds, no pity";
        if (remaining.isEmpty()) return "always the Ultra Megalopolis";
        return "Ultra Beast worlds only, beaten ones less often";
    }

    private static int markBeasts(CommandContext<CommandSourceStack> ctx, Collection<ServerPlayer> players, boolean beaten) {
        String name = StringArgumentType.getString(ctx, "ultraBeast");
        List<String> required = Progression.getRequired();
        List<String> beasts = name.equalsIgnoreCase("all") ? required : List.of(Progression.getBeastId(name));
        if (!required.containsAll(beasts)) {
            ctx.getSource().sendFailure(Component.literal("Unknown Ultra Beast: " + name + ". It must be one of "
                    + String.join(", ", required) + "."));
            return 0;
        }

        for (ServerPlayer player : players) {
            Progression.Progress progress = Progression.getProgress(player);
            for (String beast : beasts) progress = beaten ? progress.with(beast) : progress.without(beast);
            Progression.save(player, progress);
        }
        String marked = beasts.size() == 1 ? beasts.getFirst() : "every Ultra Beast";
        return reply(ctx, players, "Marked " + marked + getMarkText(beaten) + " for " + getNames(players) + ".");
    }
}
