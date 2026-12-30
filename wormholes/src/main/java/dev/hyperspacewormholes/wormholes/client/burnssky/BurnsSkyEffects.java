package dev.hyperspacewormholes.wormholes.client.burnssky;

import static dev.hyperspacewormholes.wormholes.zmove.BurnsSkyTimeline.*;

import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

public final class BurnsSkyEffects {
    static double getReach(Minecraft mc, BurnsSkyRun run, double age, float partialTick, Vec3 centre) {
        double furthest = 0;
        double radius = getBallRadius(age);
        double feet = run.payload.targetFeet().distanceTo(centre);
        boolean helices = age >= HELICES && age < VORTEX_END;
        double ball = 0;
        if (radius > 0 || helices) ball = run.getBallPos(mc, age, partialTick).distanceTo(centre);
        if (radius > 0) furthest = ball + radius * BallEffects.REACH;
        if (helices) furthest = Math.max(furthest, ball + ChargeEffects.getHelixReach());
        if (age >= CRACKS && age < CRACKS_END) furthest = Math.max(furthest, feet + ImpactEffects.getCracksReach());
        if (age >= WAVE) furthest = Math.max(furthest, feet + new ShockWave(age).getReach());
        return furthest;
    }

    // The core goes first because it's the only solid part and has to hide whatever is behind it
    public static void draw(EffectDrawer draw, Minecraft mc, BurnsSkyRun run, double age, float partialTick) {
        long seed = run.payload.userId() * 0x9E3779B97F4A7C15L;
        Vec3 ballPos = run.getBallPos(mc, age, partialTick);
        Vec3 feet = run.payload.targetFeet();
        BallEffects ball = new BallEffects(draw, ballPos, age);
        ChargeEffects charge = new ChargeEffects(draw, ballPos, age, seed);
        ImpactEffects impact = new ImpactEffects(draw, feet, age, seed);
        boolean drawBall = isBallVisible(mc, run, ballPos, age, partialTick);

        if (drawBall) ball.drawCore();
        if (age >= WAVE && age < EFFECTS_END) new ShockWave(age).draw(draw, feet, age, seed);
        if (age >= CRACKS && age < CRACKS_END) impact.drawGround();
        if (age >= SMOKE && age < EFFECTS_END) impact.drawSmoke();
        if (age >= PILLAR && age < EFFECTS_END) impact.drawPillar();
        if (age >= DOME && age < DOME_END) impact.drawDome();
        if (age >= PRE_GLOW && age < PRE_GLOW_END) impact.drawPreGlow();
        if (age >= FIREBALL && age < EFFECTS_END) impact.drawFireball();
        if (age >= SPARKS && age < EFFECTS_END) impact.drawSparks();
        if (age >= LIGHT_BORN && age < BALL_SMALL) charge.drawBirthLight(run.getMouthPos(mc, partialTick));
        if (age >= BALL && age < VORTEX_END) charge.drawVortex();
        if (age >= HELICES && age < VORTEX_END) charge.drawHelices();
        if (age >= GROW_5 && age < THROW) charge.drawBursts();
        if (age >= THROW && age < HIT + 2) ball.drawTrail(mc, run, partialTick, seed);
        if (drawBall) {
            ball.drawShells();
            ball.drawHalo();
        }

        ScreenEffects screen = new ScreenEffects(draw, age, seed);
        screen.drawWashes(ball.getWashes());
        screen.drawZoomLines(getZoomFocus(mc, run, age, partialTick, ballPos));
        screen.drawRisingLines();
    }

    private static boolean isBallVisible(Minecraft mc, BurnsSkyRun run, Vec3 ball, double age, float partialTick) {
        if (getBallScale(age) <= 0) return false;
        if (age >= THROW || getMouthDistance(age) < 1) return true;
        return !run.touchesBody(ball, getBallRadius(age) * BALL_OUTER, run.getUserPos(mc, partialTick));
    }

    private static Vec3 getZoomFocus(Minecraft mc, BurnsSkyRun run, double age, float partialTick, Vec3 ball) {
        if (age < CHARGE) return run.getMouthPos(mc, partialTick);
        return age < HIT ? ball : run.payload.targetFeet();
    }
}
