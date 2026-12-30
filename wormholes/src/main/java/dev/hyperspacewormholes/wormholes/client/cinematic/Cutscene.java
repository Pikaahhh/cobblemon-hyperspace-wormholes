package dev.hyperspacewormholes.wormholes.client.cinematic;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.hyperspacewormholes.wormholes.client.cinematic.CinematicScene.Sample;
import net.minecraft.client.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

abstract class Cutscene {
    record View(Vec3 pos, float yaw, float pitch, float roll, double fov, Vec3 subject) {
        View movedTo(Vec3 newPos) {
            return new View(newPos, yaw, pitch, roll, fov, subject);
        }
    }

    static final int FRAMES_PER_SECOND = 30;
    static final float FRAMES_PER_TICK = 1.5f;
    private static final int FADE_BACK = 12;

    final Fx.NecrozmaMotion motion = new Fx.NecrozmaMotion();
    boolean playing;
    boolean closeUp;
    CinematicScene scene;
    float sizeFactor = 1;
    double cachedFrame = -1;
    private View cachedView;
    private int entityId = -1;
    private int fadeAge = -1;
    private boolean labelWasHidden;
    private CameraType previousView;

    abstract double frame(float partialTick);
    abstract void tickScene(@Nullable PokemonEntity necrozma);
    abstract boolean isOver();
    abstract void releaseNecrozma(PokemonEntity necrozma);
    abstract void onFinished();
    abstract View getCameraView(double frame);
    abstract void drawScreen(GuiGraphics g, double frame);

    static @Nullable PokemonEntity findNecrozma(int entityId) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != null && level.getEntity(entityId) instanceof PokemonEntity necrozma) return necrozma;
        return null;
    }

    static float getSizeFactor(PokemonEntity necrozma) {
        return Mth.clamp(necrozma.getPokemon().getScaleModifier(), 0.25f, 4f);
    }

    void begin(PokemonEntity necrozma, CinematicScene loaded) {
        if (playing) finish();
        Options options = Minecraft.getInstance().options;
        previousView = options.getCameraType();
        options.setCameraType(CameraType.THIRD_PERSON_BACK);
        scene = loaded;
        playing = true;
        entityId = necrozma.getId();
        sizeFactor = getSizeFactor(necrozma);
        labelWasHidden = necrozma.getEntityData().get(PokemonEntity.getHIDE_LABEL());
        cachedFrame = -1;
        fadeAge = -1;
    }

    private void finish() {
        PokemonEntity necrozma = findNecrozma(entityId);
        if (necrozma != null) {
            motion.stop(necrozma);
            necrozma.getEntityData().set(PokemonEntity.getHIDE_LABEL(), labelWasHidden);
            releaseNecrozma(necrozma);
        }
        onFinished();
        Minecraft.getInstance().options.setCameraType(previousView);
        playing = false;
        closeUp = false;
    }

    void stop() {
        if (playing) finish();
        fadeAge = -1;
    }

    void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            stop();
            return;
        }
        if (mc.isPaused()) return;
        if (fadeAge >= 0) fadeAge++;
        if (fadeAge > FADE_BACK) fadeAge = -1;
        if (!playing) return;

        PokemonEntity necrozma = findNecrozma(entityId);
        if (necrozma != null) necrozma.getEntityData().set(PokemonEntity.getHIDE_LABEL(), true);
        tickScene(necrozma);
        if (!isOver()) return;
        finish();
        fadeAge = 0;
    }

    // Sets where it was last tick too, or the game would slide it over from its old place
    static void moveNecrozma(PokemonEntity necrozma, Vec3 from, Vec3 to, float fromYaw, float toYaw) {
        necrozma.setPos(to);
        necrozma.xo = from.x;
        necrozma.yo = from.y;
        necrozma.zo = from.z;
        necrozma.yRotO = fromYaw;
        necrozma.yBodyRotO = fromYaw;
        necrozma.yHeadRotO = fromYaw;
        necrozma.setYRot(toYaw);
        necrozma.setYBodyRot(toYaw);
        necrozma.setYHeadRot(toYaw);
    }

    boolean isOnScreen() {
        return playing || fadeAge >= 0;
    }

    boolean isFor(Entity entity) {
        return playing && entity.getId() == entityId;
    }

    static Vec3 getCameraPos(Sample sample, Vec3 base, float yaw, double scale) {
        double cos = Math.cos(yaw * Mth.DEG_TO_RAD);
        double sin = Math.sin(yaw * Mth.DEG_TO_RAD);
        double x = sample.x() * scale;
        double z = sample.z() * scale;
        return base.add(x * cos - z * sin, sample.y() * scale, x * sin + z * cos);
    }

    @Nullable double[] camera(float partialTick) {
        if (!playing || Minecraft.getInstance().level == null) return null;
        double frame = frame(partialTick);
        if (frame != cachedFrame) cachedView = getCameraView(frame);
        cachedFrame = frame;
        Vec3 pos = cachedView.pos;
        return new double[]{pos.x, pos.y, pos.z, cachedView.yaw, cachedView.pitch, cachedView.roll, cachedView.fov};
    }

    boolean renderHud(GuiGraphics g, DeltaTracker delta) {
        float partialTick = delta.getGameTimeDeltaPartialTick(false);
        if (playing) drawScreen(g, frame(partialTick));
        else if (fadeAge >= 0) Fx.tintScreen(g, 1 - (fadeAge + partialTick) / FADE_BACK, 0x000000);
        return isOnScreen();
    }
}
