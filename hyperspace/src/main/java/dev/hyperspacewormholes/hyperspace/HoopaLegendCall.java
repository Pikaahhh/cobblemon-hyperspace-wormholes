package dev.hyperspacewormholes.hyperspace;

import com.cobblemon.mod.common.api.pokemon.PokemonProperties;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.hyperspacewormholes.hyperspace.HoopaBody.Wrist;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;

record HoopaLegendCall(int ticks, RingThrow... rings) {
    // Where its hands are when it throws each ring and when it catches it again, in pixels of its model.
    // They're read off the animations, so these have to change if the animations ever do
    private static final Wrist LEFT_CATCH_WRIST = new Wrist(new Vec3(31.80, 83.07, 24.46), new Vec3(0.290, 0.439, 0.851),
            new Quaternionf(-0.2221f, 0.1591f, 0.0368f, 0.9612f));

    private static final RingThrow VOLCANION = new RingThrow("volcanion level=60", 44,
            new Wrist(new Vec3(-21.20, 75.43, 45.22), new Vec3(0.093, -0.006, 0.996),
                    new Quaternionf(0.0039f, 0.0464f, 0.0175f, 0.9988f)),
            new Wrist(new Vec3(-31.80, 83.07, 24.46), new Vec3(-0.290, 0.439, 0.851),
                    new Quaternionf(-0.2221f, -0.1591f, -0.0368f, 0.9612f)));
    private static final RingThrow ZYGARDE = new RingThrow("zygarde level=60", 52,
            new Wrist(new Vec3(21.01, 74.33, 46.40), new Vec3(-0.094, -0.034, 0.995),
                    new Quaternionf(0.0178f, -0.0466f, -0.0162f, 0.9986f)),
            LEFT_CATCH_WRIST);

    private static final RingThrow DIALGA = new RingThrow("dialga level=80", 44,
            new Wrist(new Vec3(-41.35, 50.09, 36.19), new Vec3(-0.084, -0.049, 0.995),
                    new Quaternionf(0.0245f, -0.0424f, 0.0050f, 0.9988f)),
            new Wrist(new Vec3(-44.29, 57.50, 24.29), new Vec3(-0.403, 0.300, 0.864),
                    new Quaternionf(-0.1482f, -0.2141f, -0.0329f, 0.9650f)));
    private static final RingThrow GIRATINA = new RingThrow("giratina orb_forme=origin level=80", 52,
            new Wrist(new Vec3(11.90, 80.04, 59.60), new Vec3(-0.052, 0.032, 0.998),
                    new Quaternionf(-0.0156f, -0.0261f, -0.0095f, 0.9995f)),
            LEFT_CATCH_WRIST);
    private static final RingThrow PALKIA = new RingThrow("palkia level=80", 60,
            new Wrist(new Vec3(41.18, 48.54, 37.18), new Vec3(0.083, -0.103, 0.991),
                    new Quaternionf(0.0519f, 0.0416f, 0.0000f, 0.9978f)),
            new Wrist(new Vec3(44.29, 57.50, 24.29), new Vec3(0.403, 0.300, 0.864),
                    new Quaternionf(-0.1482f, 0.2141f, 0.0329f, 0.9650f)));

    static final List<HoopaLegendCall> CALLS = List.of(
            new HoopaLegendCall(80, VOLCANION, ZYGARDE),
            new HoopaLegendCall(90, DIALGA, GIRATINA, PALKIA));

    private static final double MIN_RING_WIDTH = 1.8;
    private static final double RING_ROOM = 1.4;
    private static final double RING_PADDING = 0.8;

    static double ringWidth;
    static double tallestLegend;

    String getAnimation(String name) {
        return HoopaFight.ANIMATION_FOLDER + name + rings.length;
    }

    static void measureLegends(ServerLevel level) {
        if (ringWidth > 0) return;
        for (HoopaLegendCall call : CALLS) {
            for (RingThrow ring : call.rings) {
                PokemonEntity legend = ring.createLegend(level);
                if (legend == null) continue;
                double legendSize = Math.max(legend.getBbWidth(), legend.getBbHeight() * 0.6);
                ringWidth = Math.max(ringWidth, Math.max(MIN_RING_WIDTH, legendSize * RING_ROOM + RING_PADDING));
                tallestLegend = Math.max(tallestLegend, legend.getBbHeight());
            }
        }
    }

    record RingThrow(String legend, int throwAt, Wrist throwWrist, Wrist catchWrist) {
        @Nullable PokemonEntity createLegend(ServerLevel level) {
            try {
                return PokemonProperties.Companion.parse(legend + " uncatchable").createEntity(level, null);
            } catch (RuntimeException ex) {
                Hyperspace.LOGGER.error("[hoopa] couldn't make {}", legend, ex);
                return null;
            }
        }
    }
}
