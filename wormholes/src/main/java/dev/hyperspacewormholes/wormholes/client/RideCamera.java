package dev.hyperspacewormholes.wormholes.client;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.hyperspacewormholes.wormholes.ride.RideLegend;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public final class RideCamera {
    private static final float FOV = 95f;
    private static final float DISTANCE = 11f, FUSED_DISTANCE = 13f, ULTRA_DISTANCE = 20f;
    private static final float PIVOT_HEIGHT = 0.6f;
    private static final float OPENING_HEIGHT = 13.6f;
    // Straight from the games, in their own units
    private static final float GAME_BACK = 1250f, GAME_UP = 430f;
    private static final float GAME_AIM_AHEAD = 1000f, GAME_AIM_UP = 100f;
    private static final float LUNALA_ANCHOR = -40f, SOLGALEO_ANCHOR = -110f;

    public record View(Vec3 eye, float yaw, float pitch) {}

    public static float getBlocksPerGameUnit(Entity body) {
        return OPENING_HEIGHT / (2f * tan(RideOpening.FOV) * GAME_BACK) * (getDistance(body) / DISTANCE);
    }

    private static float tan(float fov) {
        return (float) Math.tan(Math.toRadians(fov / 2));
    }

    public static boolean isFused(@Nullable Entity body) {
        if (!(body instanceof PokemonEntity mount)) return false;
        Set<String> aspects = mount.getPokemon().getAspects();
        return aspects.contains("dusk-fusion") || aspects.contains("dawn-fusion");
    }

    private static float getDistance(@Nullable Entity body) {
        boolean isUltra = body instanceof PokemonEntity mount && ChainedMount.get(mount.getPokemon()) == ChainedMount.ULTRA_NECROZMA;
        if (isUltra) return ULTRA_DISTANCE;
        return isFused(body) ? FUSED_DISTANCE : DISTANCE;
    }

    static float getDistance() {
        return getDistance(Minecraft.getInstance().player.getVehicle());
    }

    static float getHeight(float further) {
        Entity mount = Minecraft.getInstance().player.getVehicle();
        float mountHeight = mount == null ? 0f : mount.getBbHeight();
        float drop = further * (GAME_UP - GAME_AIM_UP) / (GAME_BACK + GAME_AIM_AHEAD);
        return getDistance() * (GAME_UP / GAME_BACK - drop) + (PIVOT_HEIGHT - 0.5f) * mountHeight;
    }

    public static float getFov(float partialTick) {
        float rideBlend = RideOpening.getRideBlend(partialTick);
        if (rideBlend >= 1f) return FOV;
        return (float) Math.toDegrees(2 * Math.atan(exponentialLerp(rideBlend, tan(RideOpening.FOV), tan(FOV))));
    }

    public static View getView(Entity body, float partialTick) {
        Vec3 pos = body.getPosition(partialTick);
        float distance = getDistance(body);
        float lift = distance * GAME_UP / GAME_BACK;
        double pivot = body.getBbHeight() * PIVOT_HEIGHT;
        float pitch = (float) Math.toDegrees(Math.atan2(GAME_UP - GAME_AIM_UP, GAME_BACK + GAME_AIM_AHEAD));
        float rideBlend = RideOpening.getRideBlend(partialTick);
        if (rideBlend >= 1f) {
            Vec3 eye = pos.add(0, pivot, 0).add(WarpEntryCamera.getOffset(partialTick)).add(0, lift, -distance);
            return new View(eye, 0f, pitch);
        }

        boolean isSolgaleo = RideClient.getMount() == RideLegend.SOLGALEO;
        float unit = getBlocksPerGameUnit(body);
        RideOpening.Shot shot = RideOpening.getShot(RideOpening.getFrame(partialTick), isSolgaleo);
        float shotX = shot.camera().x;
        float shotY = shot.camera().y;
        float shotZ = shot.camera().z;
        double dx = shot.lookAt().x - shotX;
        double dy = shot.lookAt().y - shotY;
        double dz = shot.lookAt().z - shotZ;
        float shotYaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float shotPitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        double anchor = body.getBbHeight() * 0.5 + (isSolgaleo ? SOLGALEO_ANCHOR : LUNALA_ANCHOR) * unit;
        if (rideBlend <= 0f) {
            return new View(pos.add(shotX * unit, anchor + shotY * unit, shotZ * unit), shotYaw, shotPitch);
        }

        // Blending the positions would make the mount slide around on screen
        float back = exponentialLerp(rideBlend, -shotZ * unit, distance);
        float x = Mth.lerp(rideBlend, shotX / -shotZ, 0f) * back;
        float y = Mth.lerp(rideBlend, shotY / -shotZ, lift / distance) * back;
        Vec3 eye = pos.add(x, Mth.lerp(rideBlend, anchor, pivot) + y, -back);
        return new View(eye, Mth.lerp(rideBlend, shotYaw, 0f), Mth.lerp(rideBlend, shotPitch, pitch));
    }

    private static float exponentialLerp(float t, float from, float to) {
        return from * (float) Math.pow(to / from, t);
    }
}
