package dev.hyperspacewormholes.wormholes.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.*;
import dev.hyperspacewormholes.wormholes.Wormholes;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ChunkGenerator.class)
public abstract class UltraNoStructuresMixin {
    @WrapOperation(method = "createStructures", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/ChunkGeneratorStructureState;possibleStructureSets()Ljava/util/List;"))
    private List<Holder<StructureSet>> hyperspace_wormholes$onlyZones(ChunkGeneratorStructureState state,
                                                                      Operation<List<Holder<StructureSet>>> original) {
        List<Holder<StructureSet>> sets = original.call(state);
        if (!((Object) this instanceof NoiseBasedChunkGenerator noise)) return sets;
        if (!hyperspace_wormholes$isOurs(noise.generatorSettings())) return sets;
        return sets.stream().filter(UltraNoStructuresMixin::hyperspace_wormholes$isOurs).toList();
    }

    @Unique
    private static boolean hyperspace_wormholes$isOurs(Holder<?> holder) {
        return holder.unwrapKey().filter(key -> key.location().getNamespace().equals(Wormholes.MOD_ID)).isPresent();
    }
}
