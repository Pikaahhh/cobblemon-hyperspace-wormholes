package dev.hyperspacewormholes.hyperspace;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.*;

public class IslandEdgeBlock {
    private static final double VOID_DEPTH = 64;
    private static final double MARGIN = 0.5;
    private static final double RESET_DISTANCE = 1.0;
    private static final Vec3 NOWHERE = new Vec3(0, Double.MAX_VALUE, 0);

    private static Vec3 bumpPos = NOWHERE;

    public static Vec3 keepOnIsland(Player player, Vec3 move) {
        if (player.getAbilities().flying || player.isFallFlying()) return move;
        return keepOnIsland(player, player, move);
    }

    public static Vec3 keepOnIsland(Entity mover, Player player, Vec3 move) {
        if (!mover.level().dimension().equals(Hyperspace.HYPERSPACE) || player.isSpectator()) return move;
        AABB box = mover.getBoundingBox();
        double x = move.x, z = move.z;
        int corners = 0;
        if (x != 0 || z != 0) corners = countSupportedCorners(mover, box);
        if (x != 0 && losesSupport(mover, box.move(x, 0, 0), corners)) x = 0;
        if (z != 0 && losesSupport(mover, box.move(x, 0, z), corners)) z = 0;
        boolean stopped = x != move.x || z != move.z;
        if (player.level().isClientSide()) updateBump(player, stopped);
        return stopped ? new Vec3(x, move.y, z) : move;
    }

    private static void updateBump(Player player, boolean stopped) {
        if (stopped) {
            if (bumpPos == NOWHERE) player.playSound(ModSounds.WALL_BUMP, 0.8f, 1f);
            bumpPos = player.position();
        } else if (bumpPos.distanceToSqr(player.getX(), bumpPos.y, player.getZ()) > RESET_DISTANCE * RESET_DISTANCE) {
            bumpPos = NOWHERE;
        }
    }

    private static boolean losesSupport(Entity mover, AABB box, int corners) {
        int cornersAfter = countSupportedCorners(mover, box);
        return cornersAfter < 4 && cornersAfter < corners;
    }

    private static int countSupportedCorners(Entity mover, AABB box) {
        int corners = 0;
        for (double x : new double[]{box.minX - MARGIN, box.maxX + MARGIN}) {
            for (double z : new double[]{box.minZ - MARGIN, box.maxZ + MARGIN}) {
                AABB below = new AABB(x - 1.0E-3, box.minY - VOID_DEPTH, z - 1.0E-3, x + 1.0E-3, box.minY - 1.0E-3, z + 1.0E-3);
                if (!mover.level().noCollision(mover, below)) corners++;
            }
        }
        return corners;
    }
}
