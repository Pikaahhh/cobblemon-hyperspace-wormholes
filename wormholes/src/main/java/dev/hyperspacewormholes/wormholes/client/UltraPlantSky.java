package dev.hyperspacewormholes.wormholes.client;

import java.util.Arrays;
import net.minecraft.client.*;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import static dev.hyperspacewormholes.wormholes.client.render.Draw.toRgb;

public final class UltraPlantSky {
    private static final float[] ELEVATIONS = {-90, 0, 10, 35, 90};
    private static final float[] FLASH_COLOUR = toRgb(0x7090B8);
    private static final float[][] COLOURS = {toRgb(0x22486B), toRgb(0x173253), toRgb(0x0E223E)};
    private static final float[][] FLASH_COLOURS = Arrays.stream(COLOURS).map(UltraPlantSky::mixFlash).toArray(float[][]::new);

    private static float[] mixFlash(float[] colour) {
        float[] lit = new float[3];
        for (int i = 0; i < 3; i++) {
            lit[i] = Mth.lerp(0.35f, colour[i], FLASH_COLOUR[i]);
        }
        return lit;
    }

    public static void render(Matrix4f pose, Camera camera, float partialTick) {
        boolean flashing = Minecraft.getInstance().level.getSkyFlashTime() > 0;
        SkyDome.begin();
        SkyDome.draw(pose, 32, ELEVATIONS, flashing ? FLASH_COLOURS : COLOURS);
        SkyDome.end();
    }
}
