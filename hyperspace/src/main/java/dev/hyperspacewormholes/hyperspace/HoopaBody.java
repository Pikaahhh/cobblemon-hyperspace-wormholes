package dev.hyperspacewormholes.hyperspace;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;

// Places on Hoopa's model are in pixels, how far left, up and forward they are from its feet
final class HoopaBody {
    private static final double PIXELS_PER_BLOCK = 16;

    record Wrist(Vec3 pos, Vec3 direction, Quaternionf rotation) {}

    private HoopaBody() {}

    static double getScale(PokemonEntity hoopa) {
        return hoopa.getPokemon().getForm().getBaseScale() * hoopa.getPokemon().getEffectiveScale() / PIXELS_PER_BLOCK;
    }

    static Vec3 getHandPos(PokemonEntity hoopa, Vec3 hoopaPos, float yaw, Vec3 pixels) {
        return hoopaPos.add(rotateByYaw(yaw, pixels).scale(getScale(hoopa)));
    }

    static Vec3 rotateByYaw(float yaw, Vec3 offset) {
        Vec3 forward = Vec3.directionFromRotation(0, yaw);
        Vec3 left = new Vec3(forward.z, 0, -forward.x);
        return left.scale(offset.x).add(0, offset.y, 0).add(forward.scale(offset.z));
    }

    static Quaternionf rotateByYaw(float yaw, Quaternionfc rotation) {
        return new Quaternionf().rotationY((float) Math.toRadians(-yaw)).mul(rotation);
    }

    static void holdInPlace(PokemonEntity pokemon, Vec3 pos, float yaw) {
        pokemon.getNavigation().stop();
        pokemon.setDeltaMovement(Vec3.ZERO);
        pokemon.setPos(pos);
        pokemon.getBrain().eraseMemory(MemoryModuleType.LOOK_TARGET);
        setYaw(pokemon, yaw);
        pokemon.setXRot(0);
    }

    static void turnTowards(PokemonEntity pokemon, Vec3 pos, float maxTurn) {
        setYaw(pokemon, Mth.approachDegrees(pokemon.getYRot(), HoopaFeed.getYawTo(pokemon.position(), pos), maxTurn));
    }

    static void setYaw(PokemonEntity pokemon, float yaw) {
        pokemon.setYRot(yaw);
        pokemon.setYBodyRot(yaw);
        pokemon.setYHeadRot(yaw);
        pokemon.yRotO = yaw;
        pokemon.yBodyRotO = yaw;
        pokemon.yHeadRotO = yaw;
    }
}
