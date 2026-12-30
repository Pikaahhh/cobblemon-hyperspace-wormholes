package dev.hyperspacewormholes.hyperspace;

import dev.hyperspacewormholes.wormholes.ride.UltraWarpRules;
import java.util.List;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

final class PortalPull {
    private static final double START = 0.02;
    private static final double RAMP = 0.005;
    private static final double MAX = 0.8;
    private static final double SHAKE_RAMP = 0.06;
    private static final double MAX_SHAKE = 0.6;
    private static final double WALL_LIFT = 0.25;
    private static final double HEIGHT = 1.2;

    private PortalPull() {}

    static void tick(ServerLevel level, Zones.Zone zone, List<ServerPlayer> players, int ticks) {
        Vec3 portalPos = new Vec3(zone.portalX, zone.portalY + HEIGHT, zone.portalZ);
        float seconds = ticks / 20f;
        double strength = Math.min(MAX, START + RAMP * seconds * seconds);
        double shakeStrength = Math.min(MAX_SHAKE, SHAKE_RAMP * seconds);

        for (ServerPlayer player : players) {
            Vec3 direction = portalPos.subtract(player.position());
            if (direction.lengthSqr() < 0.01) continue;
            RandomSource random = player.getRandom();
            Vec3 shake = new Vec3(random.nextDouble() - 0.5, random.nextDouble() - 0.5, random.nextDouble() - 0.5);
            Vec3 velocity = direction.normalize().scale(strength).add(shake.scale(shakeStrength));
            if (player.horizontalCollision) velocity = velocity.add(0, WALL_LIFT, 0);
            player.setDeltaMovement(velocity);
            player.hurtMarked = true;
            player.resetFallDistance();
            UltraWarpRules.resetFloatingCheck(player);
            level.sendParticles(ParticleTypes.REVERSE_PORTAL, player.getX(), player.getY() + 1, player.getZ(),
                    2 + (int) seconds, 0.4, 0.6, 0.4, 0.05);
        }

        if (ticks % 20 != 0) return;
        float volume = Math.min(2f, 0.5f + seconds * 0.1f);
        float pitch = Math.min(1.6f, 0.6f + seconds * 0.06f);
        level.playSound(null, portalPos.x, portalPos.y, portalPos.z, SoundEvents.PORTAL_TRIGGER, SoundSource.AMBIENT,
                volume, pitch);
    }
}
