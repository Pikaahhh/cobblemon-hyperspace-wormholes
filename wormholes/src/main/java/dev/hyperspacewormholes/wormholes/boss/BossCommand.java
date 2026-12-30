package dev.hyperspacewormholes.wormholes.boss;

import com.cobblemon.mod.common.api.moves.*;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.*;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.*;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.network.BossCameraCopyPayload;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.*;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public final class BossCommand {
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("boss")
                .requires(source -> source.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("spawn").executes(ctx -> fail(ctx, "A boss name is required."))
                        .then(Commands.argument("bossName", StringArgumentType.greedyString())
                                .suggests(BossCommand::suggestBosses).executes(BossCommand::spawnBoss)))
                .then(Commands.literal("despawn").executes(ctx -> fail(ctx, "A boss is required."))
                        .then(Commands.argument("bossUUID", EntityArgument.entities()).executes(BossCommand::despawn)))
                .then(Commands.literal("setHP").executes(ctx -> fail(ctx, "A boss is required."))
                        .then(Commands.argument("selector", EntityArgument.entities())
                                .executes(ctx -> fail(ctx, "A percentage is required."))
                                .then(Commands.argument("percentage", DoubleArgumentType.doubleArg()).executes(BossCommand::setHp))))
                .then(Commands.literal("camera").executes(BossCommand::copyCamera)));
    }

    private static int fail(CommandContext<CommandSourceStack> ctx, String message) {
        ctx.getSource().sendFailure(Component.literal(message));
        return 0;
    }

    private static int succeed(CommandContext<CommandSourceStack> ctx, String message, int result) {
        ctx.getSource().sendSuccess(() -> Component.literal(message), true);
        return result;
    }

    private static CompletableFuture<Suggestions> suggestBosses(CommandContext<CommandSourceStack> ctx, SuggestionsBuilder builder) {
        return SharedSuggestionProvider.suggest(BossDefs.getIds().stream()
                .map(id -> id.getNamespace().equals(Wormholes.MOD_ID) ? id.getPath() : id.toString()), builder);
    }

    private static int spawnBoss(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();
        if (player == null) return fail(ctx, "This command can only be run by a player.");
        BossDef def = BossDefs.find(StringArgumentType.getString(ctx, "bossName").trim().toLowerCase(Locale.ROOT));
        if (def == null) return fail(ctx, "Could not find a boss that fit that title.");
        Vec3 ahead = player.position().add(Vec3.directionFromRotation(0, player.getYRot()).scale(4));
        PokemonEntity entity = Bosses.spawn(player.serverLevel(), def, ahead, player.getYRot() + 180f);
        if (entity == null) return fail(ctx, "That boss could not be spawned.");
        return succeed(ctx, "Spawned boss " + Bosses.get(entity).describe(), 1);
    }

    private static @Nullable Boss getSelectedBoss(CommandContext<CommandSourceStack> ctx, String name) throws CommandSyntaxException {
        Collection<? extends Entity> entities = EntityArgument.getOptionalEntities(ctx, name);
        if (entities.size() != 1) {
            fail(ctx, entities.isEmpty() ? "Could not find that entity." : "Only one entity can be selected at a time.");
            return null;
        }
        Boss boss = Bosses.get(entities.iterator().next());
        if (boss == null) fail(ctx, "That entity is not a boss.");
        return boss;
    }

    private static int setHp(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        double percentage = DoubleArgumentType.getDouble(ctx, "percentage");
        if (percentage < 0) return fail(ctx, "Cannot set HP to a negative percentage.");
        if (percentage > 100) return fail(ctx, "Cannot set HP above 100 percent.");
        Boss boss = getSelectedBoss(ctx, "selector");
        if (boss == null) return 0;
        boss.setHpFraction(percentage / 100.0);
        return succeed(ctx, "Set the boss's HP to " + percentage + "%.", 1);
    }

    private static int despawn(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Boss boss = getSelectedBoss(ctx, "bossUUID");
        if (boss == null) return 0;
        boss.entity.discard();
        return succeed(ctx, "Despawned the boss.", 1);
    }

    private static int copyCamera(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        Boss boss = findNearestBoss(ctx, player.position(), 128);
        if (boss == null) return fail(ctx, "Could not find a boss nearby.");

        Vec3 bossPos = boss.entity.position();
        Vec3 front = Vec3.ZERO;
        for (ServerPlayer trainer : boss.getPlayers()) front = front.add(trainer.position().subtract(bossPos));
        if (front.horizontalDistanceSqr() < 1e-4) front = Vec3.directionFromRotation(0, boss.entity.getYRot());
        else front = new Vec3(front.x, 0, front.z).normalize();

        Vec3 eyePos = player.getEyePosition();
        double lookDistance = Math.max(1, eyePos.subtract(bossPos).horizontalDistance());
        Vec3 lookPos = eyePos.add(player.getLookAngle().scale(lookDistance));
        String position = formatOffset(bossPos, front, eyePos);
        String look = formatOffset(bossPos, front, lookPos);
        String json = "\"camera\": {\"position\": [" + position + "], \"look\": [" + look + "], \"fov\": " + Math.round(BossCamera.FOV) + "}";
        ServerPlayNetworking.send(player, new BossCameraCopyPayload(json));
        ctx.getSource().sendSuccess(() -> Component.literal("Copied camera location to clipboard. (" + position + ")"), false);
        return 1;
    }

    private static String formatOffset(Vec3 bossPos, Vec3 front, Vec3 point) {
        Vec3 offset = point.subtract(bossPos);
        double side = offset.x * front.z - offset.z * front.x;
        double ahead = offset.x * front.x + offset.z * front.z;
        return round(side) + ", " + round(offset.y) + ", " + round(ahead);
    }

    private static double round(double value) {
        return Math.round(value * 100) / 100.0;
    }

    private static @Nullable Boss findNearestBoss(CommandContext<CommandSourceStack> ctx, Vec3 pos, double range) {
        return Bosses.getAll().stream().filter(boss -> boss.level == ctx.getSource().getLevel())
                .filter(boss -> boss.entity.position().closerThan(pos, range))
                .min(Comparator.comparingDouble(boss -> boss.entity.position().distanceToSqr(pos))).orElse(null);
    }
}
