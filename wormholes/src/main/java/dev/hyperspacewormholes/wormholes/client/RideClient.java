package dev.hyperspacewormholes.wormholes.client;

import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.network.*;
import dev.hyperspacewormholes.wormholes.ride.*;
import java.util.*;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.*;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.*;
import net.minecraft.util.*;

public final class RideClient {
    public static final int TRAIL_LENGTH = 26;
    private static final float ARRIVAL_TICKS = 28f;
    private static final int SEAT_WAIT = 40;
    private static final double NEAR_MISS = 16;
    private static final int STREAK_COUNT = 150;
    private static final SoundEvent STAT_UP = SoundEvent.createVariableRangeEvent(
            ResourceLocation.fromNamespaceAndPath("cobblemon", "status.up.actor"));
    private static final RandomSource RANDOM = RandomSource.create();

    private static boolean active;
    private static boolean passenger;
    private static long seed;
    private static TunnelLayout layout = TunnelLayout.seeded(0);
    private static RideLegend mount = RideLegend.NONE;
    private static CameraType previousCamera;
    private static int ticks;
    private static int seatWait;

    private static double progress;
    private static double prevProgress;
    private static double warpDistance;
    private static double prevWarpDistance;
    private static float offX, offY;
    private static float prevOffX, prevOffY;
    private static float speed;
    private static float roll;
    private static float prevRoll;
    private static RideSteering steering = new RideSteering();

    private static int nextWormhole;
    private static int nextGoldRing;

    // WhiteScreen changes these. They're only in here because another mod looks them up in this class
    static float flash;
    static float prevFlash;
    static float whiteOutRate;
    static int whiteOutDelay;

    private static final Map<Integer, Integer> COLLECTED_RINGS = new HashMap<>();
    private static final Map<Integer, Integer> TOUCHED = new HashMap<>();
    private static final List<RideStreak> STREAKS = new ArrayList<>();
    private static final float[] TRAIL_X = new float[TRAIL_LENGTH], TRAIL_Y = new float[TRAIL_LENGTH];
    private static final double[] TRAIL_PROGRESS = new double[TRAIL_LENGTH];

    public static boolean isActive() {
        return active;
    }

    public static TunnelLayout getLayout() {
        return layout;
    }

    public static long getSeed() {
        return seed;
    }

    public static RideLegend getMount() {
        return mount;
    }

    public static float getTime(float partialTick) {
        return ticks + partialTick;
    }

    public static float getSpeed() {
        return speed;
    }

    static boolean isWaitingToStart() {
        return active && ticks == 0;
    }

    static boolean isOpening() {
        return active && ticks <= WarpTunnel.OPENING_TICKS;
    }

    public static boolean isCovered() {
        return WhiteScreen.isArriving();
    }

    public static int getStaminaHalves() {
        return steering.getStaminaHalves();
    }

    public static boolean isExhausted() {
        return steering.isExhausted();
    }

    public static int getCollectedAge(int index) {
        return getAge(COLLECTED_RINGS, index);
    }

    public static int getTouchedAge(int index) {
        return getAge(TOUCHED, index);
    }

    private static int getAge(Map<Integer, Integer> since, int index) {
        if (since.containsKey(index)) return ticks - since.get(index);
        return -1;
    }

    public static float getTrailX(int i) {
        return TRAIL_X[i];
    }

    public static float getTrailY(int i) {
        return TRAIL_Y[i];
    }

    public static double getTrailProgress(int i) {
        return TRAIL_PROGRESS[i];
    }

    public static List<RideStreak> getStreaks() {
        return STREAKS;
    }

    public static double getWarpDistance(float partialTick) {
        return Mth.lerp(partialTick, prevWarpDistance, warpDistance);
    }

    public static double getProgress(float partialTick) {
        float time = getTime(partialTick);
        WarpEntry entry = WarpEntryClose.getEntryAt(time);
        double at = entry != null ? entry.getProgress(time) : Mth.lerp(partialTick, prevProgress, progress);
        return at - getOpeningDistance(time);
    }

    private static double getOpeningDistance(float time) {
        return Math.max(0f, WarpTunnel.OPENING_TICKS + 1 - time) * WarpTunnel.CRUISE_SPEED;
    }

    public static float getArrival(float partialTick) {
        return SmoothCurve.ease((getTime(partialTick) - WarpTunnel.OPENING_TICKS + 8) / ARRIVAL_TICKS);
    }

    public static float getOffX(float partialTick) {
        float time = getTime(partialTick);
        WarpEntry entry = WarpEntryClose.getEntryAt(time);
        if (entry != null) return entry.getOffX(time);
        return Mth.lerp(partialTick, prevOffX, offX);
    }

    public static float getOffY(float partialTick) {
        float time = getTime(partialTick);
        WarpEntry entry = WarpEntryClose.getEntryAt(time);
        if (entry != null) return entry.getOffY(time);
        return Mth.lerp(partialTick, prevOffY, offY);
    }

    public static float getRoll(float partialTick) {
        float time = getTime(partialTick);
        WarpEntry entry = WarpEntryClose.getEntryAt(time);
        if (entry != null) return entry.getRoll(time);
        return Mth.lerp(partialTick, prevRoll, roll);
    }

    public static float getSpeed(float partialTick) {
        float time = getTime(partialTick);
        WarpEntry entry = WarpEntryClose.getEntryAt(time);
        if (entry != null) return entry.getSpeed(time);
        return speed;
    }

    public static float getStepProgress(float partialTick) {
        double step = progress - prevProgress;
        if (WarpEntryClose.getEntryAt(getTime(partialTick)) == null || step < 1e-4) return partialTick;
        return Mth.clamp((float) ((getProgress(partialTick) - prevProgress) / step), 0f, 1f);
    }

    public static float getFlash(float partialTick) {
        return Math.max(SmoothCurve.ease(Mth.lerp(partialTick, prevFlash, flash)), WarpEntryClose.getWhiteness(partialTick));
    }

    public static void start(RideStartPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        active = true;
        seed = payload.seed();
        layout = createLayout(payload);
        mount = RideLegend.byId(payload.mount());
        passenger = payload.passenger();
        ticks = 0;
        seatWait = 0;
        resetMovement();
        resetWormholes();
        WhiteScreen.onRideStart();
        seedStreaks(RandomSource.create(seed));
        WarpEntryCamera.reset();
        WarpEntryClose.reset();

        previousCamera = mc.options.getCameraType();
        mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        RideFlightSounds.forMount(mount).forEach(mc.getSoundManager()::play);
        JadeCompat.hide();
        play(SoundEvents.BEACON_ACTIVATE, 1.8f, 1f);
    }

    private static void resetMovement() {
        progress = prevProgress = 0;
        warpDistance = prevWarpDistance = 0;
        offX = offY = 0;
        prevOffX = prevOffY = 0;
        roll = prevRoll = 0;
        speed = WarpTunnel.CRUISE_SPEED;
        steering = new RideSteering();
        RideBody.reset();
        Arrays.fill(TRAIL_X, 0f);
        Arrays.fill(TRAIL_Y, 0f);
        Arrays.setAll(TRAIL_PROGRESS, i -> -i * WarpTunnel.CRUISE_SPEED);
    }

    private static void resetWormholes() {
        nextWormhole = 0;
        nextGoldRing = 0;
        TOUCHED.clear();
        COLLECTED_RINGS.clear();
    }

    private static TunnelLayout createLayout(RideStartPayload payload) {
        List<RideStartPayload.WaystoneHole> holes = payload.waystones();
        if (holes.isEmpty()) {
            WormholeKind only = payload.onlyType().isEmpty() ? null : CustomWormholes.byId(payload.onlyType());
            return TunnelLayout.seeded(seed, payload.gameColours(), payload.legendaries(), only, payload.onlyRings());
        }
        List<WarpTunnel.Wormhole> wormholes = new ArrayList<>();
        for (RideStartPayload.WaystoneHole hole : holes) {
            wormholes.add(new WarpTunnel.Wormhole(wormholes.size(), hole.distance(), hole.x(), hole.y(), 0,
                    CustomWormholes.byId(hole.type()), 1f, false));
        }
        return TunnelLayout.fixed(seed, wormholes, holes.stream().map(RideStartPayload.WaystoneHole::name).toList());
    }

    public static void end() {
        if (active || whiteOutRate > 0) WhiteScreen.onRideEnd();
        UltraWormholeMusic.fadeOut();
        if (!active) return;
        stopRiding(CameraType.FIRST_PERSON);
        play(SoundEvents.BEACON_DEACTIVATE, 1.4f, 0.9f);
    }

    public static void reset() {
        if (active) stopRiding(previousCamera);
        WhiteScreen.clear(Minecraft.getInstance());
        UltraWormholeMusic.stopNow();
    }

    private static void stopRiding(CameraType camera) {
        active = false;
        WarpEntryCamera.reset();
        WarpEntryClose.reset();
        whiteOutDelay = 0;
        Minecraft.getInstance().options.setCameraType(camera);
        JadeCompat.restore();
    }

    public static void whiteOut(int ticksUntilWhite) {
        WhiteScreen.whiteOut(ticksUntilWhite);
    }

    public static void onFollow(RideFollowPayload payload) {
        if (active && passenger) steering.onFollow(payload);
    }

    public static void tick(Minecraft mc) {
        if (mc.isPaused()) return;
        boolean loading = mc.screen instanceof ReceivingLevelScreen;
        WhiteScreen.tick(mc, loading);
        if (!active) return;
        LocalPlayer player = mc.player;
        if (player == null) {
            reset();
            return;
        }
        if (player.level().dimension() != Wormholes.ULTRA_WARP) return;
        if (isWaitingToStart()) {
            if (loading) return;
            RideBody.keepSeated(player, mount);
            if (!RideBody.isOnLegend(player, mount)) {
                seatWait++;
                if (seatWait <= SEAT_WAIT) return;
            }
        }

        ticks++;
        if (ticks % 40 == 0 && !UltraWormholeMusic.isPlayingForRide()) UltraWormholeMusic.start();
        fly(player);
        WarpEntryCamera.tick(ticks, whiteOutRate > 0);
        RideBody.keepSeated(player, mount);
        if (ticks % 10 == 0) RideBody.removeUnriddenPokemon(player);
        RideBody.faceForward(mc, player, ticks, steering.getVelX(), steering.getVelY());
        moveStreaks();
        if (player.getRandom().nextFloat() < getArrival(0f) * WarpEntryClose.getTrailAmount(0f)) {
            RideBody.spawnTrail(player, speed);
        }
        if (!passenger) ClientPlayNetworking.send(new RideStatePayload(progress, offX, offY));
    }

    private static void fly(LocalPlayer player) {
        prevProgress = progress;
        prevWarpDistance = warpDistance;
        prevOffX = offX;
        prevOffY = offY;
        prevRoll = roll;
        if (!isOpening()) {
            steering.tickStamina(ticks - WarpTunnel.OPENING_TICKS);
            WarpEntry entry = WarpEntryClose.getEntry();
            if (entry != null) flyIntoWormhole(entry);
            else advance(player);
        }
        float ticksUntilWhite = whiteOutRate > 0 ? whiteOutDelay + (1f - flash) / whiteOutRate : -1f;
        WarpEntryClose.tick(ticks, ticksUntilWhite);
        recordTrail();
        if (!isOpening() && !WarpEntryClose.isPlaying()) watchNextWormhole();
    }

    private static void moveStreaks() {
        for (RideStreak streak : STREAKS) streak.move(speed, RANDOM);
    }

    private static void recordTrail() {
        System.arraycopy(TRAIL_X, 0, TRAIL_X, 1, TRAIL_LENGTH - 1);
        System.arraycopy(TRAIL_Y, 0, TRAIL_Y, 1, TRAIL_LENGTH - 1);
        System.arraycopy(TRAIL_PROGRESS, 0, TRAIL_PROGRESS, 1, TRAIL_LENGTH - 1);
        TRAIL_X[0] = offX;
        TRAIL_Y[0] = offY;
        TRAIL_PROGRESS[0] = progress - getOpeningDistance(ticks + 1);
    }

    private static void flyIntoWormhole(WarpEntry entry) {
        prevProgress = entry.getProgress(ticks);
        progress = entry.getProgress(ticks + 1);
        prevOffX = entry.getOffX(ticks);
        prevOffY = entry.getOffY(ticks);
        offX = entry.getOffX(ticks + 1);
        offY = entry.getOffY(ticks + 1);
        steering.setVelocity(offX - prevOffX, offY - prevOffY);
        prevRoll = entry.getRoll(ticks);
        roll = entry.getRoll(ticks + 1);
        speed = (float) (progress - prevProgress);
        addWarpDistance();
    }

    private static void addWarpDistance() {
        warpDistance = Math.min(WarpTunnel.MAX_WARP_DISTANCE, warpDistance + layout.getWarpDistance(speed));
    }

    private static void advance(LocalPlayer player) {
        RideSteering.Move move = new RideSteering.Move(offX, offY, speed);
        if (passenger) move = steering.follow(move, progress);
        else move = steering.steer(player, layout, move, progress, ticks);
        offX = move.offX();
        offY = move.offY();
        speed = move.speed();
        roll = Mth.lerp(0.12f, roll, Mth.clamp(-steering.getVelX() * 22f, -20f, 20f));
        progress += speed;
        addWarpDistance();
        collectGoldRings();
        passWormholes();
    }

    private static void collectGoldRings() {
        while (WarpTunnel.goldRingPassedAt(seed, nextGoldRing) <= progress) {
            WarpTunnel.GoldRing ring = WarpTunnel.goldRing(seed, nextGoldRing);
            nextGoldRing++;
            if (ring == null || !WarpTunnel.touches(ring, offX, offY)) continue;
            steering.collectRing(ticks);
            COLLECTED_RINGS.put(ring.index(), ticks);
            // Volume can't go over 1 but playing it twice is louder
            play(STAT_UP, 1f, 1f);
            play(STAT_UP, 1f, 1f);
        }
    }

    private static void passWormholes() {
        while (layout.getWormhole(nextWormhole).distance() <= progress) {
            WarpTunnel.Wormhole hole = layout.getWormhole(nextWormhole);
            nextWormhole++;
            if (layout.isUncharted(hole.index()) || WarpTunnel.touches(hole, offX, offY)) {
                touch(hole);
            } else if (Mth.square(hole.x() - offX) + Mth.square(hole.y() - offY) < NEAR_MISS * NEAR_MISS) {
                play(SoundEvents.ENDER_DRAGON_FLAP, 1.7f, 0.5f);
            }
        }
    }

    private static void touch(WarpTunnel.Wormhole hole) {
        TOUCHED.put(hole.index(), ticks);
        WarpEntry entry = createEntry(hole);
        WarpEntryCamera.enter(entry);
        WarpEntryClose.start(entry);
        play(SoundEvents.BEACON_POWER_SELECT, 1.5f + 0.1f * hole.rings(), 1f);
        play(SoundEvents.AMETHYST_BLOCK_CHIME, 0.8f, 1f);
    }

    private static WarpEntry createEntry(WarpTunnel.Wormhole hole) {
        double moved = progress - prevProgress;
        float hitAt = 1f;
        if (moved > 0) hitAt = (float) Mth.clamp((hole.distance() - prevProgress) / moved, 0, 1);
        return new WarpEntry(hole.index(), ticks + hitAt, hole.distance(), (float) moved,
                new WarpEntry.Spring(hole.x(), Mth.lerp(hitAt, prevOffX, offX), offX - prevOffX),
                new WarpEntry.Spring(hole.y(), Mth.lerp(hitAt, prevOffY, offY), offY - prevOffY),
                new WarpEntry.Spring(0, Mth.lerp(hitAt, prevRoll, roll), roll - prevRoll));
    }

    private static void watchNextWormhole() {
        WarpTunnel.Wormhole hole = layout.getWormhole(nextWormhole);
        float ticksLeft = (float) (hole.distance() - progress) / Math.max(speed, 0.1f);
        if (ticksLeft > WarpEntryCamera.LEAD_TICKS) return;
        boolean pulledIn = layout.isUncharted(hole.index()) || !passenger && steering.isDraggedTo(nextWormhole);
        if (pulledIn || !steering.canStillMiss(hole, offX, offY, ticksLeft, passenger)) {
            WarpEntryCamera.approach(ticks, ticks + 1 + ticksLeft);
        }
    }

    private static void seedStreaks(RandomSource random) {
        STREAKS.clear();
        for (int i = 0; i < STREAK_COUNT; i++) STREAKS.add(RideStreak.createAnywhere(random));
    }

    static void play(SoundEvent sound, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
    }
}
