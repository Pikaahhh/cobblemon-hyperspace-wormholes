package dev.hyperspacewormholes.wormholes.ride;

import dev.hyperspacewormholes.wormholes.world.*;
import java.util.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

final class WallPreview {
    private static final int SHOW_TICKS = 200;
    private static final int SHOW_INTERVAL = 20;
    private static final int SHOW_RANGE = 32;
    private static final int SHOW_HEIGHT = 10;
    private static final int MAX_PARTICLES_PER_SIDE = 64;
    private static final Map<UUID, Integer> SHOWING_WALLS = new HashMap<>();

    static void show(ServerPlayer player) {
        SHOWING_WALLS.put(player.getUUID(), SHOW_TICKS);
    }

    static void clear() {
        SHOWING_WALLS.clear();
    }

    static List<Wall> getWalls(Level level) {
        Zone zone = UltraZones.getZone(level);
        if (zone == null || zone.walls() == null) return List.of();
        return zone.walls();
    }

    static void tick(MinecraftServer server) {
        SHOWING_WALLS.replaceAll((id, left) -> left - 1);
        SHOWING_WALLS.forEach((id, left) -> {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player == null || left % SHOW_INTERVAL != 0) return;
            for (Wall wall : getWalls(player.level())) showWall(player, wall);
        });
        SHOWING_WALLS.values().removeIf(left -> left <= 0);
    }

    private static void showWall(ServerPlayer player, Wall wall) {
        Vec3 offset = UltraZones.getZone(player.level()).getWallOffset(player.position());
        int wide = Math.clamp((int) Math.ceil(wall.getWidth()), 1, MAX_PARTICLES_PER_SIDE);
        int high = Math.clamp((int) Math.ceil(wall.getHeight()), 1, MAX_PARTICLES_PER_SIDE);
        for (int i = 0; i <= wide; i++) {
            for (int j = 0; j <= high; j++) {
                Vec3 at = wall.getPoint((double) i / wide, (double) j / high).add(offset);
                boolean inRange = at.distanceToSqr(player.position()) <= SHOW_RANGE * SHOW_RANGE;
                if (!inRange || Math.abs(at.y - player.getY()) > SHOW_HEIGHT) continue;
                player.serverLevel().sendParticles(player, ParticleTypes.END_ROD, true, at.x, at.y, at.z, 1, 0, 0, 0, 0);
            }
        }
    }
}
