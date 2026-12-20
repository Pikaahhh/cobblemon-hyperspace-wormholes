package dev.hyperspacewormholes.wormholes.mixin;

import dev.hyperspacewormholes.wormholes.Wormholes;
import net.minecraft.core.Holder;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.List;

/**
 * These worlds are tagged ocean and jungle so Cobblemon spawns the right things, which brings other structures
 * with it. Flat worlds have structure_overrides for that, but a noise generator doesn't.
 */
@Mixin(ChunkGenerator.class)
public abstract class UltraNoStructuresMixin {
    @Redirect(method = "createStructures", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/ChunkGeneratorStructureState;possibleStructureSets()Ljava/util/List;"))
    private List<Holder<StructureSet>> hyperspace_wormholes$onlyZones(ChunkGeneratorStructureState state) {
        List<Holder<StructureSet>> sets = state.possibleStructureSets();
        if (!((Object) this instanceof NoiseBasedChunkGenerator noise
                && noise.generatorSettings().unwrapKey().map(key -> key.location().getNamespace().equals(Wormholes.MOD_ID)).orElse(false))) {
            return sets;
        }
        return sets.stream().filter(set -> set.unwrapKey().map(key -> key.location().getNamespace().equals(Wormholes.MOD_ID)).orElse(false)).toList();
    }
}
