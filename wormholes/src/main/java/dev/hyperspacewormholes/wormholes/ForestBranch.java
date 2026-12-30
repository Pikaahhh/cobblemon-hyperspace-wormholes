package dev.hyperspacewormholes.wormholes;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.UnaryOperator;
import net.minecraft.core.*;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.shapes.*;

final class ForestBranch extends Block {
    static final IntegerProperty WIDTH = IntegerProperty.create("width", 1, 6);
    static final Map<Direction, BooleanProperty> SIDES = PipeBlock.PROPERTY_BY_DIRECTION;
    static final Map<Direction, BooleanProperty> SLOPES = Map.of(
            Direction.NORTH, BooleanProperty.create("up_north"),
            Direction.EAST, BooleanProperty.create("up_east"),
            Direction.SOUTH, BooleanProperty.create("up_south"),
            Direction.WEST, BooleanProperty.create("up_west"));
    private static final Map<BlockState, VoxelShape> SHAPES_BY_STATE = new ConcurrentHashMap<>();

    ForestBranch(Properties properties) {
        super(properties);
        BlockState state = defaultBlockState().setValue(WIDTH, 2);
        for (BooleanProperty side : SIDES.values()) state = state.setValue(side, false);
        for (BooleanProperty slope : SLOPES.values()) state = state.setValue(slope, false);
        registerDefaultState(state);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(WIDTH);
        SIDES.values().forEach(builder::add);
        SLOPES.values().forEach(builder::add);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES_BY_STATE.computeIfAbsent(state, ForestBranch::createShape);
    }

    private static VoxelShape createShape(BlockState state) {
        double half = state.getValue(WIDTH);
        VoxelShape shape = Block.box(8 - half, 8 - half, 8 - half, 8 + half, 8 + half, 8 + half);
        for (Direction side : Direction.values()) {
            if (state.getValue(SIDES.get(side))) shape = Shapes.or(shape, createBar(side, half));
            if (!SLOPES.containsKey(side) || !state.getValue(SLOPES.get(side))) continue;
            // Boxes can't be turned, two of them as steps are close enough
            for (int offset = 4; offset <= 8; offset += 4) {
                double x = 8 + side.getStepX() * offset;
                double y = 8 + offset;
                double z = 8 + side.getStepZ() * offset;
                shape = Shapes.or(shape, Block.box(Math.max(0, x - half), y - half, Math.max(0, z - half),
                        Math.min(16, x + half), Math.min(16, y + half), Math.min(16, z + half)));
            }
        }
        return shape.optimize();
    }

    static VoxelShape createBar(Direction side, double half) {
        double low = 8 - half;
        double high = 8 + half;
        return Block.box(
                side == Direction.WEST ? 0 : low,
                side == Direction.DOWN ? 0 : low,
                side == Direction.NORTH ? 0 : low,
                side == Direction.EAST ? 16 : high,
                side == Direction.UP ? 16 : high,
                side == Direction.SOUTH ? 16 : high);
    }

    private static BlockState turnSides(BlockState state, UnaryOperator<Direction> turn) {
        BlockState result = state;
        for (Direction side : Direction.Plane.HORIZONTAL) {
            result = result.setValue(SIDES.get(turn.apply(side)), state.getValue(SIDES.get(side)))
                    .setValue(SLOPES.get(turn.apply(side)), state.getValue(SLOPES.get(side)));
        }
        return result;
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return turnSides(state, rotation::rotate);
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return turnSides(state, mirror::mirror);
    }
}
