package dev.hyperspacewormholes.wormholes.ride;

import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.world.Zone;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

public final class MegaloKeepOut {
    private static final double RADIUS = 12.5;
    private static final double FLOOR_DEPTH = 11.25;
    private static final double CEILING_DEPTH = 3;
    private static final Map<UUID, UltraZones.SafePos> LAST_OUTSIDE = new HashMap<>();

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> tick(event.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> LAST_OUTSIDE.clear());
    }

    public static boolean isInside(Zone zone, Vec3 pos) {
        BlockPos spot = zone.getNearest(pos.x, pos.z).spot();
        return spot != null && pos.y >= spot.getY() - FLOOR_DEPTH && pos.y <= spot.getY() - CEILING_DEPTH
                && Vec3.atBottomCenterOf(spot).subtract(pos).horizontalDistanceSqr() < RADIUS * RADIUS;
    }

    private static void tick(MinecraftServer server) {
        ServerLevel level = server.getLevel(Wormholes.ULTRA_MEGALOPOLIS);
        if (level == null || level.players().isEmpty()) return;
        Zone zone = UltraZones.getZone(level);
        for (ServerPlayer player : level.players()) {
            Entity body = player.getRootVehicle();
            if (player.isSpectator() || player.isCreative()) {
                LAST_OUTSIDE.remove(player.getUUID());
                continue;
            }
            if (NecrozmaFight.isInCutscene(player)) continue;
            if (isInside(zone, body.position()) || isInside(zone, player.position())) {
                UltraZones.putBack(level, player, body, zone, LAST_OUTSIDE.get(player.getUUID()));
            } else {
                LAST_OUTSIDE.put(player.getUUID(), new UltraZones.SafePos(level.dimension(), body.position()));
            }
        }
    }
}
