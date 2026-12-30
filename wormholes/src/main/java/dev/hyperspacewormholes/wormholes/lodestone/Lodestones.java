package dev.hyperspacewormholes.wormholes.lodestone;

import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.compat.WaystoneLinks;
import java.util.*;
import java.util.function.Supplier;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.functions.*;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.LootTableLoadEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class Lodestones {
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Wormholes.MOD_ID);
    public static final Supplier<BlockEntityType<LodestoneBlockEntity>> BLOCK_ENTITY = BLOCK_ENTITIES.register("lodestone",
            () -> BlockEntityType.Builder.of(LodestoneBlockEntity::new, Blocks.LODESTONE).build(null));
    private static final ResourceKey<LootItemFunction> KEEP_NAME =
            ResourceKey.create(Registries.ITEM_MODIFIER, Wormholes.id("keep_lodestone_name"));

    public static void register(IEventBus modBus) {
        BLOCK_ENTITIES.register(modBus);
        NeoForge.EVENT_BUS.addListener(Lodestones::keepName);
    }

    private static void keepName(LootTableLoadEvent event) {
        if (event.getKey() != Blocks.LODESTONE.getLootTable()) return;
        LootTable table = event.getTable();
        List<LootItemFunction> functions = new ArrayList<>(table.functions);
        functions.add(FunctionReference.functionReference(KEEP_NAME).build());
        LootTable named = new LootTable(table.getParamSet(), table.randomSequence, table.pools, functions);
        named.setLootTableId(event.getName());
        event.setTable(named);
    }

    public static List<WaystoneLinks.Target> getDestinations(ServerPlayer player) {
        return LodestoneIndex.get(player.server).refreshEntries(player.server).stream()
                .map(entry -> new WaystoneLinks.Target(null, entry.name(), entry.globalPos().dimension(), entry.globalPos().pos()))
                .toList();
    }

    public static Optional<WaystoneLinks.Landing> findLanding(MinecraftServer server, WaystoneLinks.Target target) {
        ServerLevel level = server.getLevel(target.dimension());
        if (level == null) return Optional.empty();
        if (!isNamed(level, target.pos())) {
            LodestoneIndex.get(server).remove(GlobalPos.of(target.dimension(), target.pos()));
            return Optional.empty();
        }

        Direction side = Direction.Plane.HORIZONTAL.stream().filter(direction -> hasRoom(level, target.pos().relative(direction)))
                .findFirst().orElse(Direction.UP);
        float yaw = side == Direction.UP ? 0 : side.toYRot();
        return Optional.of(new WaystoneLinks.Landing(level, Vec3.atBottomCenterOf(target.pos().relative(side)), yaw));
    }

    private static boolean hasRoom(ServerLevel level, BlockPos feet) {
        return level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
                && level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty();
    }

    static boolean isNamed(ServerLevel level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof LodestoneBlockEntity lodestone && lodestone.hasCustomName();
    }
}
