package dev.hyperspacewormholes.wormholes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * The Ultra Forest's blocks: branch (zigzag tree sticks of WIDTH 1-6 that join their neighbours, diagonals included),
 * blossom (the star leaves, by SIZE, SHAPE and FACING), leaf litter, raked sand (PATTERN is one block of a ring set),
 * hidden filler and sky leaves. All setblock-only like DesertBlocks: no item and no drops.
 */
public final class ForestBlocks {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Wormholes.MOD_ID);
    /** Near white, so the stars don't read olive in the forest's warm, dim light. */
    public static final int[] LEAF_TINTS = {0xFFFFFF, 0xF2FFEC, 0xFFFCEC};
    public static final int[] LITTER_TINTS = {0xFFFFFF, 0xF2FFE6, 0xFFF4D8};
    public static final DeferredBlock<Block> BRANCH = BLOCKS.register("ultra_forest_branch",
            () -> new Branch(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BROWN).strength(2.0f).sound(SoundType.WOOD)
                    .noOcclusion().pushReaction(PushReaction.DESTROY)));
    public static final DeferredBlock<Block> BLOSSOM = BLOCKS.register("ultra_forest_blossom",
            () -> new Blossom(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_LIGHT_GREEN).strength(0.2f)
                    .sound(SoundType.AZALEA_LEAVES).noOcclusion().noCollission().pushReaction(PushReaction.DESTROY)));
    public static final DeferredBlock<Block> RAKED_SAND = BLOCKS.register("ultra_forest_raked_sand",
            () -> new Raked(BlockBehaviour.Properties.of().mapColor(MapColor.SNOW).strength(0.5f).sound(SoundType.SAND)));
    public static final DeferredBlock<Block> LEAF_LITTER = BLOCKS.register("ultra_forest_leaf_litter",
            () -> new Litter(BlockBehaviour.Properties.of().mapColor(MapColor.PLANT).instabreak().sound(SoundType.AZALEA_LEAVES)
                    .noOcclusion().noCollission().replaceable().pushReaction(PushReaction.DESTROY)));

    /**
     * Fills the gaps no player in the Ultra Forest can see: draws nothing and has no shape, but hides the faces beside it.
     * SHADE blocks light like leaves, otherwise light passes like air.
     */
    public static final DeferredBlock<Block> HIDDEN = BLOCKS.register("ultra_forest_hidden",
            () -> new Hidden(BlockBehaviour.Properties.of().mapColor(MapColor.NONE).strength(-1.0f, 3600000.0f).noLootTable()
                    .noCollission().isViewBlocking((state, level, pos) -> false).isSuffocating((state, level, pos) -> false)
                    .isRedstoneConductor((state, level, pos) -> false).pushReaction(PushReaction.BLOCK)));

    /** Dark oak leaves that let daylight through like air, so the light reaches the path through the roof holes. */
    public static final DeferredBlock<Block> SKY_LEAVES = BLOCKS.register("ultra_forest_sky_leaves",
            () -> new SkyLeaves(BlockBehaviour.Properties.ofFullCopy(Blocks.DARK_OAK_LEAVES).noLootTable()));

    private ForestBlocks() {}

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
    }

    public static int litterTint(BlockPos pos) {
        if (pos == null) return LITTER_TINTS[0];
        return LITTER_TINTS[Math.floorMod(pos.getX() * 7 + pos.getZ() * 13, LITTER_TINTS.length)];
    }

    /** The stars' shade: one of three per position, so a tree's stars are not all one flat colour. */
    public static int leafTint(BlockPos pos, int tintIndex) {
        if (pos == null || tintIndex < 0) return LEAF_TINTS[0];
        return LEAF_TINTS[Math.floorMod(pos.getX() * 5 + pos.getY() * 11 + pos.getZ() * 3, LEAF_TINTS.length)];
    }

    private static VoxelShape stick(Direction toward, double half) {
        double lo = 8 - half, hi = 8 + half;
        double x0 = lo, x1 = hi, y0 = lo, y1 = hi, z0 = lo, z1 = hi;
        switch (toward) {
            case EAST -> x1 = 16;
            case WEST -> x0 = 0;
            case UP -> y1 = 16;
            case DOWN -> y0 = 0;
            case SOUTH -> z1 = 16;
            case NORTH -> z0 = 0;
        }
        return Block.box(x0, y0, z0, x1, y1, z1);
    }

    /** The part of an up-diagonal staircase inside its own cell: two steps from the core toward the top edge. */
    private static VoxelShape stair(Direction toward, double half) {
        VoxelShape out = Shapes.empty();
        for (int k = 1; k <= 2; k++) {
            double o = 4 * k;
            double cx = 8 + toward.getStepX() * o, cz = 8 + toward.getStepZ() * o, cy = 8 + o;
            out = Shapes.or(out, Block.box(Math.max(0, cx - half), cy - half, Math.max(0, cz - half),
                    Math.min(16, cx + half), Math.min(16, cy + half), Math.min(16, cz + half)));
        }
        return out;
    }

    static final class Branch extends Block {
        static final IntegerProperty WIDTH = IntegerProperty.create("width", 1, 6);
        static final BooleanProperty UP_NORTH = BooleanProperty.create("up_north");
        static final BooleanProperty UP_EAST = BooleanProperty.create("up_east");
        static final BooleanProperty UP_SOUTH = BooleanProperty.create("up_south");
        static final BooleanProperty UP_WEST = BooleanProperty.create("up_west");
        private static final VoxelShape[] SHAPES = new VoxelShape[6 << 10];

        Branch(BlockBehaviour.Properties properties) {
            super(properties);
            BlockState state = stateDefinition.any().setValue(WIDTH, 2);
            for (BooleanProperty side : PipeBlock.PROPERTY_BY_DIRECTION.values()) state = state.setValue(side, false);
            for (Direction d : Direction.Plane.HORIZONTAL) state = state.setValue(diag(d), false);
            registerDefaultState(state);
        }

        /** The up-diagonal toward a horizontal direction. */
        static BooleanProperty diag(Direction d) {
            return switch (d) {
                case NORTH -> UP_NORTH;
                case EAST -> UP_EAST;
                case SOUTH -> UP_SOUTH;
                default -> UP_WEST;
            };
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(PipeBlock.NORTH, PipeBlock.EAST, PipeBlock.SOUTH, PipeBlock.WEST, PipeBlock.UP, PipeBlock.DOWN,
                    UP_NORTH, UP_EAST, UP_SOUTH, UP_WEST, WIDTH);
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            int width = state.getValue(WIDTH);
            int bits = 0;
            for (Direction d : Direction.values()) {
                if (state.getValue(PipeBlock.PROPERTY_BY_DIRECTION.get(d))) bits |= 1 << d.ordinal();
                if (d.getAxis().isHorizontal() && state.getValue(diag(d))) bits |= 64 << d.get2DDataValue();
            }
            int key = (width - 1) << 10 | bits;
            VoxelShape shape = SHAPES[key];
            if (shape == null) {
                double half = width;
                shape = Block.box(8 - half, 8 - half, 8 - half, 8 + half, 8 + half, 8 + half);
                for (Direction d : Direction.values()) {
                    if ((bits & (1 << d.ordinal())) != 0) shape = Shapes.or(shape, stick(d, half));
                    if (d.getAxis().isHorizontal() && (bits & (64 << d.get2DDataValue())) != 0) shape = Shapes.or(shape, stair(d, half));
                }
                shape = shape.optimize();
                SHAPES[key] = shape;
            }
            return shape;
        }

        @Override
        protected BlockState rotate(BlockState state, Rotation rotation) {
            BlockState out = state;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                out = out.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(rotation.rotate(d)),
                        state.getValue(PipeBlock.PROPERTY_BY_DIRECTION.get(d)));
                out = out.setValue(diag(rotation.rotate(d)), state.getValue(diag(d)));
            }
            return out;
        }

        @Override
        protected BlockState mirror(BlockState state, Mirror mirror) {
            BlockState out = state;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                out = out.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(mirror.mirror(d)),
                        state.getValue(PipeBlock.PROPERTY_BY_DIRECTION.get(d)));
                out = out.setValue(diag(mirror.mirror(d)), state.getValue(diag(d)));
            }
            return out;
        }
    }

    /** How a star's card stands (the SHAPE property). */
    enum StarShape implements StringRepresentable {
        FLAT("flat"), FLAT_X("flat_x"), PLUS("plus"), CROSS("cross");

        private final String name;

        StarShape(String name) {
            this.name = name;
        }

        @Override
        public String getSerializedName() {
            return name;
        }
    }

    static final class Blossom extends Block {
        static final DirectionProperty FACING = BlockStateProperties.FACING;
        static final BooleanProperty FALLEN = BooleanProperty.create("fallen");
        static final IntegerProperty SIZE = IntegerProperty.create("size", 0, 6);
        static final EnumProperty<StarShape> SHAPE = EnumProperty.create("shape", StarShape.class);
        private static final int[] WIDE = {12, 16, 20, 24, 32, 40, 48};
        private static final int[] TALL = {6, 7, 9, 11, 15, 18, 22};
        private static final VoxelShape[] CARDS = new VoxelShape[14];
        private static final VoxelShape[] LYING = new VoxelShape[7];

        static {
            for (int i = 0; i < 7; i++) {
                double half = Math.min(8, WIDE[i] / 2.0);
                for (int low = 0; low < 2; low++) {
                    double y0 = low == 1 ? 0 : 7;
                    CARDS[i * 2 + low] = Block.box(8 - half, y0, 8 - half, 8 + half, Math.min(16, y0 + TALL[i]), 8 + half);
                }
                LYING[i] = Block.box(8 - half, 0, 8 - half, 8 + half, 1, 8 + half);
            }
        }

        Blossom(BlockBehaviour.Properties properties) {
            super(properties);
            registerDefaultState(stateDefinition.any().setValue(FACING, Direction.UP).setValue(FALLEN, false)
                    .setValue(SIZE, 3).setValue(SHAPE, StarShape.PLUS));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FACING, FALLEN, SIZE, SHAPE);
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            int size = state.getValue(SIZE);
            if (state.getValue(FALLEN)) return LYING[size];
            Direction facing = state.getValue(FACING);
            if (facing == Direction.UP) return CARDS[size * 2 + 1];
            return Shapes.or(CARDS[size * 2], stick(facing.getOpposite(), size < 3 ? 1 : 2));
        }

        @Override
        protected BlockState rotate(BlockState state, Rotation rotation) {
            BlockState out = state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
            if (rotation == Rotation.CLOCKWISE_90 || rotation == Rotation.COUNTERCLOCKWISE_90) {
                StarShape shape = state.getValue(SHAPE);
                if (shape == StarShape.FLAT) out = out.setValue(SHAPE, StarShape.FLAT_X);
                else if (shape == StarShape.FLAT_X) out = out.setValue(SHAPE, StarShape.FLAT);
            }
            return out;
        }

        @Override
        protected BlockState mirror(BlockState state, Mirror mirror) {
            return state.setValue(FACING, mirror.mirror(state.getValue(FACING)));
        }
    }

    static final class Litter extends Block {
        static final IntegerProperty VARIANT = IntegerProperty.create("variant", 0, 17);
        private static final VoxelShape FLAT = Block.box(0, 0, 0, 16, 1, 16);

        Litter(BlockBehaviour.Properties properties) {
            super(properties);
            registerDefaultState(stateDefinition.any().setValue(VARIANT, 0));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(VARIANT);
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return FLAT;
        }
    }

    static final class Hidden extends Block {
        static final BooleanProperty SHADE = BooleanProperty.create("shade");

        Hidden(BlockBehaviour.Properties properties) {
            super(properties);
            registerDefaultState(stateDefinition.any().setValue(SHADE, false));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(SHADE);
        }

        @Override
        protected RenderShape getRenderShape(BlockState state) {
            return RenderShape.INVISIBLE;
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return Shapes.empty();
        }

        @Override
        protected VoxelShape getOcclusionShape(BlockState state, BlockGetter level, BlockPos pos) {
            return Shapes.block();
        }

        @Override
        protected int getLightBlock(BlockState state, BlockGetter level, BlockPos pos) {
            return state.getValue(SHADE) ? 1 : 0;
        }

        @Override
        protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
            return !state.getValue(SHADE);
        }

        @Override
        protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
            return 1.0f;
        }
    }

    static final class SkyLeaves extends Block {
        SkyLeaves(BlockBehaviour.Properties properties) {
            super(properties);
        }

        @Override
        protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
            return true;
        }

        @Override
        protected int getLightBlock(BlockState state, BlockGetter level, BlockPos pos) {
            return 0;
        }

        @Override
        protected VoxelShape getVisualShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return Shapes.empty();
        }

        @Override
        protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
            return 0.2f;
        }
    }

    static final class Raked extends Block {
        static final IntegerProperty PATTERN = IntegerProperty.create("pattern", 0, 63);

        Raked(BlockBehaviour.Properties properties) {
            super(properties);
            registerDefaultState(stateDefinition.any().setValue(PATTERN, 0));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(PATTERN);
        }
    }
}
