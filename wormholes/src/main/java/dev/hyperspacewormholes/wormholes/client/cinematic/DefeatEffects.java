package dev.hyperspacewormholes.wormholes.client.cinematic;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.particles.*;
import net.minecraft.util.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

final class DefeatEffects {
    private static final String DIM_ASPECT = "ultra-dim-";
    private static final int[] DIM_FRAMES = {92, 106, 120};
    private static final int LAND_FRAME = 86;
    private static final int SHAKE_FRAMES = 16;
    private static int dimStage;
    private static boolean hasLanded;
    private static float size = 1;
    private static SoundInstance music;

    static void start(PokemonEntity necrozma, float sizeFactor) {
        size = sizeFactor;
        dimStage = 0;
        hasLanded = false;
        setDimStage(necrozma, 0);
        music = Fx.playMusic("usum.necrozma_defeat");
    }

    static void updateDim(PokemonEntity necrozma, double frame) {
        int stage = 0;
        for (int dimFrame : DIM_FRAMES) {
            if (frame >= dimFrame) stage++;
        }
        if (stage != dimStage) setDimStage(necrozma, stage);
        dimStage = stage;
    }

    static void tick(double frame, Vec3 floor) {
        if (hasLanded || frame < LAND_FRAME) return;
        hasLanded = true;
        spawnDust(Minecraft.getInstance().level, floor);
    }

    private static void spawnDust(ClientLevel level, Vec3 floor) {
        RandomSource random = level.getRandom();
        for (int i = 0; i < 70; i++) {
            ParticleOptions type = i % 3 == 0 ? ParticleTypes.POOF : ParticleTypes.CLOUD;
            double angle = random.nextDouble() * Mth.TWO_PI;
            double distance = (1 + random.nextDouble() * 5) * size;
            double cos = Math.cos(angle);
            double sin = Math.sin(angle);
            level.addParticle(type, floor.x + cos * distance, floor.y + 0.3, floor.z + sin * distance,
                    cos * 0.12, 0.03 + random.nextDouble() * 0.05, sin * 0.12);
        }
    }

    static void stop() {
        Minecraft mc = Minecraft.getInstance();
        mc.getSoundManager().stop(music);
        if (mc.level == null) return;
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (entity instanceof PokemonEntity pokemon) setDimStage(pokemon, 0);
        }
    }

    private static void setDimStage(PokemonEntity necrozma, int stage) {
        Set<String> aspects = necrozma.getEntityData().get(PokemonEntity.getASPECTS());
        Set<String> next = new HashSet<>(aspects);
        next.removeIf(aspect -> aspect.startsWith(DIM_ASPECT));
        if (stage > 0 && next.contains("ultra-fusion")) next.add(DIM_ASPECT + stage);
        if (!next.equals(aspects)) necrozma.getEntityData().set(PokemonEntity.getASPECTS(), next);
    }

    static Vec3 getShake(double frame) {
        double sinceLanding = frame - LAND_FRAME;
        if (sinceLanding < 0 || sinceLanding > SHAKE_FRAMES) return Vec3.ZERO;
        double strength = 0.14 * size * (1 - sinceLanding / SHAKE_FRAMES);
        double x = Math.sin(frame * 2.3) * strength;
        double y = Math.cos(frame * 3.1) * strength;
        double z = Math.sin(frame * 1.7 + 2) * strength;
        return new Vec3(x, y, z);
    }

    static void drawScreen(GuiGraphics g, double frame) {
        int end = NecrozmaDefeat.END;
        Fx.tintScreen(g, 1 - Fx.ramp(frame, 0, 8), 0x000000);
        Fx.tintScreen(g, Fx.ramp(frame, end - 10, end), 0x000000);
    }
}
