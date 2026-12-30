package dev.hyperspacewormholes.wormholes.world;

import com.mojang.serialization.*;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.hyperspacewormholes.wormholes.Wormholes;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.structure.*;
import net.minecraft.world.level.levelgen.structure.templatesystem.*;

// Places a zone as a structure made of all its tiles. A big zone can be a few structures and tiles says which part this one
// has. In the file that's 4 numbers, lowest x and z and then highest x and z
public class ZoneStructure extends Structure {
    public static final MapCodec<ZoneStructure> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(settingsCodec(i),
            Codec.STRING.fieldOf("zone").forGetter(s -> s.zone),
            StructureProcessorType.LIST_CODEC.fieldOf("processors").forGetter(s -> s.processors),
            TileRange.CODEC.optionalFieldOf("tiles", TileRange.ALL).forGetter(s -> s.tiles))
            .apply(i, ZoneStructure::new));
    public static final StructureType<ZoneStructure> TYPE = () -> CODEC;

    private record TileRange(int minX, int minZ, int maxX, int maxZ) {
        static final TileRange ALL = new TileRange(0, 0, Integer.MAX_VALUE, Integer.MAX_VALUE);
        static final Codec<TileRange> CODEC = Codec.INT.listOf().comapFlatMap(TileRange::read, TileRange::write);

        private static DataResult<TileRange> read(List<Integer> tiles) {
            if (tiles.size() < 4) return DataResult.error(() -> "A zone's tiles need 4 numbers but there are " + tiles.size());
            return DataResult.success(new TileRange(tiles.get(0), tiles.get(1), tiles.get(2), tiles.get(3)));
        }

        private List<Integer> write() {
            return List.of(minX, minZ, maxX, maxZ);
        }

        boolean contains(int x, int z) {
            return x >= minX && z >= minZ && x <= maxX && z <= maxZ;
        }
    }

    private final String zone;
    private final Holder<StructureProcessorList> processors;
    private final TileRange tiles;

    private ZoneStructure(StructureSettings settings, String zone, Holder<StructureProcessorList> processors, TileRange tiles) {
        super(settings);
        this.zone = zone;
        this.processors = processors;
        this.tiles = tiles;
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        BlockPos middle = context.chunkPos().getMiddleBlockPosition(0);
        List<ZoneTilePiece> pieces = createPieces(middle);
        if (pieces.isEmpty()) return Optional.empty();
        BlockPos start = middle.atY(pieces.getFirst().getBoundingBox().minY());
        return Optional.of(new GenerationStub(start, builder -> pieces.forEach(builder::addPiece)));
    }

    private List<ZoneTilePiece> createPieces(BlockPos middle) {
        Zone home = Zone.get(zone);
        String path = "zones/" + zone;
        CompoundTag data = TemplateTiles.readData(path);
        int[] allTiles = data.getIntArray("tiles");
        int[] corner = data.getIntArray("corner");
        int[] size = data.getIntArray("size");
        int shiftX = data.getIntArray("shift")[0];
        int shiftZ = data.getIntArray("shift")[1];
        BlockPos start = home.getNearest(middle.getX(), middle.getZ()).arrival().subtract(home.arrival())
                .offset(corner[0] - shiftX, corner[1] + data.getInt("bottom"), corner[2] - shiftZ);
        BlockPos end = start.offset(size[0] + shiftX - 1, data.getInt("height") - 1, size[2] + shiftZ - 1);
        ResourceLocation processorsId = processors.unwrapKey().orElseThrow().location();

        List<ZoneTilePiece> pieces = new ArrayList<>();
        int tileSize = TemplateTiles.TILE_SIZE;
        for (int i = 0; i < allTiles.length; i += 3) {
            int tileX = allTiles[i];
            int tileY = allTiles[i + 1];
            int tileZ = allTiles[i + 2];
            if (!tiles.contains(tileX, tileZ)) continue;
            BlockPos from = start.offset(tileX * tileSize, tileY * tileSize, tileZ * tileSize);
            BlockPos to = BlockPos.min(end, from.offset(tileSize - 1, tileSize - 1, tileSize - 1));
            ResourceLocation template = Wormholes.id(TemplateTiles.getTilePath(path, data, i));
            pieces.add(new ZoneTilePiece(template, processorsId, BoundingBox.fromCorners(from, to)));
        }
        return pieces;
    }

    @Override
    public StructureType<?> type() {
        return TYPE;
    }
}
