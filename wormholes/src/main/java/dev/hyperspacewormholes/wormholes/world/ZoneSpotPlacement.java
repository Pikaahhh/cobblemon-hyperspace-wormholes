package dev.hyperspacewormholes.wormholes.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Vec3i;
import net.minecraft.util.Mth;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;

import java.util.Optional;

/**
 * Places a structure at one fixed chunk, and every repeat chunks from there if that's set. Vanilla's
 * random_spread can only start its grid at chunk 0.
 */
public class ZoneSpotPlacement extends StructurePlacement {
    public static final MapCodec<ZoneSpotPlacement> CODEC = RecordCodecBuilder.mapCodec(i -> placementCodec(i).and(i.group(
            Codec.INT.fieldOf("chunk_x").forGetter(p -> p.chunkX),
            Codec.INT.fieldOf("chunk_z").forGetter(p -> p.chunkZ),
            Codec.intRange(0, Integer.MAX_VALUE).optionalFieldOf("repeat", 0).forGetter(p -> p.repeat))).apply(i, ZoneSpotPlacement::new));
    public static final StructurePlacementType<ZoneSpotPlacement> TYPE = () -> CODEC;

    private final int chunkX, chunkZ, repeat;

    private ZoneSpotPlacement(Vec3i locateOffset, FrequencyReductionMethod reduction, float frequency, int salt,
                              Optional<ExclusionZone> exclusion, int chunkX, int chunkZ, int repeat) {
        super(locateOffset, reduction, frequency, salt, exclusion);
        this.chunkX = chunkX;
        this.chunkZ = chunkZ;
        this.repeat = repeat;
    }

    @Override
    protected boolean isPlacementChunk(ChunkGeneratorStructureState state, int x, int z) {
        return repeat == 0 ? x == chunkX && z == chunkZ
                : Mth.positiveModulo(x - chunkX, repeat) == 0 && Mth.positiveModulo(z - chunkZ, repeat) == 0;
    }

    @Override
    public StructurePlacementType<?> type() {
        return TYPE;
    }
}
