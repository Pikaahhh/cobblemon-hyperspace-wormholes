package dev.hyperspacewormholes.wormholes.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementFilter;
import net.minecraft.world.level.levelgen.placement.PlacementModifierType;

/**
 * Keeps trees and grass off the zones. The Ultra Jungle's plants read heightmaps that include the zone, so
 * they'd grow all over the islet.
 */
public class OffZoneFilter extends PlacementFilter {
    public static final MapCodec<OffZoneFilter> CODEC = Codec.STRING.fieldOf("zone").xmap(OffZoneFilter::new, f -> f.zone);
    public static final PlacementModifierType<OffZoneFilter> TYPE = () -> CODEC;
    private final String zone;

    public OffZoneFilter(String zone) {
        this.zone = zone;
    }

    @Override
    protected boolean shouldPlace(PlacementContext context, RandomSource random, BlockPos pos) {
        return !Zone.get(zone).nearHoldsAtOrBelow(pos.getX(), pos.getY(), pos.getZ());
    }

    @Override
    public PlacementModifierType<?> type() {
        return TYPE;
    }
}
