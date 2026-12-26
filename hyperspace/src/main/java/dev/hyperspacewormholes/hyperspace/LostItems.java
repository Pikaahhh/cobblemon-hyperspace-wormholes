package dev.hyperspacewormholes.hyperspace;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Keeps what players drop when they die in Hyperspace until they come back for it. */
public class LostItems {
    private static final double REACH = 8;
    private static final int SPIT_EVERY = 2;

    static class Door {
        ResourceKey<Level> dim;
        Vec3 base, normal;
        boolean splice;
        final Map<UUID, ListTag> items = new LinkedHashMap<>();
        Rift rift;

        Door(ResourceKey<Level> dim, Vec3 base, Vec3 normal, boolean splice) {
            this.dim = dim;
            this.base = base;
            this.normal = normal;
            this.splice = splice;
        }

        boolean at(Level level, Vec3 spot) {
            return dim.equals(level.dimension()) && base.distanceToSqr(spot) < 1;
        }

        boolean shown() {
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
        if (data.lost.isEmpty()) return;
        boolean showNow = server.getTickCount() % 20 == 0;
        boolean spitNow = server.getTickCount() % SPIT_EVERY == 0;
        data.lost.removeIf(door -> {
            ServerLevel level = server.getLevel(door.dim);
            if (level == null || !level.isPositionEntityTicking(BlockPos.containing(door.base))) return false;
            boolean open = Portals.openAt(level, door.base);
            if (showNow && !open && !door.shown()) door.rift = Rift.opened(level, door.base, door.normal, door.splice);
            if (!spitNow || !open && !door.shown()) return false;
            door.items.forEach((id, items) -> {
                ServerPlayer owner = server.getPlayerList().getPlayer(id);
                if (owner == null || !owner.isAlive() || owner.isSpectator() || owner.level() != level
                        || owner.position().distanceToSqr(door.base) > REACH * REACH) return;
                spit(level, door, spitDirection(level, door, owner), items.remove(0));
                data.setDirty();
            });
            door.items.values().removeIf(ListTag::isEmpty);
            if (!door.items.isEmpty()) return false;
            if (door.rift != null) door.rift.end();
            return true;
        });
    }

    private static Vec3 spitDirection(ServerLevel level, Door door, ServerPlayer owner) {
        if (owner.position().subtract(door.base).dot(door.normal) >= 0) return door.normal;
        Vec3 other = door.normal.scale(-1);
        return level.noCollision(AABB.ofSize(door.base.add(other).add(0, 1, 0), 0.5, 1, 0.5)) ? other : door.normal;
    }

    private static void spit(ServerLevel level, Door door, Vec3 out, Tag saved) {
        var ops = level.registryAccess().createSerializationContext(NbtOps.INSTANCE);
        ItemStack.CODEC.parse(ops, saved).resultOrPartial(Hyperspace.LOGGER::error).ifPresent(stack -> {
            RandomSource random = level.getRandom();
            Vec3 from = door.base.add(out.scale(0.4)).add(0, 1.2, 0);
            ItemEntity item = new ItemEntity(level, from.x, from.y, from.z, stack,
                    out.x * 0.2 + random.nextGaussian() * 0.05, 0.2, out.z * 0.2 + random.nextGaussian() * 0.05);
            item.setDefaultPickUpDelay();
            level.addFreshEntity(item);
            level.playSound(null, from.x, from.y, from.z, SoundEvents.BUNDLE_REMOVE_ONE, SoundSource.BLOCKS, 1f,
                    0.8f + random.nextFloat() * 0.4f);
        });
    }

    static void keep(ServerPlayer player, Door door, List<ItemStack> stacks) {
        ListTag items = new ListTag();
        var ops = player.registryAccess().createSerializationContext(NbtOps.INSTANCE);
        for (ItemStack stack : stacks) {
            if (!stack.isEmpty()) ItemStack.CODEC.encodeStart(ops, stack).resultOrPartial(Hyperspace.LOGGER::error).ifPresent(items::add);
        }
        if (items.isEmpty()) return;
        WorldData data = WorldData.get(player.server);
        Door kept = data.lost.stream()
                .filter(other -> other.dim.equals(door.dim) && other.base.distanceToSqr(door.base) < 1)
                .findFirst().orElse(null);
        if (kept == null) {
            kept = door;
            data.lost.add(door);
        }
        kept.items.computeIfAbsent(player.getUUID(), id -> new ListTag()).addAll(items);
        data.setDirty();
        BlockPos spot = BlockPos.containing(door.base);
        player.sendSystemMessage(Component.translatable("distortion.hyperspace_wormholes.items", spot.getX(), spot.getY(), spot.getZ())
                .withStyle(ChatFormatting.LIGHT_PURPLE));
    }

    static boolean openAt(ServerLevel level, Vec3 base) {
        for (Door door : WorldData.get(level.getServer()).lost) {
            if (door.at(level, base) && door.shown()) return true;
        }
        return false;
    }

    static boolean takeOver(ServerLevel level, Vec3 base, Rift rift) {
        for (Door door : WorldData.get(level.getServer()).lost) {
            if (!door.at(level, base) || door.shown()) continue;
            door.rift = rift;
            return true;
        }
        return false;
    }
}
