package dev.hyperspacewormholes.wormholes.client;

import dev.hyperspacewormholes.wormholes.client.cinematic.UltraBurstCinematic;
import dev.hyperspacewormholes.wormholes.network.UltraBurstPayload;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.*;
import net.minecraft.util.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

public final class UltraBurstScene {
    private static final int FLASH_IN = 20, FLASH_OUT = 24;
    private static final int HOLD = 4;
    private static final int BURST_PARTICLES = 80;
    private static int entityId = -1;
    private static int total;
    private static int age = -1;
    private static Vec3 centre = Vec3.ZERO;

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(UltraBurstScene::tick);
        HudRenderCallback.EVENT.register(UltraBurstScene::render);
        WormholesClient.onDisconnect(() -> age = -1);
    }

    public static void start(UltraBurstPayload payload) {
        if (UltraBurstCinematic.play(payload.entityId())) return;
        entityId = payload.entityId();
        total = payload.ticks();
        age = 0;
        followNecrozma(Minecraft.getInstance().level);
    }

    private static void followNecrozma(ClientLevel level) {
        Entity entity = level.getEntity(entityId);
        if (entity != null) centre = entity.position().add(0, entity.getBbHeight() * 0.55, 0);
    }

    private static void tick(Minecraft mc) {
        ClientLevel level = mc.level;
        if (age < 0 || level == null || mc.isPaused()) return;
        age++;
        if (age > total + HOLD + FLASH_OUT) {
            age = -1;
            return;
        }
        followNecrozma(level);
        if (age > total) return;
        float t = age / (float) total;
        gatherLight(level, (int) (2 + 10 * t));
        addSpinningSparks(level, t);

        if (age == 1) playSound(level, SoundEvents.BEACON_POWER_SELECT, 2f, 0.5f);
        if (age == total * 2 / 5) playSound(level, SoundEvents.BEACON_AMBIENT, 3f, 0.7f);
        if (age == total - FLASH_IN) playSound(level, SoundEvents.BEACON_ACTIVATE, 3f, 1.4f);
        if (age == total) burst(level);
    }

    private static void gatherLight(ClientLevel level, int particles) {
        RandomSource random = level.getRandom();
        for (int i = 0; i < particles; i++) {
            double yaw = random.nextDouble() * Math.PI * 2;
            double pitch = (random.nextDouble() - 0.5) * Math.PI;
            double radius = 5 + random.nextDouble() * 4;
            Vec3 from = centre.add(Math.cos(yaw) * Math.cos(pitch) * radius, Math.sin(pitch) * radius,
                    Math.sin(yaw) * Math.cos(pitch) * radius);
            Vec3 speed = centre.subtract(from).scale(0.09);
            level.addParticle(ParticleTypes.END_ROD, from.x, from.y, from.z, speed.x, speed.y, speed.z);
        }
    }

    private static void addSpinningSparks(ClientLevel level, float t) {
        double radius = 3.2 * (1 - 0.6 * t);
        for (int i = 0; i < 3; i++) {
            double angle = age * (0.15 + 0.5 * t) + i * Math.PI * 2 / 3;
            level.addParticle(ParticleTypes.ELECTRIC_SPARK, centre.x + Math.cos(angle) * radius,
                    centre.y + Math.sin(age * 0.2 + i) * 1.2, centre.z + Math.sin(angle) * radius, 0, 0.02, 0);
        }
    }

    private static void burst(ClientLevel level) {
        playSound(level, SoundEvents.TOTEM_USE, 2f, 1.2f);
        for (int i = 0; i < BURST_PARTICLES; i++) {
            double angle = i * Math.PI * 2 / BURST_PARTICLES;
            level.addParticle(ParticleTypes.END_ROD, centre.x, centre.y, centre.z,
                    Math.cos(angle) * 0.6, (i % 5 - 2) * 0.12, Math.sin(angle) * 0.6);
        }
    }

    private static void playSound(ClientLevel level, SoundEvent event, float volume, float pitch) {
        level.playLocalSound(centre.x, centre.y, centre.z, event, SoundSource.NEUTRAL, volume, pitch, false);
    }

    private static void render(GuiGraphics g, DeltaTracker delta) {
        if (age < 0) return;
        float time = age + delta.getGameTimeDeltaPartialTick(false);
        float white = 1 - (time - total - HOLD) / FLASH_OUT;
        if (time < total) white = (time - (total - FLASH_IN)) / FLASH_IN;
        white = Mth.clamp(white, 0, 1);
        if (white > 0) g.fill(0, 0, g.guiWidth(), g.guiHeight(), ((int) (white * 255) << 24) | 0xFFFFFF);
    }
}
