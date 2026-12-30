package dev.hyperspacewormholes.wormholes.mixin;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.hyperspacewormholes.wormholes.client.*;
import java.util.Objects;
import net.minecraft.client.*;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
public abstract class CameraMixin {
    private static final double IN_FRONT = 0.6;
    private static final float DAWN_WINGS_DISTANCE = 14;

    @Shadow private float xRot;
    @Shadow private float yRot;
    @Shadow public abstract Entity getEntity();
    @Shadow protected abstract void setPosition(Vec3 position);
    @Shadow protected abstract void setRotation(float yRot, float xRot);

    @Inject(method = "setup", at = @At("TAIL"))
    private void hyperspace_wormholes$camera(BlockGetter level, Entity entity, boolean detached, boolean mirrored,
                                             float partialTick, CallbackInfo ci) {
        if (!detached && entity.getVehicle() instanceof PokemonEntity mount && hyperspace_wormholes$isNecrozma(mount)
                && !RideCamera.isFused(mount)) {
            float yaw = Mth.rotLerp(partialTick, mount.yBodyRotO, mount.yBodyRot) * Mth.DEG_TO_RAD;
            double ahead = mount.getBbWidth() / 2 + IN_FRONT;
            setPosition(mount.getEyePosition(partialTick).add(-Mth.sin(yaw) * ahead, 0, Mth.cos(yaw) * ahead));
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
    private float hyperspace_wormholes$dawnWingsDistance(float distance) {
        if (Minecraft.getInstance().options.getCameraType() != CameraType.THIRD_PERSON_BACK) return distance;
        if (!(getEntity().getVehicle() instanceof PokemonEntity mount)) return distance;
        if (!hyperspace_wormholes$isNecrozma(mount)) return distance;
        if (!mount.getPokemon().getAspects().contains("dawn-fusion")) return distance;
        return Math.max(distance, DAWN_WINGS_DISTANCE);
    }

    @Unique
    private static boolean hyperspace_wormholes$isNecrozma(PokemonEntity mount) {
        return mount.getPokemon().getSpecies().getResourceIdentifier().getPath().equals("necrozma");
    }
}
