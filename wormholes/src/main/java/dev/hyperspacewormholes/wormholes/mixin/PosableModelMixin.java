package dev.hyperspacewormholes.wormholes.mixin;

import com.cobblemon.mod.common.client.render.models.blockbench.*;
import com.cobblemon.mod.common.client.render.models.blockbench.pose.Pose;
import com.cobblemon.mod.common.entity.PosableEntity;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.hyperspacewormholes.wormholes.client.*;
import dev.hyperspacewormholes.wormholes.client.cinematic.Cinematics;
import dev.hyperspacewormholes.wormholes.client.render.ModePoses;
import dev.hyperspacewormholes.wormholes.ride.UltraWarpRules;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(value = PosableModel.class, remap = false)
public abstract class PosableModelMixin {
    private static final float NECK_LIFT = 18f * Mth.DEG_TO_RAD;
    private static final float HEAD_LIFT = 10f * Mth.DEG_TO_RAD;
    private static final float JAW_DROP = 35f * Mth.DEG_TO_RAD;
    private static final float SKY_CHEST_LIFT = 15f * Mth.DEG_TO_RAD;
    private static final float SKY_NECK_LIFT = 40f * Mth.DEG_TO_RAD;
    private static final float SKY_HEAD_LIFT = 30f * Mth.DEG_TO_RAD;

    // They only lean into it when they're sprinting, and nobody's holding sprint in an Ultra Wormhole
    @Inject(method = "validatePose", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$sprintInTunnel(PosableEntity entity, PosableState state, CallbackInfoReturnable<Pose> cir) {
        if (!(entity instanceof PokemonEntity mount) || !mount.isVehicle() || !UltraWarpRules.inWarp(mount)) return;
        ChainedMount type = ChainedMount.get(mount.getPokemon());
        String name;
        if (type == ChainedMount.NECROZMA) name = "ride-run";
        else if (type == ChainedMount.ULTRA_NECROZMA) name = "ride-walking";
        else return;
        Pose pose = ((PosableModel) (Object) this).getPoses().get(name);
        if (pose == null) return;
        if (!name.equals(state.getCurrentPose())) state.setPose(name);
        cir.setReturnValue(pose);
    }

    @Inject(method = "applyAnimations", at = @At("TAIL"))
    private void hyperspace_wormholes$pose(Entity entity, PosableState state, float limbSwing, float limbSwingAmount,
                                           float ageInTicks, float headYaw, float headPitch, CallbackInfo ci) {
        PosableModel model = (PosableModel) (Object) this;
        if (entity == null) {
            ModePoses.applyPose(model, state);
            return;
        }
        if (entity instanceof PokemonEntity pokemon) RiderPoses.update(pokemon, model, state);
        if (RoarClient.isAnyRoaring() || !BurnsSkyClient.runs().isEmpty()) {
            float partialTick = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
            hyperspace_wormholes$roar(model.getRelevantPartsByName(), RoarClient.getRoarAmount(entity, partialTick),
                    BurnsSkyClient.getHeadLift(entity, partialTick));
            BurnsSkyClient.trackMouth(entity, model, state);
        }
        Cinematics.trackModel(entity, model, state);
    }

    @Unique
    private static void hyperspace_wormholes$roar(Map<String, ModelPart> parts, float roar, float sky) {
        float amount = Math.max(roar, sky);
        if (amount <= 0f) return;
        float neckLift = Math.max(NECK_LIFT * roar, SKY_NECK_LIFT * sky);
        float headLift = Math.max(HEAD_LIFT * roar, SKY_HEAD_LIFT * sky);
        hyperspace_wormholes$tilt(parts, "torso_upper", -SKY_CHEST_LIFT * sky);
        hyperspace_wormholes$tilt(parts, "neck", -neckLift);
        hyperspace_wormholes$tilt(parts, "head", parts.containsKey("neck") ? -headLift : -neckLift - headLift);
        hyperspace_wormholes$tilt(parts, "jaw", JAW_DROP * amount);
        if (amount <= 0.3f) return;
        for (String name : List.of("mouth_open", "mouth_open2")) {
            ModelPart mouth = parts.get(name);
            if (mouth == null) continue;
            mouth.visible = true;
            mouth.xScale = 1f;
            mouth.yScale = 1f;
            mouth.zScale = 1f;
        }
    }

    @Unique
    private static void hyperspace_wormholes$tilt(Map<String, ModelPart> parts, String name, float by) {
        if (parts.containsKey(name)) parts.get(name).xRot += by;
    }
}
