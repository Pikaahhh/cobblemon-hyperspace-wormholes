package dev.hyperspacewormholes.wormholes;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.*;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.shapes.*;

final class ForestBlossom extends Block {
    enum StarShape implements StringRepresentable {
        FLAT, FLAT_X, PLUS, CROSS;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    static final DirectionProperty FACING = BlockStateProperties.FACING;
    static final BooleanProperty FALLEN = BooleanProperty.create("fallen");
    static final IntegerProperty SIZE = IntegerProperty.create("size", 0, 6);
    static final EnumProperty<StarShape> SHAPE = EnumProperty.create("shape", StarShape.class);
    private static final int[] WIDTHS = {12, 16, 20, 24, 32, 40, 48};
    private static final int[] HEIGHTS = {6, 7, 9, 11, 15, 18, 22};
    private static final Map<BlockState, VoxelShape> SHAPES_BY_STATE = new ConcurrentHashMap<>();

    ForestBlossom(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState()
                .setValue(FACING, Direction.UP)
                .setValue(FALLEN, false)
                .setValue(SIZE, 3)
                .setValue(SHAPE, StarShape.PLUS));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, FALLEN, SIZE, SHAPE);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES_BY_STATE.computeIfAbsent(state, ForestBlossom::createShape);
    }

    private static VoxelShape createShape(BlockState state) {
        int size = state.getValue(SIZE);
        double half = Math.min(8, WIDTHS[size] / 2.0);
        if (state.getValue(FALLEN)) return Block.box(8 - half, 0, 8 - half, 8 + half, 1, 8 + half);

        Direction facing = state.getValue(FACING);
        double bottom = facing == Direction.UP ? 0 : 7;
        VoxelShape flower = Block.box(8 - half, bottom, 8 - half, 8 + half, Math.min(16, bottom + HEIGHTS[size]), 8 + half);
        if (facing == Direction.UP) return flower;
        VoxelShape stem = ForestBranch.createBar(facing.getOpposite(), size < 3 ? 1 : 2);
        return Shapes.or(flower, stem);
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        StarShape shape = state.getValue(SHAPE);
        boolean quarterTurn = rotation == Rotation.CLOCKWISE_90 || rotation == Rotation.COUNTERCLOCKWISE_90;
        if (quarterTurn && shape == StarShape.FLAT) shape = StarShape.FLAT_X;
        else if (quarterTurn && shape == StarShape.FLAT_X) shape = StarShape.FLAT;
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING))).setValue(SHAPE, shape);
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.setValue(FACING, mirror.mirror(state.getValue(FACING)));
    }
}
