package dev.hyperspacewormholes.wormholes;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.*;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.hyperspacewormholes.wormholes.entity.WormholeEntity;
import dev.hyperspacewormholes.wormholes.ride.*;
import java.util.*;
import net.minecraft.commands.*;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public final class WormholeCommand {
    private static final int SPAWN_DISTANCE = 12;

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("wormhole")
                .then(createCreateNode())
                .then(createAdminNode("clearCooldown").executes(WormholeCommand::clearCooldown))
                .then(createPityNode())
                .then(createBossClearedNode())
                .then(Commands.literal("unstuck").executes(WormholeCommand::unstick)));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> createCreateNode() {
        return createAdminNode("create").executes(ctx -> createWormhole(ctx, null))
                .then(Commands.argument("destination", new WormholeOrder.Argument())
                        .executes(ctx -> createWormhole(ctx, ctx.getArgument("destination", WormholeOrder.class))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> createPityNode() {
        return createAdminNode("pity").executes(ctx -> succeed(ctx, getPity(ctx), "pity", getPity(ctx)))
                .then(Commands.literal("set").executes(ctx -> fail(ctx, "pity_needed"))
                        .then(Commands.argument("amount", IntegerArgumentType.integer()).executes(WormholeCommand::setPity)))
                .then(Commands.literal("clear").executes(WormholeCommand::clearPity));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> createBossClearedNode() {
        return createAdminNode("bossCleared").then(Commands.argument("cleared", BoolArgumentType.bool())
                .executes(ctx -> setBossCleared(ctx, List.of(ctx.getSource().getPlayerOrException())))
                .then(Commands.argument("targets", EntityArgument.players())
                        .executes(ctx -> setBossCleared(ctx, EntityArgument.getPlayers(ctx, "targets")))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> createAdminNode(String name) {
        return Commands.literal(name).requires(source -> source.hasPermission(2));
    }

    private static int fail(CommandContext<CommandSourceStack> ctx, String key, Object... args) {
        ctx.getSource().sendFailure(Component.translatable("hyperspace_wormholes.msg." + key, args));
        return 0;
    }

    private static int succeed(CommandContext<CommandSourceStack> ctx, int result, String key, Object... args) {
        ctx.getSource().sendSuccess(() -> Component.translatable("hyperspace_wormholes.msg." + key, args), false);
        return result;
    }

    private static int createWormhole(CommandContext<CommandSourceStack> ctx, @Nullable WormholeOrder order) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        ServerLevel level = player.serverLevel();
        ServerLevel destination = order == null ? null : player.server.getLevel(order.world());
        if (order != null && destination == null) return fail(ctx, "unknown_destination", order.destination());
        if (order != null && order.pokemon() != null && !WormholePokemon.isImplemented(order.pokemon())) {
            return fail(ctx, "unknown_species", order.pokemon());
        }

        Vec3 lookDir = player.getLookAngle().multiply(1, 0, 1);
        Vec3 direction = lookDir.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : lookDir.normalize();
        Vec3 pos = player.position().add(direction.scale(SPAWN_DISTANCE)).add(0, 1, 0);
        WormholeEntity wormhole = Wormholes.WORMHOLE.create(level);
        wormhole.setRings(order == null ? 0 : order.rings());
        wormhole.setKind(order == null ? WormholeType.BLUE : WormholeDestinations.getKind(order.world()));
        wormhole.moveTo(pos.x, pos.y, pos.z, player.getYRot() + 180f, 0f);
        wormhole.setMadeByCommand(order);
        level.addFreshEntity(wormhole);

        RunCooldown.clear(player);
        if (order != null) succeed(ctx, 1, order.ride() ? "ride_created" : "override_created", UltraWarpRide.getDimensionName(destination));
        WormholeSounds.playOpen(level, pos, 0.6f, 1.7f);
        return 1;
    }

    private static int clearCooldown(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        RunCooldown.clear(ctx.getSource().getPlayerOrException());
        return succeed(ctx, 1, "cooldowns_cleared");
    }

    private static int unstick(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        boolean wasStuck = UltraWarpRide.unstick(ctx.getSource().getPlayerOrException());
        return wasStuck ? succeed(ctx, 1, "unstuck") : fail(ctx, "not_riding");
    }

    private static int getPity(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        return ctx.getSource().getPlayerOrException().getAttachedOrElse(Wormholes.WHITE_WITHOUT_NECROZMA, 0);
    }

    private static int setPity(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        int amount = IntegerArgumentType.getInteger(ctx, "amount");
        int max = GameplayConfig.get().necrozmaPity;
        if (amount < 0) return fail(ctx, "pity_negative");
        if (amount > max) return fail(ctx, "pity_high", max);
        player.setAttached(Wormholes.WHITE_WITHOUT_NECROZMA, amount);
        return succeed(ctx, amount, "pity_set", amount);
    }

    private static int clearPity(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        if (getPity(ctx) == 0) return fail(ctx, "pity_none");
        ctx.getSource().getPlayerOrException().setAttached(Wormholes.WHITE_WITHOUT_NECROZMA, 0);
        return succeed(ctx, 1, "pity_cleared");
    }

    private static int setBossCleared(CommandContext<CommandSourceStack> ctx, Collection<ServerPlayer> players) {
        boolean cleared = BoolArgumentType.getBool(ctx, "cleared");
        for (ServerPlayer player : players) player.setAttached(Wormholes.NECROZMA_BEATEN, cleared);
        String names = players.size() == 1 ? players.iterator().next().getScoreboardName() : players.size() + " players";
        ctx.getSource().sendSuccess(() -> Component.translatable("hyperspace_wormholes.msg.boss_cleared", "" + cleared, names), true);
        return players.size();
    }
}
