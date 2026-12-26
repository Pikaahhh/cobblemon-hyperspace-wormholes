package dev.hyperspacewormholes.hyperspace.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Gives access to the game's pick block method. */
@Mixin(Minecraft.class)
public interface MinecraftAccessor {
    @Invoker("pickBlock")
    void hyperspace_wormholes$pickBlock();
}
