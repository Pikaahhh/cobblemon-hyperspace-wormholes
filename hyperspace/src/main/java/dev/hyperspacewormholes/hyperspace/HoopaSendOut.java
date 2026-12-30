package dev.hyperspacewormholes.hyperspace;

import com.cobblemon.mod.common.api.storage.pc.PCStore;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.net.messages.client.effect.SpawnSnowstormParticlePacket;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.cobblemon.mod.common.util.PlayerExtensionsKt;
import java.util.List;
import kotlin.Unit;
import net.minecraft.core.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.util.Mth;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import org.jetbrains.annotations.Nullable;

final class HoopaSendOut {
    private static final int MAX_WAIT_TICKS = 60;
    private static final double RANGE = 12, MAX_DROP = 5;
    private static final double MIN_DISTORTION_DISTANCE = 2.5;
    private static final double SIDE_OFFSET = 1.1, MAX_FORWARD_OFFSET = 2.5;

    final Vec3 pos;
    final boolean wasOut;
    private final ServerPlayer player;
    private final Pokemon pokemon;
    private boolean fromPC;
    private boolean ready;
    private int waitTicks;
    private @Nullable PokemonEntity hoopa;

    HoopaSendOut(ServerPlayer player, Pokemon pokemon, @Nullable PokemonEntity existingHoopa, Vec3 distortion) {
        this.player = player;
        this.pokemon = pokemon;
        wasOut = existingHoopa != null;
        hoopa = existingHoopa;
        ready = wasOut;
        pos = wasOut ? existingHoopa.position() : findPos(distortion);
    }

    void start() {
        if (wasOut) return;
        if (pokemon.getEntity() != null) pokemon.recall();
        fromPC = pokemon.getStoreCoordinates().get().getStore() instanceof PCStore;
        if (fromPC) {
            sendOutFromPC();
            return;
        }
        pokemon.sendOutWithAnimation(player, player.serverLevel(), pos, null, true, null, entity -> {
            hoopa = entity;
            return Unit.INSTANCE;
        }).thenAccept(entity -> ready = true);
    }

    private void sendOutFromPC() {
        pokemon.sendOut(player.serverLevel(), pos, null, entity -> {
            hoopa = entity;
            entity.setOwnerUUID(player.getUUID());
            entity.getEntityData().set(PokemonEntity.getSPAWN_DIRECTION(), HoopaFeed.getYawTo(pos, player.position()));
            // Beam mode 2 grows it in without a Poke Ball
            entity.setBeamMode(2);
            entity.after(1, () -> {
                entity.setBeamMode(0);
                ready = true;
                return Unit.INSTANCE;
            });
            return Unit.INSTANCE;
        });
        if (hoopa != null) spawnPokeBallParticles(hoopa);
    }

    private static void spawnPokeBallParticles(PokemonEntity hoopa) {
        Vec3 centre = hoopa.position().add(0, hoopa.getBbHeight() / 2, 0);
        for (String effect : List.of("casual/sendflash", "casual/ballsparks", "casual/ballsendsparkle", "ballsparkle")) {
            new SpawnSnowstormParticlePacket(ResourceLocation.fromNamespaceAndPath("cobblemon", "pokeball/" + effect), centre)
                    .sendToPlayers(((ServerLevel) hoopa.level()).getPlayers(player -> player.distanceToSqr(centre) < 64 * 64));
        }
    }

    private Vec3 findPos(Vec3 distortion) {
        Vec3 aimedPos = PlayerExtensionsKt.raycastSafeSendout(player, pokemon, RANGE, MAX_DROP, ClipContext.Fluid.ANY);
        if (aimedPos != null && Math.hypot(aimedPos.x - distortion.x, aimedPos.z - distortion.z) >= MIN_DISTORTION_DISTANCE) {
            return aimedPos;
        }

        Vec3 direction = new Vec3(distortion.x - player.getX(), 0, distortion.z - player.getZ());
        double forward = Mth.clamp(direction.length() * 0.45, 0.5, MAX_FORWARD_OFFSET);
        direction = direction.lengthSqr() < 1.0E-4 ? Vec3.directionFromRotation(0, player.getYRot()) : direction.normalize();
        Vec3 side = new Vec3(-direction.z, 0, direction.x);
        for (double sideways : new double[]{SIDE_OFFSET, -SIDE_OFFSET, SIDE_OFFSET / 2, -SIDE_OFFSET / 2}) {
            Vec3 floor = findFloor(player.level(), player.position().add(side.scale(sideways)).add(direction.scale(forward)));
            if (floor != null) return floor;
        }
        return player.position();
    }

    private static @Nullable Vec3 findFloor(Level level, Vec3 pos) {
        BlockPos.MutableBlockPos block = new BlockPos.MutableBlockPos();
        for (int yOffset = 1; yOffset >= -3; yOffset--) {
            block.set(Mth.floor(pos.x), Mth.floor(pos.y) + yOffset - 1, Mth.floor(pos.z));
            var shape = level.getBlockState(block).getCollisionShape(level, block);
            if (shape.isEmpty()) continue;
            Vec3 top = new Vec3(pos.x, block.getY() + shape.max(Direction.Axis.Y), pos.z);
            if (level.noCollision(new AABB(top.add(-0.4, 0.01, -0.4), top.add(0.4, 1.2, 0.4)))) return top;
            return null;
        }
        return null;
    }

    @Nullable PokemonEntity getHoopa() {
        return hoopa;
    }

    boolean isReady() {
        return hoopa != null && ready;
    }

    boolean waitForHoopa() {
        if (fromPC && hoopa != null) HoopaBody.holdInPlace(hoopa, pos, HoopaFeed.getYawTo(pos, player.position()));
        waitTicks++;
        boolean hoopaGone = hoopa != null && hoopa.isRemoved();
        return !HoopaFeed.isGone(player) && !hoopaGone && waitTicks <= MAX_WAIT_TICKS;
    }

    void recall(float yaw) {
        if (wasOut || pokemon.getEntity() != hoopa) return;
        if (!fromPC) {
            pokemon.tryRecallWithAnimation();
        } else if (HoopaFeed.isGone(player)) {
            pokemon.recall();
        } else {
            HoopaFeed.sendAnimation(hoopa, HoopaFeed.Action.SHRINK, "", yaw);
            spawnPokeBallParticles(hoopa);
            hoopa.after(0.4f, () -> {
                pokemon.recall();
                return Unit.INSTANCE;
            });
        }
    }
}
