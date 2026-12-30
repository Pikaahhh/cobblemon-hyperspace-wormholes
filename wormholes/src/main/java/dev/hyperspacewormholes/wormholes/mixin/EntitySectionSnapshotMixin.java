package dev.hyperspacewormholes.wormholes.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.*;
import java.util.stream.Stream;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.entity.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

// Removing an entity during the loop crashes the game
@Mixin(PersistentEntitySectionManager.class)
public abstract class EntitySectionSnapshotMixin {
    @WrapOperation(method = "/^lambda\\$updateChunkStatus\\$\\d+$/",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/entity/EntitySection;getEntities()Ljava/util/stream/Stream;"))
    private Stream<EntityAccess> hyperspace_wormholes$snapshot(EntitySection<EntityAccess> section,
                                                               Operation<Stream<EntityAccess>> original) {
        return original.call(section).toList().stream()
                .filter(access -> !(access instanceof Entity entity && entity.isRemoved()));
    }
}
