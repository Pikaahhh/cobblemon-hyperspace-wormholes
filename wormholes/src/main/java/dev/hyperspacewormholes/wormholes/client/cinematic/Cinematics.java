package dev.hyperspacewormholes.wormholes.client.cinematic;

import com.cobblemon.mod.common.client.render.models.blockbench.*;
import dev.hyperspacewormholes.wormholes.client.AfterShaders;
import dev.hyperspacewormholes.wormholes.client.ShaderPacks;
import dev.hyperspacewormholes.wormholes.client.WormholesClient;
import dev.hyperspacewormholes.wormholes.network.NecrozmaScenePayload;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.*;
import net.minecraft.client.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;

public final class Cinematics {
    private static final UltraBurstCinematic BURST = UltraBurstCinematic.SCENE;
    private static final NecrozmaSceneCinematic FIGHT = NecrozmaSceneCinematic.SCENE;

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            BURST.tick();
            FIGHT.tick();
            UltraAura.tick();
        });
        WorldRenderEvents.LAST.register(context -> {
            if (!ShaderPacks.isInUse()) draw(context);
        });
        AfterShaders.register(Cinematics::draw);
        WormholesClient.onDisconnect(() -> {
            BURST.stop();
            FIGHT.stop();
        });
    }

    private static void draw(WorldRenderContext context) {
        float partialTick = context.tickCounter().getGameTimeDeltaPartialTick(false);
        if (BURST.playing) UltraBurstEffects.draw(context, BURST, BURST.frame(partialTick));
        if (FIGHT.playing) FIGHT.draw(context, partialTick);
        UltraAura.draw(context, partialTick);
    }

    public static void receive(NecrozmaScenePayload payload) {
        FIGHT.play(payload);
    }

    public static boolean isPlaying() {
        return BURST.playing || FIGHT.playing;
    }

    public static boolean isShowing() {
        return BURST.isOnScreen() || FIGHT.isOnScreen();
    }

    public static boolean isBoss(Entity entity) {
        return BURST.isFor(entity) || FIGHT.isFor(entity);
    }

    public static boolean hides(Entity entity) {
        return BURST.hides(entity) || FIGHT.hides(entity);
    }

    public static @Nullable double[] camera(float partialTick) {
        if (BURST.playing) return BURST.camera(partialTick);
        return FIGHT.camera(partialTick);
    }

    public static boolean renderHud(GuiGraphics g, DeltaTracker delta) {
        // One | on purpose, both of them have to draw
        return BURST.renderHud(g, delta) | FIGHT.renderHud(g, delta);
    }

    public static void trackModel(Entity entity, PosableModel model, PosableState state) {
        BURST.trackDome(entity, model, state);
        UltraAura.trackBody(entity, model, state);
    }
}
