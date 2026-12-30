package dev.hyperspacewormholes.wormholes.world;

import com.mojang.serialization.*;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.core.Vec3i;
import net.minecraft.util.Mth;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.placement.*;

public class ZoneSpotPlacement extends StructurePlacement {
    public static final MapCodec<ZoneSpotPlacement> CODEC = RecordCodecBuilder.mapCodec(i -> placementCodec(i).and(i.group(
            Codec.INT.fieldOf("chunk_x").forGetter(p -> p.chunkX),
            Codec.INT.fieldOf("chunk_z").forGetter(p -> p.chunkZ),
            Codec.intRange(0, Integer.MAX_VALUE).optionalFieldOf("repeat", 0).forGetter(p -> p.repeat))).apply(i, ZoneSpotPlacement::new));
    public static final StructurePlacementType<ZoneSpotPlacement> TYPE = () -> CODEC;

    private final int chunkX;
    private final int chunkZ;
    private final int repeat;

    private ZoneSpotPlacement(Vec3i locateOffset, FrequencyReductionMethod reduction, float frequency, int salt,
                              Optional<ExclusionZone> exclusion, int chunkX, int chunkZ, int repeat) {
        super(locateOffset, reduction, frequency, salt, exclusion);
        this.chunkX = chunkX;
        this.chunkZ = chunkZ;
        this.repeat = repeat;
    }

    @Override
    protected boolean isPlacementChunk(ChunkGeneratorStructureState state, int x, int z) {
        if (repeat == 0) return x == chunkX && z == chunkZ;
        return Mth.positiveModulo(x - chunkX, repeat) == 0 && Mth.positiveModulo(z - chunkZ, repeat) == 0;
    }

    @Override
    public StructurePlacementType<?> type() { return TYPE; }
}
