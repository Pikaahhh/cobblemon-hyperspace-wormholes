package dev.hyperspacewormholes.wormholes;

import net.minecraft.core.*;
import net.minecraft.core.particles.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.phys.shapes.*;
import org.jetbrains.annotations.Nullable;

public final class UltraBarrier extends BarrierBlock {
    private static final ResourceLocation ID = Wormholes.id("ultra_barrier");
    private static final VoxelShape DOWN_TO_GROUND = Shapes.box(0, -1, 0, 1, 1, 1);
    public static final Block BLOCK = Registry.register(BuiltInRegistries.BLOCK, ID,
            new UltraBarrier(BlockBehaviour.Properties.ofFullCopy(Blocks.BARRIER)
                    .dynamicShape().isSuffocating((state, level, pos) -> false)));
    public static final Item ITEM = Registry.register(BuiltInRegistries.ITEM, ID,
            new BarrierItem(BLOCK, new Item.Properties().rarity(Rarity.EPIC)));

    private UltraBarrier(BlockBehaviour.Properties properties) {
        super(properties);
    }

    public static void register() {}

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return context.isHoldingItem(ITEM) ? Shapes.block() : Shapes.empty();
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (context instanceof EntityCollisionContext entityContext && canPassThrough(entityContext.getEntity())) return Shapes.empty();
        return isPlant(level, pos.below()) ? DOWN_TO_GROUND : Shapes.block();
    }

    private static boolean canPassThrough(@Nullable Entity entity) {
        Entity person = entity != null && entity.isVehicle() ? entity.getFirstPassenger() : entity;
        return person instanceof Player player && player.isCreative();
    }

    // Anything you can walk through counts, like flowers and snow
    private static boolean isPlant(BlockGetter level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.isAir() || state.is(BLOCK) || !state.getFluidState().isEmpty()) return false;
        return state.getCollisionShape(level, pos).isEmpty();
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        for (Player player : level.players()) {
            if (!player.isLocalPlayer() || !player.isCreative() || !player.getMainHandItem().is(ITEM)) continue;
            level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK_MARKER, state),
                    pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 0, 0, 0);
        }
    }

    private static final class BarrierItem extends BlockItem {
        private BarrierItem(Block block, Properties properties) {
            super(block, properties);
        }

        // Goes on top of grass because replacing it would break it
        @Override
        public InteractionResult place(BlockPlaceContext context) {
            Level level = context.getLevel();
            BlockPos pos = context.getClickedPos();
            while (isPlant(level, pos)) pos = pos.above();
            if (!level.getBlockState(pos).canBeReplaced()) return InteractionResult.FAIL;
            return super.place(BlockPlaceContext.at(context, pos, Direction.UP));
        }
    }
}
