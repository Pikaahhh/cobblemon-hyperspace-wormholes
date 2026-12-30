package dev.hyperspacewormholes.wormholes.world;

import com.mojang.serialization.MapCodec;
import dev.hyperspacewormholes.wormholes.Wormholes;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.MapColor;
import org.jetbrains.annotations.Nullable;

public class SteamVent extends BaseEntityBlock {
    private static final MapCodec<SteamVent> CODEC = simpleCodec(SteamVent::new);
    public static final SteamVent BLOCK = Registry.register(BuiltInRegistries.BLOCK, Wormholes.id("steam_vent"),
            new SteamVent(BlockBehaviour.Properties.of().mapColor(MapColor.DIRT).strength(0.5f).sound(SoundType.GRAVEL)));
    public static final BlockEntityType<Entity> ENTITY = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,
            Wormholes.id("steam_vent"), BlockEntityType.Builder.of(Entity::new, BLOCK).build(null));

    public SteamVent(BlockBehaviour.Properties properties) {
        super(properties);
    }

    public static void register() {}

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new Entity(pos, state);
    }

    @Override
    public @Nullable <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (!level.isClientSide()) return null;
        return createTickerHelper(type, ENTITY, (world, pos, blockState, vent) -> spawnSmoke(world, pos));
    }

    private static void spawnSmoke(Level level, BlockPos pos) {
        if (level.getRandom().nextFloat() >= 0.11f || !level.getBlockState(pos.above()).isAir()) return;
        for (int i = 0; i < level.getRandom().nextInt(2) + 2; i++) CampfireBlock.makeParticles(level, pos.above(), true, false);
    }

    public static class Entity extends BlockEntity {
        public Entity(BlockPos pos, BlockState state) {
            super(ENTITY, pos, state);
        }
    }
}
