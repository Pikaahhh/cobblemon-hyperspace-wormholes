package dev.hyperspacewormholes.wormholes.world;

import com.mojang.serialization.*;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.placement.*;

public class OffZoneFilter extends PlacementFilter {
    public static final MapCodec<OffZoneFilter> CODEC = Codec.STRING.fieldOf("zone").xmap(OffZoneFilter::new, filter -> filter.zone);
    public static final PlacementModifierType<OffZoneFilter> TYPE = () -> CODEC;
    private final String zone;

    public OffZoneFilter(String zone) {
        this.zone = zone;
    }

    @Override
    protected boolean shouldPlace(PlacementContext context, RandomSource random, BlockPos pos) {
        Zone home = ScatteredZones.getZone(context.getLevel(), zone, pos.getX(), pos.getZ());
        return home == null || !home.nearestHasBlockAtOrBelow(pos.getX(), pos.getY(), pos.getZ());
    }

    @Override
    public PlacementModifierType<?> type() {
        return TYPE;
    }
}
