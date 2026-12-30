package dev.hyperspacewormholes.usum.mixin;

import com.cobblemon.mod.common.client.render.MatrixWrapper;
import com.cobblemon.mod.common.client.render.models.blockbench.*;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.hyperspacewormholes.usum.client.*;
import java.util.Map;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.Entity;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = PosableModel.class, remap = false)
public abstract class BodyLocatorMixin {
    @Inject(method = "updateLocators", at = @At("RETURN"), require = 0)
    private void horizons_movefx$bodyLocators(Entity entity, PosableState state, CallbackInfo ci) {
        MatrixWrapper root = state.getLocatorStates().get("root");
        if (root == null || !(entity instanceof PokemonEntity pokemon) || !pokemon.isBattling()) return;
        if (!((Object) ((PosableModel) (Object) this).getLocatorAccess().getJoint() instanceof ModelPart joint)) return;
        PoseStack motion = new PoseStack();
        ModelMotion.apply(pokemon, state.getPartialTicks(), motion);
        Map<String, Matrix4f> matrices = BodyLocators.compute(joint, root.getMatrix(), motion.last().pose(), entity.getBbHeight());
        for (Map.Entry<String, Matrix4f> entry : matrices.entrySet()) {
            MatrixWrapper locator = state.getLocatorStates().computeIfAbsent(entry.getKey(), name -> new MatrixWrapper());
            locator.updateMatrix(entry.getValue());
            locator.updatePosition(root.getPosition());
        }
    }
}
