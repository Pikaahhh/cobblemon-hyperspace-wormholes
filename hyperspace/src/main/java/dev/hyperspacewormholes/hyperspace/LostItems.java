package dev.hyperspacewormholes.hyperspace;

import java.util.*;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

public class LostItems {
    private static final double THROW_RANGE = 8;

    static class Door {
        final ResourceKey<Level> dim;
        final Vec3 base, normal;
        final boolean splice;
        final Map<UUID, ListTag> items = new LinkedHashMap<>();
        Rift rift;

        Door(ResourceKey<Level> dim, Vec3 base, Vec3 normal, boolean splice) {
            this.dim = dim;
            this.base = base;
            this.normal = normal;
            this.splice = splice;
        }

        boolean isAt(ResourceKey<Level> level, Vec3 pos) {
            return dim.equals(level) && base.distanceToSqr(pos) < 1;
        }

        boolean hasRift() {
            return rift != null && !rift.isRemoved();
        }

        CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putString("dim", dim.location().toString());
            tag.putDouble("x", base.x);
            tag.putDouble("y", base.y);
            tag.putDouble("z", base.z);
            tag.putDouble("nx", normal.x);
            tag.putDouble("nz", normal.z);
            if (splice) tag.putBoolean("splice", true);
            CompoundTag owners = new CompoundTag();
            items.forEach((id, list) -> owners.put(id.toString(), list.copy()));
            tag.put("items", owners);
            return tag;
        }

        static Door load(CompoundTag tag) {
            Door door = new Door(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(tag.getString("dim"))),
                    new Vec3(tag.getDouble("x"), tag.getDouble("y"), tag.getDouble("z")),
                    new Vec3(tag.getDouble("nx"), 0, tag.getDouble("nz")), tag.getBoolean("splice"));
            CompoundTag owners = tag.getCompound("items");
            for (String id : owners.getAllKeys()) door.items.put(UUID.fromString(id), owners.getList(id, Tag.TAG_COMPOUND));
            return door;
        }
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> tick(event.getServer()));
    }

    private static void tick(MinecraftServer server) {
        WorldData data = WorldData.get(server);
        if (data.lostItems.isEmpty()) return;
        int now = server.getTickCount();
        data.lostItems.removeIf(door -> {
            ServerLevel level = server.getLevel(door.dim);
            if (level == null || !level.isPositionEntityTicking(BlockPos.containing(door.base))) return false;
            boolean open = Portals.isOpenAt(level, door.base);
            if (now % 20 == 0 && !open && !door.hasRift()) door.rift = Rift.spawnOpened(level, door.base, door.normal, door.splice);
            if (now % 2 != 0 || !open && !door.hasRift()) return false;

            throwItems(level, door, data);
            if (!door.items.isEmpty()) return false;
            if (door.rift != null) door.rift.end();
            return true;
        });
    }

    private static void throwItems(ServerLevel level, Door door, WorldData data) {
        door.items.forEach((id, items) -> {
            if (!(level.getPlayerByUUID(id) instanceof ServerPlayer owner) || !owner.isAlive() || owner.isSpectator()) return;
            if (owner.position().distanceToSqr(door.base) > THROW_RANGE * THROW_RANGE) return;
            throwItem(level, door, getThrowDirection(level, door, owner), items.removeFirst());
            data.setDirty();
        });
        door.items.values().removeIf(ListTag::isEmpty);
    }

    private static Vec3 getThrowDirection(ServerLevel level, Door door, ServerPlayer owner) {
        if (owner.position().subtract(door.base).dot(door.normal) >= 0) return door.normal;
        Vec3 opposite = door.normal.scale(-1);
        if (level.noCollision(AABB.ofSize(door.base.add(opposite).add(0, 1, 0), 0.5, 1, 0.5))) return opposite;
        return door.normal;
    }

    private static void throwItem(ServerLevel level, Door door, Vec3 direction, Tag itemTag) {
        var ops = level.registryAccess().createSerializationContext(NbtOps.INSTANCE);
        ItemStack.CODEC.parse(ops, itemTag).resultOrPartial(Hyperspace.LOGGER::error).ifPresent(stack -> {
            RandomSource random = level.getRandom();
            Vec3 from = door.base.add(direction.scale(0.4)).add(0, 1.2, 0);
            ItemEntity item = new ItemEntity(level, from.x, from.y, from.z, stack,
                    direction.x * 0.2 + random.nextGaussian() * 0.05, 0.2, direction.z * 0.2 + random.nextGaussian() * 0.05);
            item.setDefaultPickUpDelay();
            level.addFreshEntity(item);
            level.playSound(null, from.x, from.y, from.z, SoundEvents.BUNDLE_REMOVE_ONE, SoundSource.BLOCKS,
                    1f, 0.8f + random.nextFloat() * 0.4f);
        });
    }

    static void keep(ServerPlayer player, Door door, List<ItemStack> stacks) {
        ListTag items = new ListTag();
        var ops = player.registryAccess().createSerializationContext(NbtOps.INSTANCE);
        for (ItemStack stack : stacks) {
            if (stack.isEmpty()) continue;
            ItemStack.CODEC.encodeStart(ops, stack).resultOrPartial(Hyperspace.LOGGER::error).ifPresent(items::add);
        }
        if (items.isEmpty()) return;

        WorldData data = WorldData.get(player.server);
        if (data.lostItems.stream().noneMatch(other -> other.isAt(door.dim, door.base))) data.lostItems.add(door);
        Door kept = data.lostItems.stream().filter(other -> other.isAt(door.dim, door.base)).findFirst().get();
        kept.items.computeIfAbsent(player.getUUID(), id -> new ListTag()).addAll(items);
        data.setDirty();
        BlockPos pos = BlockPos.containing(door.base);
        player.sendSystemMessage(Component.translatable("distortion.hyperspace_wormholes.items", pos.getX(), pos.getY(), pos.getZ())
                .withStyle(ChatFormatting.LIGHT_PURPLE));
    }

    static boolean isOpenAt(ServerLevel level, Vec3 base) {
        return WorldData.get(level.getServer()).lostItems.stream().anyMatch(door -> door.isAt(level.dimension(), base) && door.hasRift());
    }

    static boolean takeOverRift(ServerLevel level, Vec3 base, Rift rift) {
        for (Door door : WorldData.get(level.getServer()).lostItems) {
            if (!door.isAt(level.dimension(), base) || door.hasRift()) continue;
            door.rift = rift;
            return true;
        }
        return false;
    }
}
