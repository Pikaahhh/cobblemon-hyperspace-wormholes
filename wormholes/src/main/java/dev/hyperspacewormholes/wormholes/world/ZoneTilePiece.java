package dev.hyperspacewormholes.wormholes.world;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.*;
import net.minecraft.world.level.levelgen.structure.pieces.*;
import net.minecraft.world.level.levelgen.structure.templatesystem.*;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;

public class ZoneTilePiece extends StructurePiece {
    public static final StructurePieceType TYPE = (context, tag) -> new ZoneTilePiece(tag);
    // Has to be first or the other processors look at blocks outside of the chunk
    private static final StructureProcessor IN_CHUNK = new StructureProcessor() {
        @Override
        public StructureBlockInfo processBlock(LevelReader level, BlockPos origin, BlockPos pivot, StructureBlockInfo raw,
                                               StructureBlockInfo info, StructurePlaceSettings settings) {
            return settings.getBoundingBox().isInside(info.pos()) ? info : null;
        }

        @Override
        protected StructureProcessorType<?> getType() {
            return null;
        }
    };

    private final ResourceLocation template;
    private final ResourceLocation processors;

    ZoneTilePiece(ResourceLocation template, ResourceLocation processors, BoundingBox box) {
        super(TYPE, 0, box);
        this.template = template;
        this.processors = processors;
    }

    private ZoneTilePiece(CompoundTag tag) {
        super(TYPE, tag);
        template = ResourceLocation.parse(tag.getString("Template"));
        processors = ResourceLocation.parse(tag.getString("Processors"));
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putString("Template", template.toString());
        tag.putString("Processors", processors.toString());
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random,
                            BoundingBox box, ChunkPos chunk, BlockPos pivot) {
        StructurePlaceSettings settings = new StructurePlaceSettings().setIgnoreEntities(true).setKnownShape(true)
                .setLiquidSettings(LiquidSettings.IGNORE_WATERLOGGING).setBoundingBox(box).addProcessor(IN_CHUNK);
        ResourceKey<StructureProcessorList> key = ResourceKey.create(Registries.PROCESSOR_LIST, processors);
        level.registryAccess().registryOrThrow(Registries.PROCESSOR_LIST).getOrThrow(key).list().forEach(settings::addProcessor);

        BlockPos corner = new BlockPos(boundingBox.minX(), boundingBox.minY(), boundingBox.minZ());
        level.getLevel().getStructureManager().getOrCreate(template)
                .placeInWorld(level, corner, pivot, settings, random, Block.UPDATE_CLIENTS);
    }
}
