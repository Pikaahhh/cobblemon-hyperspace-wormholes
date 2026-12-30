package dev.hyperspacewormholes.wormholes.mixin;

import dev.hyperspacewormholes.wormholes.client.battlecamera.BattleCamera;
import net.minecraft.client.Camera;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Goes before our other two camera mixins. The last one to move the camera wins
@Mixin(value = Camera.class, priority = 900)
public abstract class BattleCameraMixin {
    @Shadow @Final private static Vector3f FORWARDS;
    @Shadow @Final private static Vector3f UP;
    @Shadow @Final private static Vector3f LEFT;
    @Shadow @Final private Quaternionf rotation;
    @Shadow @Final private Vector3f forwards;
    @Shadow @Final private Vector3f up;
    @Shadow @Final private Vector3f left;
    @Shadow private boolean detached;
    @Shadow protected abstract void setPosition(Vec3 position);
    @Shadow protected abstract void setRotation(float yRot, float xRot);

    @Inject(method = "setup", at = @At("TAIL"), require = 0)
    private void hyperspace_wormholes$battleCamera(BlockGetter level, Entity entity, boolean thirdPerson, boolean mirrored,
                                                   float partialTick, CallbackInfo ci) {
        BattleCamera.Shot shot = BattleCamera.updateShot(partialTick);
        if (shot == null) return;
        detached = true;
        setRotation(shot.yaw(), shot.pitch());
        if (Math.abs(shot.roll()) > 0.01f) {
            float yaw = shot.yaw() * Mth.DEG_TO_RAD;
            float pitch = shot.pitch() * Mth.DEG_TO_RAD;
            rotation.rotationYXZ(Mth.PI - yaw, -pitch, -shot.roll() * Mth.DEG_TO_RAD);
            FORWARDS.rotate(rotation, forwards);
            UP.rotate(rotation, up);
            LEFT.rotate(rotation, left);
        }
        setPosition(shot.position());
    }
}
