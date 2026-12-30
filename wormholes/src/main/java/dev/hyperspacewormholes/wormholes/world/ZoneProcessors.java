package dev.hyperspacewormholes.wormholes.world;

import com.mojang.serialization.*;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.templatesystem.*;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;

public final class ZoneProcessors {
    public static final StructureProcessorType<Shading> SHADING = () -> Shading.CODEC;
    public static final StructureProcessorType<Waterlogging> WATERLOGGING = () -> Waterlogging.CODEC;
    public static final StructureProcessorType<Carving> CARVING = () -> Carving.CODEC;

    public static class Shading extends StructureProcessor {
        static final MapCodec<Shading> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.INT.fieldOf("floor").forGetter(p -> p.floor),
                Codec.INT.fieldOf("top").forGetter(p -> p.top)).apply(i, Shading::new));
        private final int floor;
        private final int top;

        private Shading(int floor, int top) {
            this.floor = floor;
            this.top = top;
        }

        @Override
        public StructureBlockInfo processBlock(LevelReader level, BlockPos origin, BlockPos pivot, StructureBlockInfo raw,
                                               StructureBlockInfo info, StructurePlaceSettings settings) {
            BlockPos pos = info.pos();
            double height = (pos.getY() - floor) / (double) (top - floor);
            BlockState state = Blends.pickBlock(info.state(), pos.getX(), pos.getY(), pos.getZ(), height);
            if (state == info.state()) return info;
            return new StructureBlockInfo(pos, state, info.nbt());
        }

        @Override
        protected StructureProcessorType<?> getType() {
            return SHADING;
        }
    }

    public static class Waterlogging extends StructureProcessor {
        static final MapCodec<Waterlogging> CODEC = MapCodec.unit(Waterlogging::new);

        @Override
        public StructureBlockInfo processBlock(LevelReader level, BlockPos origin, BlockPos pivot, StructureBlockInfo raw,
                                               StructureBlockInfo info, StructurePlaceSettings settings) {
            BlockState state = info.state();
            if (!state.hasProperty(BlockStateProperties.WATERLOGGED) || !level.getFluidState(info.pos()).is(FluidTags.WATER)) return info;
            return new StructureBlockInfo(info.pos(), state.setValue(BlockStateProperties.WATERLOGGED, true), info.nbt());
        }

        @Override
        protected StructureProcessorType<?> getType() {
            return WATERLOGGING;
        }
    }

    public static class Carving extends StructureProcessor {
        static final MapCodec<Carving> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.STRING.fieldOf("zone").forGetter(p -> p.zone),
                Codec.INT.fieldOf("depth").forGetter(p -> p.depth)).apply(i, Carving::new));
        private final String zone;
        private final int depth;

        private Carving(String zone, int depth) {
            this.zone = zone;
            this.depth = depth;
        }

        @Override
        public List<StructureBlockInfo> finalizeProcessing(ServerLevelAccessor level, BlockPos origin, BlockPos pivot,
                                                           List<StructureBlockInfo> raw, List<StructureBlockInfo> processed,
                                                           StructurePlaceSettings settings) {
            Zone copy = Zone.get(zone).getNearest(origin.getX(), origin.getZ());
            List<StructureBlockInfo> carved = new ArrayList<>(processed);
            for (StructureBlockInfo info : processed) {
                BlockPos pos = info.pos();
                if (copy.getColumnTop(pos.getX(), pos.getZ()) != pos.getY() + 1) continue;
                for (int up = 1; up <= depth; up++) {
                    BlockPos above = pos.above(up);
                    if (!level.isEmptyBlock(above)) carved.add(new StructureBlockInfo(above, Blocks.AIR.defaultBlockState(), null));
                }
            }
            return carved;
        }

        @Override
        protected StructureProcessorType<?> getType() {
            return CARVING;
        }
    }
}
