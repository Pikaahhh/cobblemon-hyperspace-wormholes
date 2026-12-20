package dev.hyperspacewormholes.wormholes.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.entity.EntityAccess;
import net.minecraft.world.level.entity.EntitySection;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.stream.Stream;

/**
 * The game walks a live list of entities here while it calls out to mods, so one removing an entity throws a
 * ConcurrentModificationException. This walks a copy. The lambda is matched by pattern, as its number depends on
 * the ones before it.
 */
@Mixin(PersistentEntitySectionManager.class)
public abstract class EntitySectionSnapshotMixin {
    @WrapOperation(method = "/^lambda\\$updateChunkStatus\\$\\d+$/",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/entity/EntitySection;getEntities()Ljava/util/stream/Stream;"))
    private Stream<EntityAccess> hyperspace_wormholes$snapshot(EntitySection<EntityAccess> section,
                                                               Operation<Stream<EntityAccess>> original) {
        return original.call(section).toList().stream().filter(e -> !(e instanceof Entity entity && entity.isRemoved()));
    }
}
