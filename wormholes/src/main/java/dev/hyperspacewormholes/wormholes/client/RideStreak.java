package dev.hyperspacewormholes.wormholes.client;

import dev.hyperspacewormholes.wormholes.ride.WarpTunnel;
import net.minecraft.util.*;

public final class RideStreak {
    private static final float SPAWN_Z = 420f;
    private static final float GONE_Z = -60f;

    public float angle;
    public float radius;
    public float z;
    public float prevZ;
    public float length;
    public float width;
    public float speedFactor;
    public float brightness;

    static RideStreak createAnywhere(RandomSource random) {
        RideStreak streak = new RideStreak();
        streak.respawn(random);
        streak.z = -40 + random.nextFloat() * (SPAWN_Z + 40);
        streak.prevZ = streak.z;
        return streak;
    }

    void move(float rideSpeed, RandomSource random) {
        prevZ = z;
        z -= rideSpeed * speedFactor;
        if (z < GONE_Z) respawn(random);
    }

    private void respawn(RandomSource random) {
        angle = random.nextFloat() * Mth.TWO_PI;
        if (random.nextFloat() < 0.75f) radius = WarpTunnel.TUNNEL_RADIUS * (0.7f + random.nextFloat() * 0.25f);
        else radius = WarpTunnel.TUNNEL_RADIUS * random.nextFloat() * 0.65f;
        z = SPAWN_Z + random.nextFloat() * 40;
        prevZ = z;
        length = 6 + random.nextFloat() * 18;
        width = 0.15f + random.nextFloat() * 0.35f;
        speedFactor = 1.1f + random.nextFloat() * 1.4f;
        brightness = 0.35f + random.nextFloat() * 0.65f;
    }
}
