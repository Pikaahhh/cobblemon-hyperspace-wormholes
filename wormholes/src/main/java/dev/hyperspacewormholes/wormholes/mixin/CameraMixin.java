package dev.hyperspacewormholes.wormholes.mixin;

import com.cobblemon.mod.common.duck.RidePassenger;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.hyperspacewormholes.wormholes.client.*;
import java.util.Objects;
import net.minecraft.client.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow private float xRot;
    @Shadow private float yRot;
    @Shadow public abstract Entity getEntity();
    @Shadow protected abstract void setPosition(Vec3 position);
    @Shadow protected abstract void setRotation(float yRot, float xRot);

    @Inject(method = "setup", at = @At("TAIL"))
    private void hyperspace_wormholes$camera(BlockGetter level, Entity entity, boolean detached, boolean mirrored,
                                             float partialTick, CallbackInfo ci) {
        Vec3 eyes = detached ? null : RiderPoses.getEyes(entity, partialTick);
        if (eyes != null) {
            setPosition(eyes);
            // Cobblemon works out what you can click on from here
            ((RidePassenger) entity).cobblemon$setRideEyePos(eyes);
        }

        RideCamera.View arrival = RiderArrivalClient.getCamera(partialTick);
        if (arrival != null) {
            setRotation(arrival.yaw(), arrival.pitch());
            setPosition(arrival.eye());
        }
        if (detached && RideClient.isActive()) {
            RideCamera.View view = RideCamera.getView(Objects.requireNonNullElse(entity.getVehicle(), entity), partialTick);
            setRotation(view.yaw(), view.pitch());
            setPosition(view.eye());
        }

        float[] shake = BurnsSkyClient.getShake(partialTick);
        if (shake != null) setRotation(yRot + shake[0], xRot + shake[1]);
    }

    // If another camera mod replaced this call it only stays closer, that's no reason to crash
    @ModifyArg(method = "setup", require = 0,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;getMaxZoom(F)F"))
    private float hyperspace_wormholes$makeRoomForRiders(float distance) {
        if (Minecraft.getInstance().options.getCameraType() != CameraType.THIRD_PERSON_BACK) return distance;
        if (!(getEntity().getVehicle() instanceof PokemonEntity mount)) return distance;
        ChainedMount chained = ChainedMount.get(mount.getPokemon());
        // You can't see past Dawn Wings up close even on your own
        if (chained == null || chained != ChainedMount.DAWN_WINGS && mount.getPassengers().size() < 2) return distance;
        return Math.max(distance, chained.cameraDistance);
    }
}
