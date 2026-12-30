package dev.hyperspacewormholes.wormholes.client;

import com.cobblemon.mod.common.client.render.models.blockbench.*;
import com.cobblemon.mod.common.client.render.models.blockbench.animation.PrimaryAnimation;
import com.cobblemon.mod.common.client.render.models.blockbench.bedrock.animation.*;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.hyperspacewormholes.wormholes.client.burnssky.*;
import dev.hyperspacewormholes.wormholes.client.render.OwnPass;
import dev.hyperspacewormholes.wormholes.network.*;
import dev.hyperspacewormholes.wormholes.zmove.BurnsSkyTimeline;
import java.util.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.*;
import net.fabricmc.fabric.api.client.rendering.v1.*;
import net.minecraft.client.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

public final class BurnsSkyClient {
    private static final double SHAKE_RANGE = 64, SHAKE_FADE_FROM = 40;
    private static final float SHAKE_DEGREES = 0.06f;
    private static final float MOTION_FADE_IN = 0.01f;
    private static final BurnsSkyTimeline.ScreenFlash LAST_FLASH = BurnsSkyTimeline.LAST_FLASH;
    private static final String MOTIONS = "necrozma_burns_sky";

    private static final Map<Integer, BurnsSkyRun> RUNS = new HashMap<>();
    private static final OwnPass PASS = new OwnPass();
    private static final Matrix4f VIEW = new Matrix4f();
    private static final Matrix4f PROJECTION = new Matrix4f();
    private static Vec3 viewCamera = Vec3.ZERO;

    public static Map<Integer, BurnsSkyRun> runs() {
        return RUNS;
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(BurnsSkyPayload.TYPE, (payload, context) -> start(payload));
        ClientPlayNetworking.registerGlobalReceiver(BurnsSkyStopPayload.TYPE, (payload, context) -> RUNS.remove(payload.userId()));
        ClientTickEvents.END_CLIENT_TICK.register(BurnsSkyClient::tick);
        AfterShaders.register(BurnsSkyClient::renderWorld);
        WorldRenderEvents.LAST.register(context -> {
            if (!ShaderPacks.isInUse()) renderWorld(context);
        });
        HudRenderCallback.EVENT.register(BurnsSkyClient::renderHud);
        WormholesClient.onDisconnect(() -> RUNS.clear());
    }

    private static void start(BurnsSkyPayload payload) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        boolean animated = playAnimation(level.getEntity(payload.userId()));
        RUNS.put(payload.userId(), new BurnsSkyRun(payload, level.getGameTime(), animated));
    }

    private static boolean playAnimation(@Nullable Entity user) {
        if (!(user instanceof PokemonEntity pokemon) || !(pokemon.getDelegate() instanceof PosableState state)) return false;
        BedrockAnimation animation =
                BedrockAnimationRepository.INSTANCE.getAnimationOrNull(MOTIONS, "animation." + MOTIONS + ".ultra");
        if (animation == null) return false;

        float fadeFrom = (float) LAST_FLASH.full() / BurnsSkyTimeline.END;
        float fadeEnd = (float) LAST_FLASH.fadeStart() / BurnsSkyTimeline.END;
        state.addPrimaryAnimation(new PrimaryAnimation(new BedrockActiveAnimation(animation), t -> {
            float fadeIn = t / MOTION_FADE_IN;
            float fadeOut = (fadeEnd - t) / (fadeEnd - fadeFrom);
            return Mth.clamp(Math.min(fadeIn, fadeOut), 0f, 1f);
        }, Set.of(), true));
        return true;
    }

    private static void tick(Minecraft mc) {
        if (mc.level == null) RUNS.clear();
        RUNS.values().removeIf(SkyShade::isOver);
    }

    public static float getHeadLift(Entity entity, float partialTick) {
        BurnsSkyRun run = RUNS.get(entity.getId());
        if (run == null) return 0f;
        return run.getHeadLift(partialTick);
    }

    public static void trackMouth(Entity entity, PosableModel model, PosableState state) {
        BurnsSkyRun run = RUNS.get(entity.getId());
        if (run != null) run.trackMouth(entity, model, state);
    }

    public static @Nullable float[] getShake(float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        StrongestShake strongest = new StrongestShake();
        for (BurnsSkyRun run : RUNS.values()) {
            double distance = mc.player.getEyePosition(partialTick).distanceTo(run.getBattleCentre());
            double age = run.getAge(partialTick);
            if (distance > SHAKE_RANGE) continue;
            double near = distance < SHAKE_FADE_FROM ? 1 : (SHAKE_RANGE - distance) / (SHAKE_RANGE - SHAKE_FADE_FROM);
            long seed = run.payload.userId();
            for (BurnsSkyTimeline.Shake shake : BurnsSkyTimeline.SHAKES) {
                if (!shake.isActive(age)) continue;
                strongest.add((float) (shake.getStrength(age) * near), shake.speed(), seed * 31, (seed + 1) * 31);
            }
        }
        return strongest.getTurn(mc.level.getGameTime() + (double) partialTick, SHAKE_DEGREES);
    }

    private static void renderWorld(WorldRenderContext context) {
        viewCamera = context.camera().getPosition();
        if (RUNS.isEmpty()) return;
        VIEW.set(context.positionMatrix());
        PROJECTION.set(context.projectionMatrix());
        Minecraft mc = Minecraft.getInstance();
        float partialTick = context.tickCounter().getGameTimeDeltaPartialTick(false);
        RUNS.values().forEach(run -> run.rememberRelease(mc, partialTick));
        EffectDrawer draw = new EffectDrawer(PASS, VIEW, PROJECTION, viewCamera);
        SkyShade.draw(draw, mc, RUNS.values(), partialTick);
        for (BurnsSkyRun run : RUNS.values()) {
            if (run.isInRange(viewCamera)) BurnsSkyEffects.draw(draw, mc, run, run.getAge(partialTick), partialTick);
        }
        PASS.draw();
    }

    private static void renderHud(GuiGraphics graphics, DeltaTracker delta) {
        if (Minecraft.getInstance().options.hideGui) return;
        float strongest = 0;
        int colour = 0xFFFFFF;
        for (BurnsSkyRun run : RUNS.values()) {
            if (!run.isInRange(viewCamera)) continue;
            double age = run.getAge(delta.getGameTimeDeltaPartialTick(false));
            for (BurnsSkyTimeline.ScreenFlash flash : BurnsSkyTimeline.FLASHES) {
                float strength = (float) flash.getStrength(age);
                if (strength <= strongest) continue;
                strongest = strength;
                colour = flash.colour();
            }
        }
        if (strongest <= 0.01f) return;
        int alpha = (int) (strongest * 255) << 24;
        graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), alpha | colour);
    }
}
