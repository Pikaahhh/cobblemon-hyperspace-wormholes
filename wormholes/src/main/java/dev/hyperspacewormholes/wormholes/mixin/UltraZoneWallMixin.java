package dev.hyperspacewormholes.wormholes.mixin;

import dev.hyperspacewormholes.wormholes.ride.UltraZones;
import dev.hyperspacewormholes.wormholes.world.Zone;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Stops players from walking through the edge of a zone. */
@Mixin(Entity.class)
public abstract class UltraZoneWallMixin {
    @Inject(method = "collide", at = @At("RETURN"), cancellable = true)
    private void hyperspace_wormholes$zoneWall(Vec3 wanted, CallbackInfoReturnable<Vec3> cir) {
        Entity self = (Entity) (Object) this;
        Zone zone = UltraZones.of(self.level());
        if (zone == null || !UltraZones.walled(self)) return;
        Vec3 pos = self.position(), move = cir.getReturnValue();
        if (zone.walls() != null) {
            if (!zone.walls().isEmpty() && !(zone.custom() && UltraZones.building(self))) {
                double halfWidth = Math.min(self.getBbWidth() / 2, zone.custom() ? 1 : 0.3);
                Vec3 allowed = zone.stop(pos, move, halfWidth, self.getBbHeight());
                cir.setReturnValue(UltraZones.keepGrounded(self, pos, allowed));
            }
            return;
        }
        if (!UltraZones.allows(zone, self, pos.x, pos.y, pos.z)) return;
        if (UltraZones.allows(zone, self, pos.x + move.x, pos.y + move.y, pos.z + move.z)) return;
        double dy = move.y > 0 ? Math.min(move.y, Math.max(0, zone.ceiling() - pos.y)) : move.y;
        double y = pos.y + dy;
        double dx = UltraZones.allows(zone, self, pos.x + move.x, y, pos.z) ? move.x : 0;
        double dz = UltraZones.allows(zone, self, pos.x, y, pos.z + move.z) ? move.z : 0;
        if (!UltraZones.allows(zone, self, pos.x + dx, y, pos.z + dz)) dz = 0;
        cir.setReturnValue(new Vec3(dx, dy, dz));
    }
}
