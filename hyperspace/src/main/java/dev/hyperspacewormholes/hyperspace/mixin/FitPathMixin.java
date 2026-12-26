package dev.hyperspacewormholes.hyperspace.mixin;

import com.cobblemon.mod.common.pokemon.ai.OmniPathNodeMaker;
import net.minecraft.core.Direction;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.NodeEvaluator;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Stops tagged Pokemon from pathing through gaps too small for them. */
@Mixin(value = OmniPathNodeMaker.class, remap = false)
public abstract class FitPathMixin extends NodeEvaluator {
    @Inject(method = "findAcceptedNodeWalk(IIIIDLnet/minecraft/core/Direction;Lnet/minecraft/world/level/pathfinder/PathType;)Lnet/minecraft/world/level/pathfinder/Node;",
            at = @At("RETURN"), cancellable = true, require = 0)
    private void hyperspace_wormholes$fits(int x, int y, int z, int step, double floor, Direction direction, PathType type,
                                           CallbackInfoReturnable<Node> cir) {
        Node node = cir.getReturnValue();
        if (node == null || mob == null || !mob.getTags().contains("hyperspace_wormholes_fit_path")) return;
        float width = mob.getBbWidth();
        if (width <= 1) return;
        double half = (width - 0.1) / 2, offset = (int) (width + 1) * 0.5;
        double centreX = node.x + offset, centreZ = node.z + offset;
        AABB box = new AABB(centreX - half, node.y + 0.55, centreZ - half,
                centreX + half, node.y + Math.max(mob.getBbHeight(), 0.65), centreZ + half);
        if (!mob.level().noCollision(mob, box)) cir.setReturnValue(null);
    }
}
