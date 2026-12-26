package dev.hyperspacewormholes.wormholes.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.hyperspacewormholes.wormholes.Wormholes;
import net.minecraft.core.Holder;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;

/** Stops other mods' and vanilla's structures from generating in our Ultra worlds. */
@Mixin(ChunkGenerator.class)
public abstract class UltraNoStructuresMixin {
    @WrapOperation(method = "createStructures", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/ChunkGeneratorStructureState;possibleStructureSets()Ljava/util/List;"))
    private List<Holder<StructureSet>> hyperspace_wormholes$onlyZones(ChunkGeneratorStructureState state,
                                                                         Operation<List<Holder<StructureSet>>> original) {
        List<Holder<StructureSet>> sets = original.call(state);
        if (!((Object) this instanceof NoiseBasedChunkGenerator noise)) return sets;
        boolean ourWorld = noise.generatorSettings().unwrapKey()
                .map(key -> key.location().getNamespace().equals(Wormholes.MOD_ID)).orElse(false);
        if (!ourWorld) return sets;
        return sets.stream()
                .filter(set -> set.unwrapKey().map(key -> key.location().getNamespace().equals(Wormholes.MOD_ID)).orElse(false))
                .toList();
    }
}
