package dev.hyperspacewormholes.wormholes.world;

import com.mojang.serialization.*;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.*;
import net.minecraft.world.level.levelgen.DensityFunction;

public record ZoneClearing(String zone, double inner, double outer) implements DensityFunction.SimpleFunction {
    public static final MapCodec<ZoneClearing> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.STRING.fieldOf("zone").forGetter(ZoneClearing::zone),
            Codec.DOUBLE.fieldOf("inner").forGetter(ZoneClearing::inner),
            Codec.DOUBLE.fieldOf("outer").forGetter(ZoneClearing::outer)).apply(i, ZoneClearing::new));

    @Override
    public double compute(FunctionContext context) {
        double distance = Zone.get(zone).getDistanceFromCentre(context.blockX(), context.blockZ());
        return Blends.smoothstep(Mth.clamp((outer - distance) / (outer - inner), 0, 1));
    }

    @Override
    public double minValue() {
        return 0;
    }

    @Override
    public double maxValue() {
        return 1;
    }

    @Override
    public KeyDispatchDataCodec<? extends DensityFunction> codec() {
        return KeyDispatchDataCodec.of(CODEC);
    }
}
