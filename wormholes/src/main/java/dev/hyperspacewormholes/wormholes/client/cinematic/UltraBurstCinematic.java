package dev.hyperspacewormholes.wormholes.client.cinematic;

import com.cobblemon.mod.common.client.render.models.blockbench.*;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.hyperspacewormholes.wormholes.zmove.BurnsSkyTimeline;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

public final class UltraBurstCinematic extends Cutscene {
    record Key(double frame, double value) {}
    private record Shape(double domeBack, double domeUp, double domeRadius, double headForward, double headUp) {}

    static final UltraBurstCinematic SCENE = new UltraBurstCinematic();
    static final int CORE_GONE_FRAME = 300;
    static final int HIDE_PLAYER_FROM = 454;
    private static final int FLASH_FROM = 284;
    private static final int FLASH_TO = 400;
    private static final int HIDE_PLAYER_TO = 568;
    private static final int ULTRA_FROM = 300;
    private static final double CLOSE_UP_RANGE = 14;
    private static final Shape DUSK = new Shape(0.24, 2.38, 4.6, 2, 3.27);
    private static final Shape DAWN = new Shape(-0.32, 3.08, 7.45, -0.1, 4.65);
    private static final Key[] HOVER_KEYS = {new Key(370, -2.6), new Key(480, -1.8), new Key(580, 8), new Key(698, 1.5)};
    private static final String CORE_ASPECT = "ultra-burst-core";

    Vec3 bossPos = Vec3.ZERO;
    Vec3 corePos = Vec3.ZERO;
    Vec3 coreAxis = Vec3.ZERO;
    float bossHeight = 4;
    Vec3 playerPos = Vec3.ZERO;
    float playerYaw;
    boolean isDawn;
    private final UltraBurstCamera cameraPath = new UltraBurstCamera(this);
    private int age;
    private Shape shape = DUSK;
    private float bossYaw;
    private @Nullable Vec3 trackedDome;
    private SoundInstance music;

    public static boolean isPlaying() {
        return SCENE.playing;
    }

    public static boolean isShowing() {
        return SCENE.isOnScreen();
    }

    public static boolean isBoss(Entity entity) {
        return SCENE.isFor(entity);
    }

    public static boolean play(int bossId) {
        PokemonEntity necrozma = findNecrozma(bossId);
        if (necrozma == null) return false;
        boolean isDawn = necrozma.getPokemon().getAspects().contains("dawn-fusion");
        CinematicScene loaded = CinematicScene.load(isDawn ? "ultra_burst_dawn" : "ultra_burst_dusk");
        if (loaded == null) return false;
        NecrozmaSceneCinematic.SCENE.stop();
        SCENE.begin(necrozma, loaded);
        SCENE.start(necrozma, isDawn);
        return true;
    }

    private void start(PokemonEntity necrozma, boolean isDawn) {
        Minecraft mc = Minecraft.getInstance();
        this.isDawn = isDawn;
        shape = isDawn ? DAWN : DUSK;
        bossPos = necrozma.position();
        bossHeight = necrozma.getBbHeight();
        trackedDome = null;
        coreAxis = Vec3.ZERO;
        playerPos = findNearestPlayer(mc).position();
        playerYaw = UltraBurstCamera.getYawTo(playerPos, bossPos);
        cameraPath.reset();
        age = 0;
        bossYaw = getBossYaw(0);
        poseNecrozma(necrozma, bossPos, bossPos, bossYaw, bossYaw);

        UltraBurstEffects.start(isDawn);
        mc.getSoundManager().stop(null, SoundSource.MUSIC);
        music = Fx.playMusic("music.ultra_burst");
    }

    private Player findNearestPlayer(Minecraft mc) {
        return mc.level.players().stream()
                .filter(player -> !player.isSpectator())
                .min(Comparator.comparingDouble(player -> player.distanceToSqr(bossPos)))
                .orElse(mc.player);
    }

    private static void poseNecrozma(PokemonEntity necrozma, Vec3 from, Vec3 to, float fromYaw, float toYaw) {
        moveNecrozma(necrozma, from, to, fromYaw, toYaw);
        necrozma.setXRot(0);
        necrozma.xRotO = 0;
    }

    float getBossYaw(double frame) {
        if (frame < CORE_GONE_FRAME) return playerYaw + 180;
        return playerYaw + scene.getSample(frame, false).necrozmaYaw();
    }

    Vec3 getDomePos(float yaw, double up) {
        double angle = yaw * Mth.DEG_TO_RAD;
        double back = shape.domeBack * sizeFactor;
        return bossPos.add(Math.sin(angle) * back, up, -Math.cos(angle) * back);
    }

    Vec3 domeCentre() {
        if (trackedDome != null) return trackedDome;
        return getDomePos(bossYaw, shape.domeUp * sizeFactor);
    }

    double getDomeRadius() {
        return shape.domeRadius * sizeFactor;
    }

    Vec3 getHeadTop() {
        double angle = bossYaw * Mth.DEG_TO_RAD;
        double forward = shape.headForward * sizeFactor;
        return bossPos.add(-Math.sin(angle) * forward, shape.headUp * sizeFactor, Math.cos(angle) * forward);
    }

    void trackDome(Entity entity, PosableModel model, PosableState state) {
        if (!isFor(entity) || frame(0) >= CORE_GONE_FRAME) return;
        Vector3f lowest = new Vector3f(Float.MAX_VALUE);
        Vector3f highest = new Vector3f(-Float.MAX_VALUE);
        Vector3f coreBottom = new Vector3f();
        Vector3f coreTop = new Vector3f();
        Vector3f corner = new Vector3f();
        float[] longest = {0};
        Fx.forEachCube(model, state, (pose, cube, isCore) -> {
            if (!isCore) {
                addCorners(pose, cube, corner, lowest, highest);
                return;
            }
            float length = cube.maxY - cube.minY;
            if (length <= longest[0]) return;
            longest[0] = length;
            float x = (cube.minX + cube.maxX) / 32f;
            float z = (cube.minZ + cube.maxZ) / 32f;
            pose.transformPosition(x, cube.minY / 16f, z, coreBottom);
            pose.transformPosition(x, cube.maxY / 16f, z, coreTop);
        });

        Vec3 pos = entity.getPosition(state.getPartialTicks());
        if (longest[0] > 0) {
            corePos = pos.add(getMiddle(coreBottom, coreTop));
            coreAxis = new Vec3(coreTop.sub(coreBottom));
        }
        if (lowest.x <= highest.x) trackedDome = pos.add(getMiddle(lowest, highest));
    }

    private static void addCorners(Matrix4f pose, ModelPart.Cube cube, Vector3f corner, Vector3f lowest, Vector3f highest) {
        for (int i = 0; i < 8; i++) {
            float x = (i & 1) == 0 ? cube.minX : cube.maxX;
            float y = (i & 2) == 0 ? cube.minY : cube.maxY;
            float z = (i & 4) == 0 ? cube.minZ : cube.maxZ;
            pose.transformPosition(x / 16f, y / 16f, z / 16f, corner);
            lowest.min(corner);
            highest.max(corner);
        }
    }

    private static Vec3 getMiddle(Vector3f from, Vector3f to) {
        return new Vec3((from.x + to.x) / 2, (from.y + to.y) / 2, (from.z + to.z) / 2);
    }

    boolean hides(Entity entity) {
        if (!playing) return false;
        double frame = frame(0);
        if (entity instanceof Player) return closeUp || frame >= HIDE_PLAYER_FROM && frame < HIDE_PLAYER_TO;
        if (!(entity instanceof PokemonEntity)) return false;
        return !isFor(entity) || frame >= FLASH_FROM && frame < FLASH_TO;
    }

    @Override
    double frame(float partialTick) {
        return (age + partialTick) * FRAMES_PER_TICK;
    }

    @Override
    boolean isOver() {
        return frame(0) > scene.frames;
    }

    @Override
    void tickScene(@Nullable PokemonEntity necrozma) {
        age++;
        double now = frame(0);
        double next = frame(1);
        boolean cut = scene.getShot(next) != scene.getShot(now);
        bossYaw = getBossYaw(now);
        if (necrozma != null) {
            bossHeight = necrozma.getBbHeight();
            Vec3 from = bossPos.add(0, getHover(now) * sizeFactor, 0);
            Vec3 to = bossPos.add(0, getHover(next) * sizeFactor, 0);
            if (cut) poseNecrozma(necrozma, to, to, getBossYaw(next), getBossYaw(next));
            else poseNecrozma(necrozma, from, to, bossYaw, getBossYaw(next));
            setCoreVisible(necrozma, now < CORE_GONE_FRAME);
            animate(necrozma, now);
        }
        UltraBurstEffects.tick(now, bossPos, bossHeight, domeCentre());
    }

    private void animate(PokemonEntity necrozma, double frame) {
        Set<String> aspects = necrozma.getPokemon().getAspects();
        float seconds = (float) (frame / FRAMES_PER_SECOND);
        float sinceUltra = (float) ((frame - ULTRA_FROM) / FRAMES_PER_SECOND);
        if (aspects.contains("ultra-fusion")) motion.play(necrozma, isDawn ? "ultra_dawn" : "ultra", sinceUltra, false);
        else if (aspects.contains("dusk-fusion")) motion.play(necrozma, "dusk", seconds, false);
        else if (aspects.contains("dawn-fusion")) motion.play(necrozma, "dawn", seconds, false);
    }

    private static void setCoreVisible(PokemonEntity necrozma, boolean visible) {
        Set<String> aspects = necrozma.getEntityData().get(PokemonEntity.getASPECTS());
        Set<String> next = new HashSet<>(aspects);
        boolean isFused = aspects.contains("dusk-fusion") || aspects.contains("dawn-fusion");
        if (visible && isFused) next.add(CORE_ASPECT);
        else next.remove(CORE_ASPECT);
        if (!next.equals(aspects)) necrozma.getEntityData().set(PokemonEntity.getASPECTS(), next);
    }

    @Override
    void releaseNecrozma(PokemonEntity necrozma) {
        setCoreVisible(necrozma, false);
        poseNecrozma(necrozma, bossPos, bossPos, playerYaw + 180, playerYaw + 180);
    }

    @Override
    void onFinished() {
        Minecraft.getInstance().getSoundManager().stop(music);
    }

    double getHover(double frame) {
        if (frame < HOVER_KEYS[0].frame) return scene.getHover(frame);
        return easeKeys(HOVER_KEYS, frame);
    }

    static double easeKeys(Key[] keys, double frame) {
        double value = keys[0].value;
        for (int i = 1; i < keys.length && frame > keys[i - 1].frame; i++) {
            Key from = keys[i - 1];
            Key to = keys[i];
            double t = Math.min(1, (frame - from.frame) / (to.frame - from.frame));
            value = Mth.lerp(BurnsSkyTimeline.smooth(t), from.value, to.value);
        }
        return value;
    }

    @Override
    View getCameraView(double frame) {
        View view = cameraPath.getView(frame);
        closeUp = !scene.onPlayer(frame) && view.pos().distanceTo(view.subject()) < CLOSE_UP_RANGE;
        return view;
    }

    @Override
    void drawScreen(GuiGraphics g, double frame) {
        UltraBurstEffects.drawScreen(g, frame);
    }
}
