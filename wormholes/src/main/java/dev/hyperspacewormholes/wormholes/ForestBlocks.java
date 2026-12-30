package dev.hyperspacewormholes.wormholes;

import java.util.function.Supplier;
import net.minecraft.core.*;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.material.*;
import net.minecraft.world.phys.shapes.*;
import net.neoforged.neoforge.registries.DeferredBlock;
import org.jetbrains.annotations.Nullable;

public final class ForestBlocks {
    private static final int[] LEAF_TINTS = {0xFFFFFF, 0xF2FFEC, 0xFFFCEC};
    private static final int[] LITTER_TINTS = {0xFFFFFF, 0xF2FFE6, 0xFFF4D8};

    public static final DeferredBlock<Block> BRANCH = add("branch", () -> new ForestBranch(Properties.of()
            .mapColor(MapColor.COLOR_BROWN)
            .strength(2.0f)
            .sound(SoundType.WOOD)
            .noOcclusion()
            .pushReaction(PushReaction.DESTROY)));
    public static final DeferredBlock<Block> BLOSSOM = add("blossom", () -> new ForestBlossom(Properties.of()
            .mapColor(MapColor.COLOR_LIGHT_GREEN)
            .strength(0.2f)
            .sound(SoundType.AZALEA_LEAVES)
            .noOcclusion()
            .noCollission()
            .pushReaction(PushReaction.DESTROY)));
    public static final DeferredBlock<Block> RAKED_SAND = add("raked_sand", () -> new RakedSand(Properties.of()
            .mapColor(MapColor.SNOW)
            .strength(0.5f)
            .sound(SoundType.SAND)));
    public static final DeferredBlock<Block> LEAF_LITTER = add("leaf_litter", () -> new LeafLitter(Properties.of()
            .mapColor(MapColor.PLANT)
            .instabreak()
            .sound(SoundType.AZALEA_LEAVES)
            .noOcclusion()
            .noCollission()
            .replaceable()
            .pushReaction(PushReaction.DESTROY)));
    public static final DeferredBlock<Block> HIDDEN = add("hidden", () -> new Hidden(Properties.of()
            .mapColor(MapColor.NONE)
            .strength(-1.0f, 3600000.0f)
            .noLootTable()
            .noCollission()
            .isViewBlocking((state, level, pos) -> false)
            .isSuffocating((state, level, pos) -> false)
            .isRedstoneConductor((state, level, pos) -> false)
            .pushReaction(PushReaction.BLOCK)));
    public static final DeferredBlock<Block> SKY_LEAVES = add("sky_leaves",
            () -> new SkyLeaves(Properties.ofFullCopy(Blocks.DARK_OAK_LEAVES).noLootTable()));

    static void register() {}

    private static DeferredBlock<Block> add(String path, Supplier<Block> block) {
        return Wormholes.BLOCKS.register("ultra_forest_" + path, block);
    }

    public static int getLitterTint(@Nullable BlockPos pos) {
        if (pos == null) return LITTER_TINTS[0];
        return LITTER_TINTS[Math.floorMod(pos.getX() * 7 + pos.getZ() * 13, LITTER_TINTS.length)];
    }

    public static int getLeafTint(@Nullable BlockPos pos, int tintIndex) {
        if (pos == null || tintIndex < 0) return LEAF_TINTS[0];
        return LEAF_TINTS[Math.floorMod(pos.getX() * 5 + pos.getY() * 11 + pos.getZ() * 3, LEAF_TINTS.length)];
    }

    static final class LeafLitter extends Block {
        static final IntegerProperty VARIANT = IntegerProperty.create("variant", 0, 17);
        private static final VoxelShape FLAT = Block.box(0, 0, 0, 16, 1, 16);

        LeafLitter(Properties properties) {
            super(properties);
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

    // Replaces leaves nobody can see. It's invisible but still hides the sides of the blocks next to it
    static final class Hidden extends Block {
        static final BooleanProperty SHADE = BooleanProperty.create("shade");

        Hidden(Properties properties) {
            super(properties);
            registerDefaultState(defaultBlockState().setValue(SHADE, false));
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
        SkyLeaves(Properties properties) {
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

    static final class RakedSand extends Block {
        static final IntegerProperty PATTERN = IntegerProperty.create("pattern", 0, 63);

        RakedSand(Properties properties) {
            super(properties);
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(PATTERN);
        }
    }
}
