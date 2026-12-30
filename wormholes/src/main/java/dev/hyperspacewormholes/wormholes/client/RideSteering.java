package dev.hyperspacewormholes.wormholes.client;

import dev.hyperspacewormholes.wormholes.network.RideFollowPayload;
import dev.hyperspacewormholes.wormholes.ride.*;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

final class RideSteering {
    private static final float ACCEL = 0.17f, DRAG = 0.85f;
    private static final float EASE_IN_TICKS = 20f;
    private static final float SPEED_CHANGE = 0.06f, BOOST_SPEED_CHANGE = 0.2f;
    private static final int RING_BOOST_TICKS = 50;

    private final Stamina stamina = new Stamina();
    private float velX, velY;
    private int boostUntil;
    private int dragTarget = -1;
    private double followProgress;
    private float followX, followY;

    record Move(float offX, float offY, float speed) {}

    float getVelX() {
        return velX;
    }

    float getVelY() {
        return velY;
    }

    void setVelocity(float x, float y) {
        velX = x;
        velY = y;
    }

    int getStaminaHalves() {
        return stamina.getHalfSections();
    }

    boolean isExhausted() {
        return dragTarget >= 0;
    }

    boolean isDraggedTo(int wormhole) {
        return dragTarget == wormhole;
    }

    void tickStamina(int rideTick) {
        stamina.tick(rideTick);
    }

    void collectRing(int ticks) {
        stamina.collectRing();
        boostUntil = ticks + RING_BOOST_TICKS;
    }

    void onFollow(RideFollowPayload payload) {
        followProgress = Math.max(followProgress, payload.progress());
        followX = payload.offX();
        followY = payload.offY();
    }

    Move follow(Move now, double progress) {
        float offX = Mth.lerp(0.5f, now.offX, followX);
        float offY = Mth.lerp(0.5f, now.offY, followY);
        setVelocity(offX - now.offX, offY - now.offY);
        double gap = Math.max(0, followProgress - progress);
        return new Move(offX, offY, (float) Math.min(gap, Math.max(gap * 0.5, WarpTunnel.CRUISE_SPEED * 0.5)));
    }

    Move steer(LocalPlayer player, TunnelLayout layout, Move now, double progress, int ticks) {
        if (stamina.isExhausted() && dragTarget < 0) {
            dragTarget = layout.firstWormholeAfter(progress);
            RideClient.play(SoundEvents.BEACON_DEACTIVATE, 0.7f, 1f);
        }
        if (dragTarget >= 0) return dragTowards(layout.getWormhole(dragTarget), now, progress);
        return steerFreely(player, now, ticks);
    }

    private Move dragTowards(WarpTunnel.Wormhole target, Move now, double progress) {
        float pull = Mth.clamp(now.speed * 2f / (float) Math.max(1, target.distance() - progress), 0.04f, 1f);
        setVelocity((target.x() - now.offX) * pull, (target.y() - now.offY) * pull);
        return new Move(now.offX + velX, now.offY + velY, Mth.lerp(SPEED_CHANGE, now.speed, WarpTunnel.BOOST_SPEED));
    }

    private Move steerFreely(LocalPlayer player, Move now, int ticks) {
        float accel = ACCEL * Math.min(1f, (ticks - WarpTunnel.OPENING_TICKS) / EASE_IN_TICKS);
        velX = (velX + player.input.leftImpulse * accel) * DRAG;
        velY = (velY + player.input.forwardImpulse * accel) * DRAG;

        boolean boosted = ticks < boostUntil;
        float targetSpeed = WarpTunnel.CRUISE_SPEED * stamina.getSpeedFactor() * (boosted ? 2f : 1f);
        float speed = Mth.lerp(boosted ? BOOST_SPEED_CHANGE : SPEED_CHANGE, now.speed, targetSpeed);
        return stopAtWall(new Move(now.offX + velX, now.offY + velY, speed));
    }

    private Move stopAtWall(Move move) {
        float length = Mth.sqrt(move.offX * move.offX + move.offY * move.offY);
        if (length <= WarpTunnel.MAX_OFFSET) return move;
        float nx = move.offX / length, ny = move.offY / length;
        float outward = Math.max(0, velX * nx + velY * ny);
        velX -= outward * nx;
        velY -= outward * ny;
        return new Move(nx * WarpTunnel.MAX_OFFSET, ny * WarpTunnel.MAX_OFFSET, move.speed);
    }

    boolean canStillMiss(WarpTunnel.Wormhole hole, float x, float y, float ticksLeft, boolean passenger) {
        float driftX = velX, driftY = velY;
        float steerSpeed = 0;
        float steerReach = 0;
        // Passengers get the position a bit late and have to look further ahead
        for (int i = passenger ? -3 : 0; i < ticksLeft; i++) {
            driftX *= DRAG;
            driftY *= DRAG;
            x += driftX;
            y += driftY;
            steerSpeed = (steerSpeed + ACCEL * Mth.SQRT_OF_TWO) * DRAG;
            steerReach += steerSpeed;
        }

        float dx = x - hole.x(), dy = y - hole.y();
        float away = Math.max(Mth.sqrt(dx * dx + dy * dy), 1e-3f);
        return !WarpTunnel.touches(hole, x + dx / away * steerReach, y + dy / away * steerReach);
    }
}
