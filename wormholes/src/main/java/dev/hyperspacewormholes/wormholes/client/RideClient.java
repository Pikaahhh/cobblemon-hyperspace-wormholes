package dev.hyperspacewormholes.wormholes.client;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.network.RideFollowPayload;
import dev.hyperspacewormholes.wormholes.network.RideStartPayload;
import dev.hyperspacewormholes.wormholes.network.RideStatePayload;
import dev.hyperspacewormholes.wormholes.ride.Mounts;
import dev.hyperspacewormholes.wormholes.ride.RideLegend;
import dev.hyperspacewormholes.wormholes.ride.Stamina;
import dev.hyperspacewormholes.wormholes.ride.TunnelLayout;
import dev.hyperspacewormholes.wormholes.ride.WarpTunnel;
import dev.hyperspacewormholes.wormholes.ride.WormholeType;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Runs the client's side of a ride through an Ultra Wormhole. */
public final class RideClient {
    public static final int TRAIL_LENGTH = 26;
    private static final float STEER_ACCEL = 0.17f;
    private static final float STEER_DRAG = 0.85f;
    private static final float STREAK_SPAWN_Z = 420f;
    private static final float COVER_FADE_TICKS = 13f, CLEAR_TICKS = 20f;
    private static final int COVER_LIMIT_TICKS = 400;
    private static final int SEAT_WAIT_TICKS = 40;
    private static final float ARRIVAL_TICKS = 28f;
    private static final float STEER_EASE_TICKS = 20f;
    private static final int LONG_WHITE_OUT = 20, LAST_WHITE_TICKS = 13;
    private static final SoundEvent STAT_UP = SoundEvent.createVariableRangeEvent(
            ResourceLocation.fromNamespaceAndPath("cobblemon", "status.up.actor"));

    private static boolean active;
    private static boolean passenger;
    private static double followProgress;
    private static float followX, followY;
    private static long seed;
    private static TunnelLayout layout = TunnelLayout.seeded(0);
    private static RideLegend mount = RideLegend.NONE;
    private static int ticks;
    private static double progress, prevProgress;
    private static double warp, prevWarp;
    private static float offX, offY, prevOffX, prevOffY, velX, velY;
    private static float speed;
    private static float facingYaw, facingPitch;
    private static float roll, prevRoll;
    private static int nextWormhole;
    private static int nextGoldRing;
    private static Stamina stamina = new Stamina();
    private static int dragTarget = -1;
    private static int boostUntil;
    private static CameraType previousCamera;
    private static float flash, prevFlash;
    private static float whiteOutRate;
    private static int whiteTicks;
    private static int whiteOutDelay;
    private static int seatWait;
    private static boolean arriving;
    private static final Map<Integer, Integer> COLLECTED_RINGS = new HashMap<>();
    private static final Map<Integer, Integer> TOUCHED = new HashMap<>();
    private static final List<Streak> STREAKS = new ArrayList<>();
    private static final float[] TRAIL_X = new float[TRAIL_LENGTH];
    private static final float[] TRAIL_Y = new float[TRAIL_LENGTH];
    private static final double[] TRAIL_PROGRESS = new double[TRAIL_LENGTH];

    private RideClient() {}

    public static final class Streak {
        public float angle, radius, z, prevZ, length, width, speedFactor, brightness;
    }

    public static boolean isActive() {
        return active;
    }

    public static TunnelLayout layout() {
        return layout;
    }

    public static long seed() {
        return seed;
    }

    public static RideLegend mount() {
        return mount;
    }

    public static float time(float partialTick) {
        return ticks + partialTick;
    }

    public static double progress(float partialTick) {
        float time = time(partialTick);
        double at = WarpEntryClose.flying(time) ? WarpEntryClose.progress(time) : Mth.lerp(partialTick, prevProgress, progress);
        return at - openingDistance(time);
    }

    private static double openingDistance(float time) {
        return Math.max(0f, WarpTunnel.OPENING_TICKS + 1 - time) * WarpTunnel.CRUISE_SPEED;
    }

    public static float arrival(float partialTick) {
        float x = Mth.clamp((time(partialTick) - WarpTunnel.OPENING_TICKS + 8) / ARRIVAL_TICKS, 0f, 1f);
        return x * x * (3 - 2 * x);
    }

    public static double warpDistance(float partialTick) {
        return Mth.lerp(partialTick, prevWarp, warp);
    }

    public static float offX(float partialTick) {
        float time = time(partialTick);
        return WarpEntryClose.flying(time) ? WarpEntryClose.offX(time) : Mth.lerp(partialTick, prevOffX, offX);
    }

    public static float offY(float partialTick) {
        float time = time(partialTick);
        return WarpEntryClose.flying(time) ? WarpEntryClose.offY(time) : Mth.lerp(partialTick, prevOffY, offY);
    }

    public static float roll(float partialTick) {
        float time = time(partialTick);
        return WarpEntryClose.flying(time) ? WarpEntryClose.roll(time) : Mth.lerp(partialTick, prevRoll, roll);
    }

    public static void bank(Entity entity, PoseStack poseStack, float partialTick) {
        if (!active) return;
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) return;
        Entity vehicle = player.getVehicle();
        Entity body = vehicle != null ? vehicle : player;
        float size = Math.max(WarpEntryClose.legendScale(partialTick), 1e-4f);
        float roll = roll(partialTick);
        boolean shrinks = size < 1f && (entity == body || entity.getVehicle() == body);
        boolean banks = Math.abs(roll) >= 0.05f && (entity == player || entity == vehicle);
        if (!shrinks && !banks) return;

        Vec3 pivot = body.getPosition(partialTick).add(0, body.getBbHeight() * 0.5, 0)
                .subtract(entity.getPosition(partialTick));
        float yaw = facingYaw * Mth.DEG_TO_RAD;
        poseStack.translate(pivot.x, pivot.y, pivot.z);
        if (banks) poseStack.mulPose(new Quaternionf().rotationAxis(roll * Mth.DEG_TO_RAD, -Mth.sin(yaw), 0, Mth.cos(yaw)));
        if (shrinks) poseStack.scale(size, size, size);
        poseStack.translate(-pivot.x, -pivot.y, -pivot.z);
    }

    public static float travelled(float partialTick) {
        double step = progress - prevProgress;
        if (!WarpEntryClose.flying(time(partialTick)) || step < 1e-4) return partialTick;
        return Mth.clamp((float) ((progress(partialTick) - prevProgress) / step), 0f, 1f);
    }

    public static float speed(float partialTick) {
        float time = time(partialTick);
        return WarpEntryClose.flying(time) ? WarpEntryClose.speed(time) : speed;
    }

    public static float speed() {
        return speed;
    }

    public static float flash(float partialTick) {
        float f = Mth.lerp(partialTick, prevFlash, flash);
        return Math.max(f * f * (3 - 2 * f), WarpEntryClose.white(partialTick));
    }

    public static boolean isCovered() {
        return arriving;
    }

    public static int staminaHalves() {
        return stamina.halves();
    }

    public static boolean exhausted() {
        return dragTarget >= 0;
    }

    public static int collectedAge(int index) {
        Integer at = COLLECTED_RINGS.get(index);
        return at == null ? -1 : ticks - at;
    }

    public static int touchedAge(int index) {
        Integer at = TOUCHED.get(index);
        return at == null ? -1 : ticks - at;
    }

    public static float trailX(int i) {
        return TRAIL_X[i];
    }

    public static float trailY(int i) {
        return TRAIL_Y[i];
    }

    public static double trailProgress(int i) {
        return TRAIL_PROGRESS[i];
    }

    public static List<Streak> streaks() {
        return STREAKS;
    }

    public static void start(RideStartPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        active = true;
        seed = payload.seed();
        layout = layoutFor(payload);
        mount = RideLegend.byId(payload.mount());
        passenger = payload.passenger();
        followProgress = followX = followY = 0;
        ticks = 0;
        progress = prevProgress = warp = prevWarp = 0;
        offX = offY = prevOffX = prevOffY = velX = velY = 0;
        speed = WarpTunnel.CRUISE_SPEED;
        facingYaw = facingPitch = roll = prevRoll = 0;
        nextWormhole = nextGoldRing = 0;
        TOUCHED.clear();
        stamina = new Stamina();
        dragTarget = -1;
        COLLECTED_RINGS.clear();
        boostUntil = 0;
        seedStreaks(RandomSource.create(seed));
        Arrays.fill(TRAIL_X, 0f);
        Arrays.fill(TRAIL_Y, 0f);
        for (int i = 0; i < TRAIL_LENGTH; i++) TRAIL_PROGRESS[i] = -i * WarpTunnel.CRUISE_SPEED;
        flash = prevFlash = 1f;
        arriving = false;
        whiteOutRate = 0f;
        seatWait = 0;
        WarpEntryCamera.reset();
        WarpEntryClose.reset();
        whiteOutDelay = 0;

        previousCamera = mc.options.getCameraType();
        mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        RideFlightSounds.forMount(mount).forEach(mc.getSoundManager()::play);
        JadeCompat.hide();
        play(SoundEvents.BEACON_ACTIVATE, 1.8f, 1f);
    }

    private static TunnelLayout layoutFor(RideStartPayload payload) {
        List<RideStartPayload.WaystoneHole> holes = payload.waystones();
        if (holes.isEmpty()) {
            WormholeType only = payload.only() < 0 ? null : WormholeType.byId(payload.only());
            return TunnelLayout.seeded(payload.seed(), payload.gameColours(), payload.legendaries(), only, payload.onlyRings());
        }
        List<WarpTunnel.Wormhole> wormholes = new ArrayList<>();
        for (RideStartPayload.WaystoneHole hole : holes) {
            wormholes.add(new WarpTunnel.Wormhole(wormholes.size(), hole.distance(), hole.x(), hole.y(), 0,
                    WormholeType.byId(hole.type())));
        }
        return TunnelLayout.fixed(payload.seed(), wormholes, holes.stream().map(RideStartPayload.WaystoneHole::name).toList());
    }

    public static void end() {
        if (active || whiteOutRate > 0) {
            flash = prevFlash = 1f;
            whiteOutRate = 0f;
            arriving = true;
            ArrivalView.reset();
        }
        UltraWormholeMusic.fadeOut();
        if (!active) return;
        active = false;
        WarpEntryCamera.reset();
        WarpEntryClose.reset();
        whiteOutDelay = 0;
        Minecraft.getInstance().options.setCameraType(CameraType.FIRST_PERSON);
        previousCamera = null;
        JadeCompat.restore();
        play(SoundEvents.BEACON_DEACTIVATE, 1.4f, 0.9f);
    }

    public static void reset() {
        Minecraft mc = Minecraft.getInstance();
        active = false;
        WarpEntryCamera.reset();
        WarpEntryClose.reset();
        whiteOutDelay = 0;
        flash = prevFlash = 0f;
        arriving = false;
        updateHush(mc);
        whiteOutRate = 0f;
        if (previousCamera != null) mc.options.setCameraType(previousCamera);
        previousCamera = null;
        JadeCompat.restore();
        UltraWormholeMusic.stopNow();
    }

    public static void whiteOut(int ticks) {
        int ramp = ticks > LONG_WHITE_OUT ? LAST_WHITE_TICKS : Math.max(1, ticks);
        whiteOutRate = 1f / ramp;
        whiteOutDelay = Math.max(0, ticks - ramp);
        whiteTicks = 0;
        play(SoundEvents.BEACON_POWER_SELECT, 0.7f, 1f);
    }

    public static void onFollow(RideFollowPayload payload) {
        if (!active || !passenger) return;
        followProgress = Math.max(followProgress, payload.progress());
        followX = payload.offX();
        followY = payload.offY();
    }

    public static void tick(Minecraft mc) {
        if (mc.isPaused()) return;
        prevFlash = flash;
        boolean loading = mc.screen instanceof ReceivingLevelScreen;
        if (flash > 0 && loading) {
            flash = prevFlash = 1f;
            if (arriving) ArrivalView.reset();
        } else if (arriving && !ArrivalView.ready(mc)) {
            flash = 1f;
        } else if (whiteOutRate > 0) {
            arriving = false;
            if (whiteOutDelay > 0) whiteOutDelay--;
            else if (!WarpEntryClose.playing()) flash = Math.min(1f, flash + whiteOutRate);
            if (active) flash = Math.max(flash, WarpEntryClose.white(1f));
            if (!active && ++whiteTicks > COVER_LIMIT_TICKS) whiteOutRate = 0f;
        } else if (!active || ticks > 0) {
            arriving = false;
            boolean opening = active && ticks <= WarpTunnel.OPENING_TICKS;
            flash = Math.max(0f, flash - 1f / (opening ? COVER_FADE_TICKS : CLEAR_TICKS));
        }
        updateHush(mc);
        if (!active) return;

        LocalPlayer player = mc.player;
        if (player == null) {
            reset();
            return;
        }
        if (player.level().dimension() != Wormholes.ULTRA_WARP) return;
        if (ticks == 0) {
            if (loading) return;
            keepSeated(player);
            if (!onLegend(player) && seatWait++ < SEAT_WAIT_TICKS) return;
        }

        ticks++;
        if (ticks % 40 == 0 && !UltraWormholeMusic.isPlayingForRide()) UltraWormholeMusic.start();
        boolean opening = ticks <= WarpTunnel.OPENING_TICKS;
        if (!opening) stamina.tick(ticks - WarpTunnel.OPENING_TICKS);
        if (opening) {
            prevProgress = progress;
            prevOffX = offX;
            prevOffY = offY;
        } else if (WarpEntryClose.playing()) {
            flyIntoWormhole();
        } else if (passenger) {
            follow();
        } else {
            if (stamina.exhausted() && dragTarget < 0) {
                dragTarget = layout.firstWormholeAfter(progress);
                play(SoundEvents.BEACON_DEACTIVATE, 0.7f, 1f);
            }
            steer(player);
            advance();
        }
        WarpEntryClose.tick(ticks, whiteOutRate > 0 ? whiteOutDelay + (1f - flash) / whiteOutRate : -1f);
        recordTrail();
        if (!opening && !WarpEntryClose.playing()) watchNextWormhole();
        WarpEntryCamera.tick(ticks, whiteOutRate > 0);
        keepSeated(player);
        if (ticks % 10 == 0) clearGhosts(mc, player);
        aim(mc, player);
        tickStreaks();
        if (player.getRandom().nextFloat() < arrival(0f) * WarpEntryClose.trail(0f)) spawnTrail(player);

        if (!passenger) ClientPlayNetworking.send(new RideStatePayload(progress, offX, offY));
    }

    private static void updateHush(Minecraft mc) {
        RideHush.set(mc, Math.max(flash(1f), active ? WarpEntryClose.quiet(1f) : 0f));
    }

    private static void recordTrail() {
        System.arraycopy(TRAIL_X, 0, TRAIL_X, 1, TRAIL_LENGTH - 1);
        System.arraycopy(TRAIL_Y, 0, TRAIL_Y, 1, TRAIL_LENGTH - 1);
        System.arraycopy(TRAIL_PROGRESS, 0, TRAIL_PROGRESS, 1, TRAIL_LENGTH - 1);
        TRAIL_X[0] = offX;
        TRAIL_Y[0] = offY;
        TRAIL_PROGRESS[0] = progress - openingDistance(ticks + 1);
    }

    private static void steer(LocalPlayer player) {
        if (dragTarget >= 0) {
            steerToDragTarget();
            return;
        }
        float accel = STEER_ACCEL * Math.min(1f, (ticks - WarpTunnel.OPENING_TICKS) / STEER_EASE_TICKS);
        velX = (velX + player.input.leftImpulse * accel) * STEER_DRAG;
        velY = (velY + player.input.forwardImpulse * accel) * STEER_DRAG;
        move();
        float len = Mth.sqrt(offX * offX + offY * offY);
        if (len > WarpTunnel.MAX_OFFSET) {
            float nx = offX / len, ny = offY / len;
            offX = nx * WarpTunnel.MAX_OFFSET;
            offY = ny * WarpTunnel.MAX_OFFSET;
            float outward = velX * nx + velY * ny;
            if (outward > 0) {
                velX -= outward * nx;
                velY -= outward * ny;
            }
        }
        bank();
        boolean boosted = ticks < boostUntil;
        float cruise = WarpTunnel.CRUISE_SPEED * stamina.speedFactor();
        speed = Mth.lerp(boosted ? 0.2f : 0.06f, speed, cruise * (boosted ? 2f : 1f));
    }

    private static void steerToDragTarget() {
        WarpTunnel.Wormhole target = layout.wormhole(dragTarget);
        float remaining = (float) Math.max(1, target.distance() - progress);
        float pull = Mth.clamp(speed * 2f / remaining, 0.04f, 1f);
        velX = (target.x() - offX) * pull;
        velY = (target.y() - offY) * pull;
        move();
        bank();
        speed = Mth.lerp(0.06f, speed, WarpTunnel.BOOST_SPEED);
    }

    private static void flyIntoWormhole() {
        prevProgress = WarpEntryClose.progress(ticks);
        progress = WarpEntryClose.progress(ticks + 1);
        prevOffX = WarpEntryClose.offX(ticks);
        prevOffY = WarpEntryClose.offY(ticks);
        offX = WarpEntryClose.offX(ticks + 1);
        offY = WarpEntryClose.offY(ticks + 1);
        velX = offX - prevOffX;
        velY = offY - prevOffY;
        prevRoll = WarpEntryClose.roll(ticks);
        roll = WarpEntryClose.roll(ticks + 1);
        speed = (float) (progress - prevProgress);
        prevWarp = warp;
        warp = Math.min(WarpTunnel.MAX_WARP_DISTANCE, warp + layout.warpDistance(speed));
    }

    private static void follow() {
        prevOffX = offX;
        prevOffY = offY;
        float newX = Mth.lerp(0.5f, offX, followX), newY = Mth.lerp(0.5f, offY, followY);
        velX = newX - offX;
        velY = newY - offY;
        offX = newX;
        offY = newY;
        bank();
        double gap = Math.max(0, followProgress - progress);
        speed = (float) Math.min(gap, Math.max(gap * 0.5, WarpTunnel.CRUISE_SPEED * 0.5));
        advance();
    }

    private static void move() {
        prevOffX = offX;
        prevOffY = offY;
        offX += velX;
        offY += velY;
    }

    private static void bank() {
        prevRoll = roll;
        roll = Mth.lerp(0.12f, roll, Mth.clamp(-velX * 22f, -20f, 20f));
    }

    private static void advance() {
        prevProgress = progress;
        progress += speed;
        prevWarp = warp;
        warp = Math.min(WarpTunnel.MAX_WARP_DISTANCE, warp + layout.warpDistance(speed));
        passObjects();
    }

    private static void watchNextWormhole() {
        WarpTunnel.Wormhole hole = layout.wormhole(nextWormhole);
        float left = (float) (hole.distance() - progress) / Math.max(speed, 0.1f);
        if (left > WarpEntryCamera.LEAD_TICKS) return;
        boolean certain = layout.isUncharted(hole.index()) || !passenger && dragTarget == nextWormhole;
        if (!certain) {
            float x = offX, y = offY, vx = velX, vy = velY, steered = 0, reach = 0;
            for (int i = passenger ? -3 : 0; i < left; i++) {
                vx *= STEER_DRAG;
                vy *= STEER_DRAG;
                x += vx;
                y += vy;
                steered = (steered + STEER_ACCEL * Mth.SQRT_OF_TWO) * STEER_DRAG;
                reach += steered;
            }
            float dx = x - hole.x(), dy = y - hole.y();
            float away = Math.max(Mth.sqrt(dx * dx + dy * dy), 1e-3f);
            certain = WarpTunnel.touches(hole, x + dx / away * reach, y + dy / away * reach);
        }
        if (certain) WarpEntryCamera.approach(ticks, ticks + 1 + left);
    }

    private static void passObjects() {
        for (; WarpTunnel.goldRingPassedAt(seed, nextGoldRing) <= progress; nextGoldRing++) {
            WarpTunnel.GoldRing ring = WarpTunnel.goldRing(seed, nextGoldRing);
            if (ring == null || !WarpTunnel.touches(ring, offX, offY)) continue;
            stamina.collectRing();
            COLLECTED_RINGS.put(ring.index(), ticks);
            boostUntil = ticks + 50;
            play(STAT_UP, 1f, 1f);
            play(STAT_UP, 1f, 1f);
        }
        while (true) {
            WarpTunnel.Wormhole hole = layout.wormhole(nextWormhole);
            if (hole.distance() > progress) return;
            if (layout.isUncharted(hole.index()) || WarpTunnel.touches(hole, offX, offY)) {
                touch(hole);
            } else if (Mth.square(hole.x() - offX) + Mth.square(hole.y() - offY) < 16 * 16) {
                play(SoundEvents.ENDER_DRAGON_FLAP, 1.7f, 0.5f);
            }
            nextWormhole++;
        }
    }

    private static void touch(WarpTunnel.Wormhole hole) {
        TOUCHED.put(hole.index(), ticks);
        double moved = progress - prevProgress;
        float at = moved > 0 ? (float) Mth.clamp((hole.distance() - prevProgress) / moved, 0, 1) : 1f;
        float x = Mth.lerp(at, prevOffX, offX), y = Mth.lerp(at, prevOffY, offY);
        WarpEntryCamera.enter(ticks + at, hole.x(), hole.y(), hole.distance(), x, y, (float) moved, offX - prevOffX,
                offY - prevOffY);
        WarpEntryClose.touch(hole.index(), ticks + at, hole.x(), hole.y(), hole.distance(), (float) moved, x, y, offX - prevOffX,
                offY - prevOffY, Mth.lerp(at, prevRoll, roll), roll - prevRoll);
        play(SoundEvents.BEACON_POWER_SELECT, 1.5f + 0.1f * hole.rings(), 1f);
        play(SoundEvents.AMETHYST_BLOCK_CHIME, 0.8f, 1f);
    }

    private static boolean onLegend(LocalPlayer player) {
        return mount == RideLegend.NONE || player.getVehicle() instanceof PokemonEntity legend
                && Mounts.kindOf(legend.getPokemon()) == mount;
    }

    private static void keepSeated(LocalPlayer player) {
        if (mount == RideLegend.NONE || player.getVehicle() != null) return;
        player.level().getEntitiesOfClass(PokemonEntity.class, player.getBoundingBox().inflate(12)).stream()
                .min(Comparator.comparingDouble(candidate -> candidate.distanceToSqr(player)))
                .ifPresent(nearest -> player.startRiding(nearest, true));
    }

    private static void clearGhosts(Minecraft mc, LocalPlayer player) {
        for (PokemonEntity ghost : mc.level.getEntitiesOfClass(PokemonEntity.class, player.getBoundingBox().inflate(256),
                e -> !e.isVehicle() && e != player.getVehicle()
                        && (player.getVehicle() != null || e.distanceToSqr(player) > 8 * 8))) {
            mc.level.removeEntity(ghost.getId(), Entity.RemovalReason.DISCARDED);
        }
    }

    private static void aim(Minecraft mc, LocalPlayer player) {
        if (mc.options.getCameraType() != CameraType.THIRD_PERSON_BACK) {
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
        float lookAhead = 40f;
        float dx = WarpTunnel.bendX(lookAhead, ticks) + velX * 16f;
        float dy = WarpTunnel.bendY(lookAhead, ticks) + velY * 16f;
        float targetYaw = Mth.clamp((float) (-Mth.atan2(dx, lookAhead) * Mth.RAD_TO_DEG), -35f, 35f);
        float targetPitch = Mth.clamp((float) (-Mth.atan2(dy, Mth.sqrt(dx * dx + lookAhead * lookAhead)) * Mth.RAD_TO_DEG), -25f, 25f);
        float prevYaw = facingYaw, prevPitch = facingPitch;
        facingYaw = Mth.lerp(0.07f, facingYaw, targetYaw);
        facingPitch = Mth.lerp(0.07f, facingPitch, targetPitch);

        player.yRotO = 0f;
        player.setYRot(0f);
        player.xRotO = 0f;
        player.setXRot(0f);
        Entity vehicle = player.getVehicle();
        if (vehicle == null) return;
        vehicle.yRotO = prevYaw;
        vehicle.setYRot(facingYaw);
        vehicle.xRotO = prevPitch;
        vehicle.setXRot(facingPitch);
        vehicle.setYHeadRot(facingYaw);
        vehicle.setYBodyRot(facingYaw);
        if (vehicle instanceof LivingEntity living) {
            living.yHeadRotO = prevYaw;
            living.yBodyRotO = prevYaw;
        }
        vehicle.setDeltaMovement(0, 0, 0);
    }

    private static void seedStreaks(RandomSource random) {
        STREAKS.clear();
        for (int i = 0; i < 150; i++) {
            Streak s = new Streak();
            respawnStreak(s, random);
            s.z = s.prevZ = -40 + random.nextFloat() * (STREAK_SPAWN_Z + 40);
            STREAKS.add(s);
        }
    }

    private static void respawnStreak(Streak s, RandomSource random) {
        s.angle = random.nextFloat() * Mth.TWO_PI;
        s.radius = random.nextFloat() < 0.75f
                ? WarpTunnel.TUNNEL_RADIUS * (0.7f + random.nextFloat() * 0.25f)
                : WarpTunnel.TUNNEL_RADIUS * random.nextFloat() * 0.65f;
        s.z = s.prevZ = STREAK_SPAWN_Z + random.nextFloat() * 40;
        s.length = 6 + random.nextFloat() * 18;
        s.width = 0.15f + random.nextFloat() * 0.35f;
        s.speedFactor = 1.1f + random.nextFloat() * 1.4f;
        s.brightness = 0.35f + random.nextFloat() * 0.65f;
    }

    private static void tickStreaks() {
        RandomSource random = null;
        for (Streak s : STREAKS) {
            s.prevZ = s.z;
            s.z -= speed * s.speedFactor;
            if (s.z >= -60) continue;
            if (random == null) random = RandomSource.create();
            respawnStreak(s, random);
        }
    }

    private static void spawnTrail(LocalPlayer player) {
        Entity body = player.getVehicle() != null ? player.getVehicle() : player;
        RandomSource random = player.getRandom();
        for (int i = 0; i < 2; i++) {
            player.level().addParticle(ParticleTypes.END_ROD,
                    body.getX() + random.triangle(0, body.getBbWidth()),
                    body.getY() + random.nextDouble() * body.getBbHeight(),
                    body.getZ() - body.getBbWidth() * 0.5,
                    random.triangle(0, 0.03), random.triangle(0, 0.03), -0.6 - speed * 0.3);
        }
    }

    private static void play(SoundEvent sound, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
    }
}
