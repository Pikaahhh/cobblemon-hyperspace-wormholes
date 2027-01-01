package dev.hyperspacewormholes.wormholes.ride;

import dev.hyperspacewormholes.wormholes.Wormholes;
import java.io.*;
import java.util.zip.CRC32;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.*;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

final class UltraWorldBuilds {
    private static final int FLOOR_RADIUS = 16;
    private static final int PLACE_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    static void place(ServerLevel level, ResourceLocation world, UltraWorlds.Build build) throws IOException {
        PlacedBuild placed = PlacedBuild.get(level);
        BlockPos pos = build.pos();
        long hash = hashBuild(level.getServer(), build.structure());
        boolean sameFile = placed.hash == hash;
        if (sameFile && placed.isAt(pos)) return;

        StructureTemplate template = level.getStructureManager().get(build.structure())
                .orElseThrow(() -> new IOException("it isn't a structure file"));
        Vec3i size = template.getSize();
        BoundingBox box = BoundingBox.fromCorners(pos, pos.offset(size).offset(-1, -1, -1));
        if (sameFile && placed.box == null) {
            // Older saves don't say where the build is, so trust that it's in the right place
            placed.set(hash, box);
            return;
        }

        long startTime = System.nanoTime();
        if (placed.box != null) clearBlocks(level, placed.box);
        clearBlocks(level, box);
        StructurePlaceSettings settings = new StructurePlaceSettings().setKnownShape(true).setIgnoreEntities(placed.hash != 0);
        template.placeInWorld(level, pos, pos, settings, level.getRandom(), PLACE_FLAGS);
        placed.set(hash, box);
        Wormholes.LOGGER.info("Put the build {} ({} x {} x {}) in {} in {} ms", build.structure(),
                size.getX(), size.getY(), size.getZ(), world, (System.nanoTime() - startTime) / 1_000_000);
    }

    static boolean isSaved(MinecraftServer server, @Nullable UltraWorlds.Build build) {
        if (build == null) return false;
        try {
            hashBuild(server, build.structure());
        } catch (IOException e) {
            return false;
        }
        return server.getStructureManager().get(build.structure()).filter(template -> template.getSize().getX() > 0).isPresent();
    }

    static void markPlaced(ServerLevel level, ResourceLocation structure, BoundingBox box) throws IOException {
        level.getStructureManager().remove(structure);
        PlacedBuild.get(level).set(hashBuild(level.getServer(), structure), box);
    }

    private static long hashBuild(MinecraftServer server, ResourceLocation build) throws IOException {
        ResourceLocation file = build.withPath("structure/" + build.getPath() + ".nbt");
        Resource resource = server.getResourceManager().getResource(file).orElseThrow(() -> new IOException("there's no " + file));
        try (InputStream in = resource.open()) {
            CRC32 crc = new CRC32();
            crc.update(in.readAllBytes());
            // 0 already means that nothing has been placed yet
            return crc.getValue() + 1;
        }
    }

    private static void clearBlocks(ServerLevel level, BoundingBox box) {
        for (BlockPos pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
            if (!level.getBlockState(pos).isAir()) level.setBlock(pos, Blocks.AIR.defaultBlockState(), PLACE_FLAGS);
        }
    }

    static void placeFloor(ServerLevel level, BlockPos arrival) {
        level.getChunk(arrival);
        if (level.getHeight(Heightmap.Types.WORLD_SURFACE, arrival.getX(), arrival.getZ()) > level.getMinBuildHeight()) return;
        BlockPos from = arrival.offset(-FLOOR_RADIUS, -1, -FLOOR_RADIUS);
        BlockPos to = arrival.offset(FLOOR_RADIUS, -1, FLOOR_RADIUS);
        for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
            level.setBlock(pos, Blocks.SMOOTH_STONE.defaultBlockState(), PLACE_FLAGS);
        }
    }

    private static final class PlacedBuild extends SavedData {
        private long hash;
        private @Nullable BoundingBox box;

        static PlacedBuild get(ServerLevel level) {
            return level.getDataStorage().computeIfAbsent(new Factory<>(PlacedBuild::new, (tag, registries) -> load(tag), null),
                    Wormholes.MOD_ID + "_build");
        }

        private static PlacedBuild load(CompoundTag tag) {
            PlacedBuild placed = new PlacedBuild();
            placed.hash = tag.getLong("file");
            if (tag.contains("box")) placed.box = BoundingBox.CODEC.parse(NbtOps.INSTANCE, tag.get("box")).result().orElse(null);
            return placed;
        }

        boolean isAt(BlockPos pos) {
            return box != null && box.minX() == pos.getX() && box.minY() == pos.getY() && box.minZ() == pos.getZ();
        }

        void set(long hash, BoundingBox box) {
            this.hash = hash;
            this.box = box;
            setDirty();
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            tag.putLong("file", hash);
            if (box != null) tag.put("box", BoundingBox.CODEC.encodeStart(NbtOps.INSTANCE, box).getOrThrow());
            return tag;
        }
    }
}
