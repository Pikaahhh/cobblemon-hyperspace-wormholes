package dev.hyperspacewormholes.wormholes.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.*;
import dev.hyperspacewormholes.wormholes.lodestone.LodestoneBlock;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(Blocks.class)
public class LodestoneBlockMixin {
    @WrapOperation(method = "<clinit>", at = @At(value = "NEW", ordinal = 0,
            target = "(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)Lnet/minecraft/world/level/block/Block;"),
            slice = @Slice(from = @At(value = "CONSTANT", args = "stringValue=lodestone")))
    private static Block hyperspace_wormholes$lodestone(BlockBehaviour.Properties properties, Operation<Block> original) {
        return new LodestoneBlock(properties);
    }
}
