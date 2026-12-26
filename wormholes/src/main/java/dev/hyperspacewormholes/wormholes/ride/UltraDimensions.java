package dev.hyperspacewormholes.wormholes.ride;

import dev.hyperspacewormholes.wormholes.Wormholes;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

/** Wipes the Ultra dimensions on every world load, and sends home anyone who logged out in one. */
public final class UltraDimensions {
    private static final String WAYSTONES = "waystones";
    private static final int SEND_OUT_DELAY = 10;
    private static final Map<UUID, Integer> JOINED = new HashMap<>();

    private UltraDimensions() {}

    public static void register() {
        ServerLifecycleEvents.SERVER_STARTING.register(UltraDimensions::wipe);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            if (isUltra(handler.getPlayer().level())) JOINED.put(handler.getPlayer().getUUID(), SEND_OUT_DELAY);
        });
        ServerTickEvents.END_SERVER_TICK.register(UltraDimensions::tick);
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (blocked(player, level, player.getItemInHand(hand))) return InteractionResult.FAIL;
            Block block = level.getBlockState(hit.getBlockPos()).getBlock();
            if (!BuiltInRegistries.BLOCK.getKey(block).getNamespace().equals(WAYSTONES) || !isUltra(level)) {
                return InteractionResult.PASS;
            }
            tellNoWaystones(player, level);
            return InteractionResult.FAIL;
        });
        UseItemCallback.EVENT.register((player, level, hand) -> {
            ItemStack stack = player.getItemInHand(hand);
            return blocked(player, level, stack) ? InteractionResultHolder.fail(stack) : InteractionResultHolder.pass(stack);
        });
    }

    public static boolean isUltra(Level level) {
        return isOurs(level) || UltraWorlds.has(level.dimension());
    }

    public static boolean isOurs(Level level) {
        return level.dimension().location().getNamespace().equals(Wormholes.MOD_ID);
    }

    private static boolean blocked(Player player, Level level, ItemStack stack) {
        boolean teleports = stack.is(Items.ENDER_PEARL) || stack.is(Items.CHORUS_FRUIT);
        if (teleports && UltraWorlds.walled(level) && !player.isCreative()) return true;
        if (stack.isEmpty() || !isUltra(level)) return false;
        if (!BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace().equals(WAYSTONES)) return false;
        tellNoWaystones(player, level);
        return true;
    }

    private static void tellNoWaystones(Player player, Level level) {
        if (player instanceof ServerPlayer serverPlayer && level instanceof ServerLevel serverLevel) {
            serverPlayer.sendSystemMessage(Component.literal("A disturbance prevents you from using waystones inside ")
                    .append(UltraWarpRide.dimensionName(serverLevel)).append(".").withStyle(ChatFormatting.RED));
        }
    }

    private static void wipe(MinecraftServer server) {
        Path folder = server.getWorldPath(LevelResource.ROOT).resolve("dimensions").resolve(Wormholes.MOD_ID);
        if (!Files.isDirectory(folder)) return;
        try (Stream<Path> files = Files.walk(folder)) {
            for (Path file : files.sorted(Comparator.reverseOrder()).toList()) Files.delete(file);
        } catch (IOException e) {
            Wormholes.LOGGER.error("Couldn't wipe the Ultra dimensions at {}", folder, e);
        }
    }

    private static void tick(MinecraftServer server) {
        for (Iterator<Map.Entry<UUID, Integer>> it = JOINED.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Integer> entry = it.next();
            if (entry.getValue() > 0) {
                entry.setValue(entry.getValue() - 1);
                continue;
            }
            it.remove();
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            if (player != null && player.isAlive()) sendOut(player);
        }
    }

    private static void sendOut(ServerPlayer player) {
        if (!isUltra(player.level())) return;
        HomePoint home = player.getAttached(Wormholes.RETURN_POINT);
        player.removeAttached(Wormholes.RETURN_POINT);
        ServerLevel level = home == null ? null : player.server.getLevel(home.dimension());
        if (level == null) {
            home = HomePoint.worldSpawn(player.server);
            level = player.server.overworld();
        }
        Vec3 at = PassengerLandings.around(level, home.pos(), home.yRot(), 1, List.of(player), null, false).getFirst();
        player.teleportTo(level, at.x, at.y, at.z, home.yRot(), 0f);
    }
}
