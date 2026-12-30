package dev.hyperspacewormholes.wormholes.ride;

import dev.hyperspacewormholes.wormholes.Wormholes;
import java.util.*;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

public final class UltraWarpRules {
    private static final ResourceLocation HYPERSPACE = ResourceLocation.fromNamespaceAndPath("hyperspace_wormholes", "hyperspace");
    // By identity because the client and server copies share an id but aren't the same entity
    private static final Set<Entity> HELD = Collections.synchronizedSet(Collections.newSetFromMap(new IdentityHashMap<>()));

    public interface FloatingCheck {
        void hyperspace_wormholes$notFloating();
    }

    public static void resetFloatingCheck(ServerPlayer player) {
        if (player.connection instanceof FloatingCheck check) check.hyperspace_wormholes$notFloating();
    }

    public static boolean inWarp(Entity entity) {
        return entity.level().dimension() == Wormholes.ULTRA_WARP;
    }

    public static boolean inHyperspace(Entity entity) {
        return entity.level().dimension().location().equals(HYPERSPACE);
    }

    public static boolean isUnderwater(Level level) {
        return level.dimension() == Wormholes.ULTRA_DEEP_SEA;
    }

    public static boolean isUnderwater(Entity entity) {
        return isUnderwater(entity.level());
    }

    public static void hold(Entity entity) {
        HELD.add(entity);
    }

    public static void release(Entity entity) {
        HELD.remove(entity);
    }

    public static boolean isPinned(Entity entity) {
        return inWarp(entity) || HELD.contains(entity);
    }

    public static boolean isViewLocked(Entity entity) {
        return entity instanceof Player && isPinned(entity);
    }

    public static void sendWormholeFailed(ServerPlayer player, Component name) {
        player.sendSystemMessage(Component.translatable("hyperspace_wormholes.msg.wormhole_failed", name).withStyle(ChatFormatting.RED));
    }
}
