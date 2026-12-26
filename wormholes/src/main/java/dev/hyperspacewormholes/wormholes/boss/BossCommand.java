package dev.hyperspacewormholes.wormholes.boss;

import com.cobblemon.mod.common.Cobblemon;
import com.cobblemon.mod.common.api.moves.MoveTemplate;
import com.cobblemon.mod.common.api.moves.Moves;
import com.cobblemon.mod.common.battles.SuccessfulBattleStart;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.network.BossCameraCopyPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

/** The /boss commands for spawning, changing and removing bosses. */
public final class BossCommand {
    private BossCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("boss")
                .requires(source -> source.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("spawn")
                        .executes(ctx -> fail(ctx, "A boss name is required."))
                        .then(Commands.argument("bossName", StringArgumentType.greedyString())
                                .suggests(BossCommand::suggestBosses)
                                .executes(BossCommand::spawnBoss)))
                .then(Commands.literal("despawn")
                        .executes(ctx -> fail(ctx, "A boss is required."))
                        .then(Commands.argument("bossUUID", EntityArgument.entities()).executes(BossCommand::despawn)))
                .then(Commands.literal("setHP")
                        .executes(ctx -> fail(ctx, "A boss is required."))
                        .then(Commands.argument("selector", EntityArgument.entities())
                                .executes(ctx -> fail(ctx, "A percentage is required."))
                                .then(Commands.argument("percentage", DoubleArgumentType.doubleArg()).executes(BossCommand::setHp))))
                .then(Commands.literal("camera").executes(BossCommand::camera));
        if (Wormholes.TEST_COMMANDS) {
            root.then(Commands.literal("spawnProperties").then(Commands.argument("properties", StringArgumentType.greedyString())
                            .executes(BossCommand::spawn)))
                    .then(Commands.literal("list").executes(BossCommand::list))
                    .then(Commands.literal("remove").executes(ctx -> remove(ctx, false))
                            .then(Commands.literal("all").executes(ctx -> remove(ctx, true))))
                    .then(Commands.literal("join").executes(ctx -> join(ctx, List.of(ctx.getSource().getPlayerOrException())))
                            .then(Commands.argument("players", EntityArgument.players())
                                    .executes(ctx -> join(ctx, EntityArgument.getPlayers(ctx, "players")))))
                    .then(Commands.literal("reload").executes(BossCommand::reload))
                    .then(Commands.literal("defs").executes(BossCommand::defs))
                    .then(Commands.literal("hp").then(Commands.argument("percent", DoubleArgumentType.doubleArg(0, 100))
                            .executes(BossCommand::hp)))
                    .then(Commands.literal("autoplay").then(Commands.argument("on", BoolArgumentType.bool())
                            .executes(ctx -> autoplay(ctx, null))
                            .then(Commands.argument("except", EntityArgument.player())
                                    .executes(ctx -> autoplay(ctx, EntityArgument.getPlayer(ctx, "except"))))))
                    .then(Commands.literal("ohkotest").then(Commands.argument("on", BoolArgumentType.bool())
                            .executes(BossCommand::ohkoTest)))
                    .then(Commands.literal("moves").then(Commands.argument("slot", IntegerArgumentType.integer(1, 6))
                            .then(Commands.argument("moves", StringArgumentType.greedyString()).executes(BossCommand::moves))));
        }
        dispatcher.register(root);
    }

    private static int fail(CommandContext<CommandSourceStack> ctx, String message) {
        ctx.getSource().sendFailure(Component.literal(message));
        return 0;
    }

    private static CompletableFuture<Suggestions> suggestBosses(CommandContext<CommandSourceStack> ctx, SuggestionsBuilder builder) {
        return SharedSuggestionProvider.suggest(BossDefs.ids().stream()
                .map(id -> id.getNamespace().equals(Wormholes.MOD_ID) ? id.getPath() : id.toString()), builder);
    }

    private static int spawnBoss(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();
        if (player == null) return fail(ctx, "This command can only be run by a player.");
        BossDef def = BossDefs.find(StringArgumentType.getString(ctx, "bossName").trim().toLowerCase(Locale.ROOT));
        if (def == null) return fail(ctx, "Could not find a boss that fit that title.");
        return spawned(ctx, Bosses.spawn(player.serverLevel(), def, ahead(player), player.getYRot() + 180f));
    }

    private static @Nullable Entity selected(CommandContext<CommandSourceStack> ctx, String name) throws CommandSyntaxException {
        Collection<? extends Entity> entities = EntityArgument.getOptionalEntities(ctx, name);
        if (entities.size() == 1) return entities.iterator().next();
        fail(ctx, entities.isEmpty() ? "Could not find that entity." : "Only one entity can be selected at a time.");
        return null;
    }

    private static int setHp(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        double percentage = DoubleArgumentType.getDouble(ctx, "percentage");
        if (percentage < 0) return fail(ctx, "Cannot set HP to a negative percentage.");
        if (percentage > 100) return fail(ctx, "Cannot set HP above 100 percent.");
        Entity entity = selected(ctx, "selector");
        if (entity == null) return 0;
        Boss boss = Bosses.of(entity);
        if (boss == null) return fail(ctx, "That entity is not a boss.");
        boss.setHpFraction(percentage / 100.0);
        ctx.getSource().sendSuccess(() -> Component.literal("Set the boss's HP to " + percentage + "%."), true);
        return 1;
    }

    private static int despawn(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Entity entity = selected(ctx, "bossUUID");
        if (entity == null) return 0;
        Boss boss = Bosses.of(entity);
        if (boss == null) return fail(ctx, "That entity is not a boss.");
        boss.entity.discard();
        ctx.getSource().sendSuccess(() -> Component.literal("Despawned the boss."), true);
        return 1;
    }

    private static int spawn(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        List<String> words = new ArrayList<>(Arrays.asList(StringArgumentType.getString(ctx, "properties").trim().split("\\s+")));
        List<Double> numbers = new ArrayList<>();
        while (words.size() > 1 && numbers.size() < 2 && isNumber(words.getLast())) {
            numbers.addFirst(Double.parseDouble(words.removeLast()));
        }
        BossDef def = words.size() == 1 ? BossDefs.find(words.getFirst()) : null;
        String properties = def != null ? null : String.join(" ", words);
        if (def == null) def = BossDef.empty(Wormholes.id("custom"));
        double perTrainer = def.hpPerTrainer > 0 ? def.hpPerTrainer : BossConfig.get().hpPerTrainer;
        if (!numbers.isEmpty()) perTrainer = numbers.getFirst();
        float scale = def.scale > 0 ? def.scale : BossConfig.get().scale;
        if (numbers.size() >= 2) scale = numbers.get(1).floatValue();
        if (perTrainer <= 0 || scale <= 0) {
            return fail(ctx, "The HP multiplier and scale must be above 0.");
        }
        return spawned(ctx, Bosses.spawn(player.serverLevel(), def, properties, ahead(player), player.getYRot() + 180f,
                perTrainer, scale, null));
    }

    private static Vec3 ahead(ServerPlayer player) {
        return player.position().add(Vec3.directionFromRotation(0, player.getYRot()).scale(4));
    }

    private static int spawned(CommandContext<CommandSourceStack> ctx, @Nullable PokemonEntity entity) {
        if (entity == null) return fail(ctx, "That boss could not be spawned.");
        Boss boss = Bosses.of(entity);
        ctx.getSource().sendSuccess(() -> Component.literal("Spawned boss " + (boss != null ? boss.describe() : "")), true);
        return 1;
    }

    private static boolean isNumber(String word) {
        try {
            Double.parseDouble(word);
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private static int list(CommandContext<CommandSourceStack> ctx) {
        List<Boss> bosses = Bosses.all();
        if (bosses.isEmpty()) {
            ctx.getSource().sendSuccess(() -> Component.literal("No bosses."), false);
            return 0;
        }
        for (Boss boss : bosses) ctx.getSource().sendSuccess(() -> Component.literal("Boss " + boss.describe()), false);
        return bosses.size();
    }

    private static int remove(CommandContext<CommandSourceStack> ctx, boolean all) {
        int removed = 0;
        Boss nearest = all ? null : nearest(ctx, ctx.getSource().getPosition(), 64);
        for (Boss boss : Bosses.all()) {
            if (!all && boss != nearest) continue;
            boss.entity.discard();
            removed++;
        }
        int count = removed;
        ctx.getSource().sendSuccess(() -> Component.literal("Removed " + count + " boss" + (count == 1 ? "." : "es.")), true);
        return removed;
    }

    private static int join(CommandContext<CommandSourceStack> ctx, Collection<ServerPlayer> players) {
        int joined = 0;
        for (ServerPlayer player : players) {
            Boss boss = nearest(ctx, player.position(), 128);
            if (boss == null || boss.entity.level() != player.level()) {
                ctx.getSource().sendFailure(Component.literal("No boss near " + player.getName().getString() + "."));
                continue;
            }
            if (boss.join(player, null) instanceof SuccessfulBattleStart) joined++;
        }
        int count = joined;
        ctx.getSource().sendSuccess(() -> Component.literal(count + " joined a boss fight."), false);
        return joined;
    }

    private static int reload(CommandContext<CommandSourceStack> ctx) {
        int count = BossDefs.reload(ctx.getSource().getServer());
        ctx.getSource().sendSuccess(() -> Component.literal("Loaded " + count + " boss definitions."), true);
        return count;
    }

    private static int defs(CommandContext<CommandSourceStack> ctx) {
        List<String> ids = BossDefs.ids().stream().map(Object::toString).toList();
        String text = ids.isEmpty() ? "No boss definitions." : "Boss definitions: " + String.join(", ", ids);
        ctx.getSource().sendSuccess(() -> Component.literal(text), false);
        return ids.size();
    }

    private static int camera(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        Boss boss = nearest(ctx, player.position(), 128);
        if (boss == null) return fail(ctx, "Could not find a boss nearby.");
        Vec3 at = boss.entity.position(), front = Vec3.ZERO;
        for (ServerPlayer trainer : boss.players()) front = front.add(trainer.position().subtract(at));
        if (front.horizontalDistanceSqr() < 1e-4) {
            front = Vec3.directionFromRotation(0, boss.entity.getYRot());
        } else {
            front = new Vec3(front.x, 0, front.z).normalize();
        }
        Vec3 eye = player.getEyePosition();
        Vec3 look = eye.add(player.getLookAngle().scale(Math.max(1, eye.subtract(at).horizontalDistance())));
        String position = coordinates(at, front, eye);
        String json = String.format(Locale.ROOT, "\"camera\": {\"position\": [%s], \"look\": [%s], \"fov\": %.0f}",
                position, coordinates(at, front, look), BossCamera.FOV);
        ServerPlayNetworking.send(player, new BossCameraCopyPayload(json));
        ctx.getSource().sendSuccess(() -> Component.literal("Copied camera location to clipboard. (" + position + ")"), false);
        return 1;
    }

    private static String coordinates(Vec3 boss, Vec3 front, Vec3 point) {
        Vec3 offset = point.subtract(boss);
        return round(offset.x * front.z - offset.z * front.x) + ", " + round(offset.y) + ", " + round(offset.x * front.x + offset.z * front.z);
    }

    private static double round(double value) {
        return Math.round(value * 100) / 100.0;
    }

    private static int hp(CommandContext<CommandSourceStack> ctx) {
        Boss boss = nearest(ctx, ctx.getSource().getPosition(), 128);
        if (boss == null) {
            ctx.getSource().sendFailure(Component.literal("No boss near."));
            return 0;
        }
        boss.setHpFraction(DoubleArgumentType.getDouble(ctx, "percent") / 100.0);
        ctx.getSource().sendSuccess(() -> Component.literal("Boss " + boss.describe()), true);
        return 1;
    }

    private static int autoplay(CommandContext<CommandSourceStack> ctx, @Nullable ServerPlayer except) {
        Boss.autoplay = BoolArgumentType.getBool(ctx, "on");
        Boss.autoplayExcept = except == null ? null : except.getUUID();
        ctx.getSource().sendSuccess(() -> Component.literal("Boss autoplay " + (Boss.autoplay ? "on" : "off")
                + (except != null ? " except for " + except.getName().getString() : "") + "."), true);
        return 1;
    }

    private static int moves(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        int slot = IntegerArgumentType.getInteger(ctx, "slot");
        Pokemon pokemon = Cobblemon.INSTANCE.getStorage().getParty(player).get(slot - 1);
        if (pokemon == null) return fail(ctx, "No Pokemon in slot " + slot + ".");
        List<MoveTemplate> templates = new ArrayList<>();
        for (String name : StringArgumentType.getString(ctx, "moves").split("[ ,]+")) {
            MoveTemplate template = Moves.INSTANCE.getByName(name.toLowerCase(Locale.ROOT));
            if (template == null) return fail(ctx, "Unknown move " + name + ".");
            templates.add(template);
        }
        if (templates.isEmpty() || templates.size() > 4) return fail(ctx, "Give 1 to 4 moves.");
        pokemon.getMoveSet().clear();
        for (int i = 0; i < templates.size(); i++) pokemon.getMoveSet().setMove(i, templates.get(i).create());
        Wormholes.LOGGER.debug("[boss] test moves for {}: {}", pokemon.getSpecies().getName(),
                pokemon.getMoveSet().getMoves().stream().map(m -> m.getName()).toList());
        ctx.getSource().sendSuccess(() -> Component.literal("Set the moves of " + pokemon.getSpecies().getName() + "."), true);
        return 1;
    }

    private static int ohkoTest(CommandContext<CommandSourceStack> ctx) {
        boolean on = BoolArgumentType.getBool(ctx, "on");
        String live = ShowdownPool.ohkoTest(on);
        Wormholes.LOGGER.debug("[boss] ohko test {}: {}", on ? "on" : "off", live);
        String state = on ? "on (still banned, but always hit)" : "off";
        ctx.getSource().sendSuccess(() -> Component.literal("One-hit KO test " + state + ": " + live), true);
        return 1;
    }

    private static @Nullable Boss nearest(CommandContext<CommandSourceStack> ctx, Vec3 from, double range) {
        Boss best = null;
        double bestDistance = range * range;
        for (Boss boss : Bosses.all()) {
            if (boss.level != ctx.getSource().getLevel()) continue;
            double distance = boss.entity.position().distanceToSqr(from);
            if (distance <= bestDistance) {
                best = boss;
                bestDistance = distance;
            }
        }
        return best;
    }
}
