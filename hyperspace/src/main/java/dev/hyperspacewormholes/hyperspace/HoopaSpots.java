package dev.hyperspacewormholes.hyperspace;

import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

// forward is from Hoopa to the portal everyone came in through
final class HoopaSpots {
    private static final double HOOPA_DISTANCE = 14;

    final ServerLevel level;
    final Vec3 hoopaPos;
    final Vec3 arrivalPos;
    final Vec3 forward;
    final float yaw;
    private final Vec3 sideways;

    HoopaSpots(ServerLevel level, int island) {
        this.level = level;
        Vec3 centre = Vec3.atBottomCenterOf(Zones.getMiddle(island));
        Zones.Zone zone = Zones.get(island);
        arrivalPos = new Vec3(zone.x, centre.y, zone.z);
        forward = arrivalPos.subtract(centre).normalize();
        sideways = new Vec3(-forward.z, 0, forward.x);
        hoopaPos = centre.subtract(forward.scale(HOOPA_DISTANCE));
        yaw = HoopaFeed.getYawTo(hoopaPos, arrivalPos);
    }

    Vec3 findGroundPos(double distance, double side, double up) {
        Vec3 pos = hoopaPos.add(forward.scale(distance)).add(sideways.scale(side));
        return findGround(level, pos.add(0, up, 0), pos);
    }

    static Vec3 findGround(ServerLevel level, Vec3 pos, Vec3 fallback) {
        BlockPos.MutableBlockPos block = new BlockPos.MutableBlockPos();
        for (int yOffset = 3; yOffset >= -6; yOffset--) {
            block.set(Mth.floor(pos.x), Mth.floor(pos.y) + yOffset - 1, Mth.floor(pos.z));
            var shape = level.getBlockState(block).getCollisionShape(level, block);
            BlockPos above = block.above();
            if (shape.isEmpty() || !level.getBlockState(above).getCollisionShape(level, above).isEmpty()) continue;
            return new Vec3(pos.x, block.getY() + shape.max(Direction.Axis.Y), pos.z);
        }
        return fallback;
    }

    void playSound(Vec3 pos, SoundEvent sound, float volume, float pitch) {
        level.playSound(null, pos.x, pos.y, pos.z, sound, SoundSource.HOSTILE, volume, pitch);
    }
}
