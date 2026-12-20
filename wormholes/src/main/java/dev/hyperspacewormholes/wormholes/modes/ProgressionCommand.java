package dev.hyperspacewormholes.wormholes.modes;

import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * /progression, for ops: shows and changes players' Progression progress and their H&W mode.
 * <pre>
 * /progression [targets]
 * /progression &lt;targets&gt; beat &lt;ultra beast|all&gt;
 * /progression &lt;targets&gt; unbeat &lt;ultra beast|all&gt;
 * /progression &lt;targets&gt; necrozma &lt;true|false&gt;
 * /progression &lt;targets&gt; hoopa &lt;true|false&gt;
 * /progression &lt;targets&gt; reset
 * /progression mode [targets]                          shows the H&W mode they play
 * /progression mode &lt;targets&gt; &lt;standard|progression&gt;  sets it
 * /progression mode &lt;targets&gt; reset                    asks them to pick again on the mode screen
 * </pre>
 * While the forceProgressionMode gamerule is on, everyone plays Progression and mode only sets their pick for later.
 */
final class ProgressionCommand {
    private static final String ALL = "all";

    private ProgressionCommand() {}

    static LiteralArgumentBuilder<CommandSourceStack> node() {
        var targets = Commands.argument("targets", EntityArgument.players())
                .executes(ctx -> show(ctx.getSource(), EntityArgument.getPlayers(ctx, "targets")))
                .then(Commands.literal("beat").then(Commands.argument("ultraBeast", StringArgumentType.word())
                        .suggests(ProgressionCommand::suggestBeasts)
                        .executes(ctx -> mark(ctx, true))))
                .then(Commands.literal("unbeat").then(Commands.argument("ultraBeast", StringArgumentType.word())
                        .suggests(ProgressionCommand::suggestBeasts)
                        .executes(ctx -> mark(ctx, false))))
                .then(Commands.literal("necrozma").then(Commands.argument("beaten", BoolArgumentType.bool())
                        .executes(ctx -> necrozma(ctx.getSource(), EntityArgument.getPlayers(ctx, "targets"),
                                BoolArgumentType.getBool(ctx, "beaten")))))
                .then(Commands.literal("hoopa").then(Commands.argument("beaten", BoolArgumentType.bool())
                        .executes(ctx -> hoopa(ctx.getSource(), EntityArgument.getPlayers(ctx, "targets"),
                                BoolArgumentType.getBool(ctx, "beaten")))))
                .then(Commands.literal("reset").executes(ctx -> reset(ctx.getSource(), EntityArgument.getPlayers(ctx, "targets"))));
        return Commands.literal("progression").requires(source -> source.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .executes(ctx -> show(ctx.getSource(), List.of(ctx.getSource().getPlayerOrException())))
                .then(modeNode())
                .then(targets);
    }

    private static LiteralArgumentBuilder<CommandSourceStack> modeNode() {
        LiteralArgumentBuilder<CommandSourceStack> mode = Commands.literal("mode").executes(ctx -> showMode(ctx.getSource(), null));
        var targets = Commands.argument("targets", EntityArgument.players())
                .executes(ctx -> showMode(ctx.getSource(), EntityArgument.getPlayers(ctx, "targets")));
        for (HwMode each : HwMode.values()) {
            targets.then(Commands.literal(each.id()).executes(ctx -> setMode(ctx.getSource(), EntityArgument.getPlayers(ctx, "targets"), each)));
        }
        targets.then(Commands.literal("reset").executes(ctx -> resetMode(ctx.getSource(), EntityArgument.getPlayers(ctx, "targets"))));
        return mode.then(targets);
    }

    private static String modeName(HwMode mode) {
        return mode == HwMode.STANDARD ? "Standard" : "Progression";
    }

    private static String modeText(ServerPlayer player, @Nullable HwMode picked) {
        if (HwModes.progressionForced(player.server)) {
            return " plays Progression, forced by the forceProgressionMode gamerule ("
                    + (picked == null ? "they haven't picked a mode" : "their own pick is " + modeName(picked)) + ").";
        }
        if (picked == null) return " hasn't picked an H&W mode yet, so they play Standard.";
        return " plays " + modeName(picked) + (picked == HwMode.PROGRESSION && !HwModes.PROGRESSION_BUILT
                ? " (it plays as Standard until Progression is out)." : ".");
    }

    private static int showMode(CommandSourceStack source, Collection<ServerPlayer> targets) throws CommandSyntaxException {
        if (targets == null) targets = List.of(source.getPlayerOrException());
        for (ServerPlayer player : targets) {
            String text = player.getGameProfile().getName() + modeText(player, HwModes.chosen(player));
            source.sendSuccess(() -> Component.literal(text), false);
        }
        return targets.size();
    }

    private static int setMode(CommandSourceStack source, Collection<ServerPlayer> targets, HwMode mode) {
        for (ServerPlayer player : targets) {
            HwModes.set(player, mode);
            player.sendSystemMessage(HwModes.withForcedNote(player, HwModes.chosenMessage(mode)).withStyle(ChatFormatting.GRAY));
        }
        String who = targets.size() == 1 ? targets.iterator().next().getGameProfile().getName() : targets.size() + " players";
        String note = HwModes.progressionForced(source.getServer())
                ? " forceProgressionMode is on, so everyone plays Progression until it's turned off. This pick comes back then." : "";
        source.sendSuccess(() -> Component.literal(who + " now " + (targets.size() == 1 ? "plays " : "play ") + modeName(mode) + "." + note), true);
        return targets.size();
    }

    private static int resetMode(CommandSourceStack source, Collection<ServerPlayer> targets) {
        for (ServerPlayer player : targets) HwModes.reset(player);
        String who = targets.size() == 1 ? targets.iterator().next().getGameProfile().getName() : targets.size() + " players";
        String cleared = who + (targets.size() == 1 ? " has" : " have") + " no H&W mode now.";
        String text;
        if (HwModes.progressionForced(source.getServer())) {
            text = cleared + " forceProgressionMode is on, so they play Progression"
                    + (HwModes.modeScreenShown() ? " and are asked to pick once it's off." : ", and Standard once it's off (the mode screen is off).");
        } else if (HwModes.modeScreenShown()) {
            text = who + (targets.size() == 1 ? " is" : " are") + " asked to pick an H&W mode again.";
        } else {
            text = cleared + " The mode screen is off, so they play Standard.";
        }
        source.sendSuccess(() -> Component.literal(text), true);
        return targets.size();
    }

    private static CompletableFuture<Suggestions> suggestBeasts(CommandContext<CommandSourceStack> ctx, SuggestionsBuilder builder) {
        List<String> names = new ArrayList<>(Progression.required());
        names.add(ALL);
        return SharedSuggestionProvider.suggest(names, builder);
    }

    private static int show(CommandSourceStack source, Collection<ServerPlayer> targets) {
        for (ServerPlayer player : targets) {
            Progression.Progress progress = Progression.progress(player);
            List<String> required = Progression.required();
            List<String> beaten = required.stream().filter(progress::beat).toList();
            List<String> left = required.stream().filter(beast -> !progress.beat(beast)).toList();
            String mode;
            if (HwModes.progressionForced(player.server)) {
                mode = "plays Progression (forced by the forceProgressionMode gamerule)";
            } else if (HwModes.playsProgression(player)) {
                mode = "plays Progression";
            } else {
                mode = "doesn't play Progression (" + (HwModes.chosen(player) == null ? "hasn't picked" : HwModes.of(player).id()) + "), so none of this applies yet";
            }
            String white = progress.necrozma() ? "the game's odds, no pity"
                    : left.isEmpty() ? "always the Ultra Megalopolis" : "Ultra Beast worlds only, beaten ones less often";
            String text = player.getGameProfile().getName() + " " + mode + ".\n"
                    + "  Ultra Beasts beaten: " + beaten.size() + " of " + required.size() + (beaten.isEmpty() ? "" : " (" + String.join(", ", beaten) + ")") + "\n"
                    + "  Still to beat: " + (left.isEmpty() ? "none" : String.join(", ", left)) + "\n"
                    + "  Post-game Ultra Beasts (after Necrozma): " + String.join(", ", Progression.postGame()) + "\n"
                    + "  Necrozma: " + (progress.necrozma() ? "beaten (legendaries and Ultra Beasts can be caught)" : "not beaten") + "\n"
                    + "  White wormholes: " + white + "\n"
                    + "  Hoopa: " + (progress.hoopa() ? "beaten (Hyperspace legendaries come and can be caught)" : "not beaten (no Hyperspace legendaries)") + "\n"
                    + "  Latest ride counts for them: " + Progression.tripCounts(player);
            source.sendSuccess(() -> Component.literal(text), false);
        }
        return targets.size();
    }

    private static int mark(CommandContext<CommandSourceStack> ctx, boolean beaten) throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        Collection<ServerPlayer> targets = EntityArgument.getPlayers(ctx, "targets");
        String name = StringArgumentType.getString(ctx, "ultraBeast");
        List<String> beasts;
        if (name.equalsIgnoreCase(ALL)) {
            beasts = Progression.required();
        } else {
            String beast = Progression.beastId(name);
            if (!Progression.required().contains(beast)) {
                source.sendFailure(Component.literal("Unknown Ultra Beast: " + name + ". It must be one of " + String.join(", ", Progression.required()) + "."));
                return 0;
            }
            beasts = List.of(beast);
        }
        for (ServerPlayer player : targets) {
            Progression.Progress progress = Progression.progress(player);
            for (String beast : beasts) progress = beaten ? progress.with(beast) : progress.without(beast);
            Progression.save(player, progress);
        }
        String what = beasts.size() == 1 ? beasts.getFirst() : "every Ultra Beast";
        source.sendSuccess(() -> Component.literal("Marked " + what + " as " + (beaten ? "beaten" : "not beaten") + " for " + who(targets) + "."), true);
        return targets.size();
    }

    private static int necrozma(CommandSourceStack source, Collection<ServerPlayer> targets, boolean beaten) {
        for (ServerPlayer player : targets) Progression.save(player, Progression.progress(player).withNecrozma(beaten));
        source.sendSuccess(() -> Component.literal("Marked Necrozma as " + (beaten ? "beaten" : "not beaten") + " in Progression for " + who(targets) + "."), true);
        return targets.size();
    }

    private static int hoopa(CommandSourceStack source, Collection<ServerPlayer> targets, boolean beaten) {
        for (ServerPlayer player : targets) Progression.save(player, Progression.progress(player).withHoopa(beaten));
        source.sendSuccess(() -> Component.literal("Marked Hoopa as " + (beaten ? "beaten" : "not beaten") + " in Progression for " + who(targets) + "."), true);
        return targets.size();
    }

    private static int reset(CommandSourceStack source, Collection<ServerPlayer> targets) {
        for (ServerPlayer player : targets) Progression.reset(player);
        source.sendSuccess(() -> Component.literal("Reset the Progression progress of " + who(targets) + "."), true);
        return targets.size();
    }

    private static String who(Collection<ServerPlayer> targets) {
        return targets.size() == 1 ? targets.iterator().next().getGameProfile().getName() : targets.size() + " players";
    }
}
