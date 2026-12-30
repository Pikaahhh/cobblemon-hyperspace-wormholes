package dev.hyperspacewormholes.wormholes.ride;

import dev.hyperspacewormholes.hyperspace.*;
import dev.hyperspacewormholes.wormholes.Wormholes;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Stream;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.*;
import net.neoforged.neoforge.event.server.*;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

public final class UltraDimensions {
    private static final int SEND_OUT_DELAY = 10;
    private static final Map<UUID, Integer> JOIN_TIMERS = new HashMap<>();

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ServerAboutToStartEvent event) -> wipeDimensions(event.getServer()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent event) -> {
            if (isUltra(event.getEntity().level())) JOIN_TIMERS.put(event.getEntity().getUUID(), SEND_OUT_DELAY);
        });
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> tick(event.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> JOIN_TIMERS.clear());
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.RightClickBlock event) -> {
            Player player = event.getEntity();
            Level level = event.getLevel();
            ResourceLocation block = BuiltInRegistries.BLOCK.getKey(level.getBlockState(event.getPos()).getBlock());
            if (!isBlockedItem(player, level, event.getItemStack()) && !isBlockedWaystone(player, level, block)) return;
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
        });
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.RightClickItem event) -> {
            if (!isBlockedItem(event.getEntity(), event.getLevel(), event.getItemStack())) return;
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
        });
    }

    public static boolean isUltra(Level level) {
        return isOurs(level) || UltraWorlds.has(level.dimension());
    }

    public static boolean isOurs(Level level) {
        return level.dimension().location().getNamespace().equals(Wormholes.MOD_ID);
    }

    private static boolean isBlockedItem(Player player, Level level, ItemStack stack) {
        boolean teleports = stack.is(Items.ENDER_PEARL) || stack.is(Items.CHORUS_FRUIT);
        if (teleports && UltraWorlds.hasWalls(level) && !player.isCreative()) return true;
        return isBlockedWaystone(player, level, BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }

    private static boolean isBlockedWaystone(Player player, Level level, ResourceLocation id) {
        if (!id.getNamespace().equals("waystones") || !isUltra(level)) return false;
        if (level instanceof ServerLevel server) {
            player.sendSystemMessage(Component.literal("A disturbance prevents you from using waystones inside ")
                    .append(UltraWarpRide.getDimensionName(server)).append(".").withStyle(ChatFormatting.RED));
        }
        return true;
    }

    // Everything in our dimensions generates the same again. Nobody can build there in survival and the way home is saved
    // with the player, so this only loses what's been left lying around
    private static void wipeDimensions(MinecraftServer server) {
        Path folder = server.getWorldPath(LevelResource.ROOT).resolve("dimensions").resolve(Wormholes.MOD_ID);
        if (!Files.isDirectory(folder)) return;
        try (Stream<Path> files = Files.walk(folder)) {
            for (Path file : files.sorted(Comparator.reverseOrder()).toList()) Files.delete(file);
        } catch (IOException e) {
            Wormholes.LOGGER.error("Couldn't wipe the Ultra dimensions at {}", folder, e);
        }
    }

    private static void tick(MinecraftServer server) {
        JOIN_TIMERS.entrySet().removeIf(joined -> {
            if (joined.getValue() > 0) {
                joined.setValue(joined.getValue() - 1);
                return false;
            }
            ServerPlayer player = server.getPlayerList().getPlayer(joined.getKey());
            if (player != null && player.isAlive() && isUltra(player.level())) sendOut(player);
            return true;
        });
    }

    private static void sendOut(ServerPlayer player) {
        if (Hyperspace.inHyperspace(player) && WorldData.trip(player) != WorldData.Trip.NONE) {
            Trips.leave(player, true);
            return;
        }
        HomePoint home = HomePoint.orWorldSpawn(player.server, player.removeData(Wormholes.RETURN_POINT));
        ServerLevel level = player.server.getLevel(home.dimension());
        Vec3 pos = PassengerLandings.findLandings(level, home.pos(), home.yRot(), 1, List.of(player), null, false).getFirst();
        player.teleportTo(level, pos.x, pos.y, pos.z, home.yRot(), 0f);
    }
}
