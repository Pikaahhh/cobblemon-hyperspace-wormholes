package dev.hyperspacewormholes.wormholes.client.burnssky;

import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.hyperspacewormholes.wormholes.client.render.*;
import dev.hyperspacewormholes.wormholes.zmove.BurnsSkyTimeline;
import java.util.Collection;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

// Hides whatever is behind the fight. Has to be bigger than all of the effects
public final class SkyShade {
    private static final double FADE_FROM = 128;
    private static final int DARK_TICKS = 100, LIGHT_RETURN_TICKS = 12;
    private static final int LIGHT_RETURNS = BurnsSkyTimeline.LAST_FLASH.full();
    private static final int SHELLS = 6;
    private static final float EDGE = 4f;
    private static final float MIN_RADIUS = 48f, MAX_RADIUS = 160f;
    private static final float ROOM_AROUND_BATTLERS = 1.5f;
    private static final double ROOM_AROUND_EFFECTS = 2;
    private static final float ROOM_BEHIND_CAMERA = 3f;

    public static boolean isOver(BurnsSkyRun run) {
        return run.getAge(0) > BurnsSkyTimeline.END + LIGHT_RETURN_TICKS;
    }

    public static void draw(EffectDrawer draw, Minecraft mc, Collection<BurnsSkyRun> runs, float partialTick) {
        BurnsSkyRun darkest = null;
        float dark = 0;
        for (BurnsSkyRun run : runs) {
            double darkness = getDarkness(run, draw.camera, partialTick);
            if (darkness <= dark) continue;
            dark = (float) darkness;
            darkest = run;
        }
        if (dark <= 0.01f) return;

        Vec3 centre = darkest.getBattleCentre();
        double toCamera = draw.camera.distanceTo(centre) + ROOM_BEHIND_CAMERA;
        if (toCamera > MAX_RADIUS) return;
        double radius = Math.max(getRadius(mc, darkest, runs, partialTick), toCamera);
        float inner = (float) Math.min(MAX_RADIUS - EDGE, radius);
        Vector3f middle = centre.subtract(draw.camera).toVector3f();
        VertexConsumer out = draw.begin(WarpRenderTypes.SHADE, draw.view);
        int last = SHELLS - 1;
        for (int shell = last; shell >= 0; shell--) {
            float strength = shell == last ? dark : dark * 0.25f;
            Domes.drawSphere(out, middle, inner + EDGE * shell / last, strength);
        }
    }

    private static double getDarkness(BurnsSkyRun run, Vec3 camera, float partialTick) {
        double age = run.getAge(partialTick);
        double distance = camera.distanceTo(run.getBattleCentre());
        if (distance > BurnsSkyRun.RANGE) return 0;
        double dark = (age - BurnsSkyTimeline.CHARGE) / DARK_TICKS;
        if (age >= LIGHT_RETURNS) dark = 1 - (age - LIGHT_RETURNS) / LIGHT_RETURN_TICKS;
        dark = Mth.clamp(dark, 0, 1);
        if (distance > FADE_FROM) dark *= (BurnsSkyRun.RANGE - distance) / (BurnsSkyRun.RANGE - FADE_FROM);
        return dark;
    }

    private static double getRadius(Minecraft mc, BurnsSkyRun darkest, Collection<BurnsSkyRun> runs, float partialTick) {
        Vec3 centre = darkest.getBattleCentre();
        double furthest = Math.max(MIN_RADIUS, centre.distanceTo(darkest.payload.targetCentre()) + ROOM_AROUND_BATTLERS + 2);
        furthest = Math.max(furthest, getReach(mc.level.getEntity(darkest.payload.userId()), centre, partialTick));
        furthest = Math.max(furthest, getReach(mc.level.getEntity(darkest.payload.targetId()), centre, partialTick));
        for (BurnsSkyRun run : runs) {
            double reach = BurnsSkyEffects.getReach(mc, run, run.getAge(partialTick), partialTick, centre);
            furthest = Math.max(furthest, reach + ROOM_AROUND_EFFECTS);
        }
        return furthest;
    }

    private static double getReach(@Nullable Entity battler, Vec3 centre, float partialTick) {
        if (battler == null) return 0;
        float width = battler.getBbWidth(), height = battler.getBbHeight();
        Vec3 middle = battler.getPosition(partialTick).add(0, height / 2, 0);
        double body = Math.sqrt(width * width / 2 + height * height / 4);
        return middle.distanceTo(centre) + body + ROOM_AROUND_BATTLERS;
    }
}
