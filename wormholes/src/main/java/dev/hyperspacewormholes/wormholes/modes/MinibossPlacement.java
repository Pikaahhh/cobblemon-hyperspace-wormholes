package dev.hyperspacewormholes.wormholes.modes;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.pokemon.*;
import com.cobblemon.mod.common.util.PlayerExtensionsKt;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.boss.*;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.server.level.*;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

final class MinibossPlacement {
    private static final double GAP_BETWEEN_POKEMON = 4;
    private static final double GAP_TO_TRAINER = 2;
    private static final double SIZE_MARGIN = 1.25;
    private static final double MAX_BEAST_BACK = 8;
    private static final double BACK_STEP = 1;

    private static final double SEAT_GAP = 3;
    private static final int SEAT_SEARCH_STEPS = 3;
    private static final double[] SEAT_SIDES = {0, 1.5, -1.5, 3, -3};
    private static final double GROUND_SEARCH_UP = 3;
    private static final double GROUND_SEARCH_DOWN = 4;
    private static final double SEAT_HALF_WIDTH = 0.6;
    private static final double SEAT_HEIGHT = 1.8;

    private MinibossPlacement() {}

    static @Nullable MinibossStages.Stage moveToStage(Boss boss, ServerPlayer player, PokemonEntity entity, @Nullable UUID lead) {
        ServerLevel level = (ServerLevel) entity.level();
        MinibossStages.Stage baseStage = MinibossStages.find(level, entity.position());
        if (baseStage == null) return null;
        MinibossStages.Stage stage = spreadStage(level, baseStage, entity, getLeadRoom(player, lead));
        if (!canStandAt(level, stage.pokemon()) || !canStandAt(level, stage.player())) {
            Wormholes.LOGGER.warn("[progression] {}'s miniboss stage isn't standable here ({} / {}): finding a spot instead",
                    level.dimension().location(), stage.pokemon(), stage.player());
            return null;
        }

        Vec3 beastPos = stage.ultraBeast();
        Vec3 playerPos = stage.player();
        if (beastPos != null) {
            float yaw = getYawTo(beastPos, playerPos);
            boss.moveHome(beastPos, yaw);
            entity.getEntityData().set(PokemonEntity.getSPAWN_DIRECTION(), Mth.wrapDegrees(yaw));
        }
        player.teleportTo(level, playerPos.x, playerPos.y, playerPos.z, Set.of(), getYawTo(playerPos, entity.position()), 0f);
        boss.reserveSendOutSpot(player.getUUID(), stage.pokemon());
        return stage;
    }

    private static MinibossStages.Stage spreadStage(ServerLevel level, MinibossStages.Stage stage, PokemonEntity entity, double leadRoom) {
        boolean canMoveBeast = stage.ultraBeast() != null;
        Vec3 beastPos = canMoveBeast ? stage.ultraBeast() : entity.position();
        Vec3 toPokemon = stage.pokemon().subtract(beastPos).multiply(1, 0, 1);
        Vec3 toPlayer = stage.player().subtract(beastPos).multiply(1, 0, 1);
        double pokemonDistance = toPokemon.length();
        double playerDistance = toPlayer.length();
        if (pokemonDistance < 0.5 || playerDistance < 0.5) return stage;

        double beastRoom = getRoom(entity.getBbWidth(), entity.getBbHeight());
        double neededDistance = Math.max(pokemonDistance, beastRoom + leadRoom + GAP_BETWEEN_POKEMON);
        double trainerGap = Math.max(playerDistance - pokemonDistance, leadRoom + GAP_TO_TRAINER);
        Vec3 pokemonDir = toPokemon.scale(1 / pokemonDistance);
        Vec3 playerDir = toPlayer.scale(1 / playerDistance);

        Vec3 oldMiddle = beastPos.add(pokemonDir.scale(pokemonDistance / 2));
        Vec3 cameraOffset = beastPos.add(stage.camera().position()).subtract(oldMiddle);
        Vec3 lookOffset = beastPos.add(stage.camera().look()).subtract(oldMiddle);

        double maxBack = canMoveBeast ? MAX_BEAST_BACK : 0;
        for (double back = 0; back <= maxBack; back += BACK_STEP) {
            double newDistance = Math.max(pokemonDistance, neededDistance - back);
            Vec3 newBeastPos = back > 0 ? findGroundNear(level, beastPos.subtract(pokemonDir.scale(back))) : beastPos;
            Vec3 pokemonPos = findGroundNear(level, beastPos.add(pokemonDir.scale(newDistance)).with(Direction.Axis.Y, stage.pokemon().y));
            Vec3 playerPos = findGroundNear(level,
                    beastPos.add(playerDir.scale(newDistance + trainerGap)).with(Direction.Axis.Y, stage.player().y));
            if (newBeastPos == null || pokemonPos == null || playerPos == null) continue;
            if (back > 0 && !canStandAt(level, newBeastPos)) continue;
            if (!canStandAt(level, pokemonPos) || !canStandAt(level, playerPos)) continue;

            double stretch = (newDistance + back) / pokemonDistance;
            Vec3 newMiddle = beastPos.add(pokemonDir.scale((newDistance - back) / 2));
            Vec3 cameraPos = newMiddle.add(cameraOffset.scale(stretch));
            Vec3 lookPos = newMiddle.add(lookOffset.scale(stretch));
            if (!canCameraSee(level, cameraPos, newBeastPos, pokemonPos, entity)) continue;
            BossCamera camera = new BossCamera(cameraPos.subtract(newBeastPos), lookPos.subtract(newBeastPos), stage.camera().fov(),
                    BossCamera.Facing.WORLD);
            return new MinibossStages.Stage(canMoveBeast ? newBeastPos : null, pokemonPos, playerPos, camera);
        }
        return stage;
    }

    private static double getRoom(double width, double height) {
        return Math.max(width, height) / 2 * SIZE_MARGIN;
    }

    private static double getLeadRoom(ServerPlayer player, @Nullable UUID lead) {
        List<Pokemon> healthy = new ArrayList<>();
        for (Pokemon pokemon : PlayerExtensionsKt.party(player)) {
            if (!pokemon.isFainted()) healthy.add(pokemon);
        }
        if (healthy.isEmpty()) return 1;
        Pokemon leadPokemon = healthy.stream().filter(pokemon -> pokemon.getUuid().equals(lead)).findFirst().orElse(healthy.getFirst());
        FormData form = leadPokemon.getForm();
        return getRoom(form.getHitbox().width() * form.getBaseScale() * leadPokemon.getScaleModifier(),
                form.getHitbox().height() * form.getBaseScale() * leadPokemon.getScaleModifier());
    }

    static boolean findSeat(Boss boss, ServerPlayer player, PokemonEntity entity) {
        ServerLevel level = (ServerLevel) entity.level();
        Vec3 beastPos = entity.position();
        Vec3 beastCentre = beastPos.add(0, entity.getBbHeight() / 2, 0);
        Vec3 toPlayer = player.position().subtract(beastPos).multiply(1, 0, 1);
        double playerDistance = toPlayer.length();
        Vec3 dir = Vec3.directionFromRotation(0, entity.getYRot()).multiply(1, 0, 1).normalize();
        if (playerDistance > 0.5) dir = toPlayer.scale(1 / playerDistance);
        Vec3 side = new Vec3(-dir.z, 0, dir.x);
        double top = Math.max(beastPos.y, player.getY()) + GROUND_SEARCH_UP;
        double bottom = Math.min(beastPos.y, player.getY()) - GROUND_SEARCH_DOWN;

        for (double distance : getSeatDistances(entity.getBbWidth() / 2, playerDistance)) {
            for (double sideways : SEAT_SIDES) {
                Vec3 pos = beastPos.add(dir.scale(distance)).add(side.scale(sideways));
                Vec3 seat = findGround(level, pos, top, bottom);
                if (seat == null || !hasClearLine(level, seat.add(0, 1, 0), beastCentre, entity)) continue;
                boss.reserveSendOutSpot(player.getUUID(), seat);
                return true;
            }
        }
        return false;
    }

    private static List<Double> getSeatDistances(double beastRadius, double playerDistance) {
        double best = beastRadius + SEAT_GAP;
        double min = beastRadius + 1;
        double max = Math.max(min, Math.min(best + 3, playerDistance - 1));
        List<Double> distances = new ArrayList<>(List.of(Math.min(best, max)));
        for (int step = 1; step <= SEAT_SEARCH_STEPS; step++) {
            if (best - step >= min) distances.add(best - step);
            if (best + step <= max) distances.add(best + step);
        }
        return distances;
    }

    static void keepApart(PokemonEntity beast, Boss boss) {
        for (ServerPlayer player : boss.getPlayers()) {
            for (PokemonEntity out : Bosses.getSentOut(player)) {
                if (out.level() == beast.level()) keepApart(beast, boss, player, out);
            }
        }
    }

    private static void keepApart(PokemonEntity beast, Boss boss, ServerPlayer player, PokemonEntity out) {
        ServerLevel level = (ServerLevel) beast.level();
        Vec3 away = out.position().subtract(beast.position()).multiply(1, 0, 1);
        double distance = away.length();
        double beastRoom = getRoom(beast.getBbWidth(), beast.getBbHeight());
        double neededDistance = beastRoom + getRoom(out.getBbWidth(), out.getBbHeight()) + GAP_BETWEEN_POKEMON - 0.5;
        if (distance >= neededDistance - 0.25) return;

        if (distance < 0.05) away = player.position().subtract(beast.position()).multiply(1, 0, 1);
        if (away.lengthSqr() < 1e-4) away = Vec3.directionFromRotation(0, beast.getYRot()).multiply(1, 0, 1);
        Vec3 dir = away.normalize();
        Vec3 newPos = beast.position().add(dir.scale(neededDistance));
        Vec3 groundPos = findGroundNear(level, newPos.with(Direction.Axis.Y, out.getY()));
        if (groundPos == null) {
            Vec3 newBeastPos = findGroundNear(level, beast.position().subtract(dir.scale(neededDistance - distance)));
            if (newBeastPos != null) {
                boss.moveHome(newBeastPos, getYawTo(newBeastPos, out.position()));
                return;
            }
        }

        float yaw = getYawTo(newPos, beast.position());
        out.setDeltaMovement(Vec3.ZERO);
        out.moveTo(newPos.x, groundPos != null ? groundPos.y : out.getY(), newPos.z, yaw, out.getXRot());
        setYaw(out, yaw);
    }

    static void setYaw(PokemonEntity entity, float yaw) {
        entity.getNavigation().stop();
        entity.setYRot(yaw);
        entity.setYBodyRot(yaw);
        entity.setYHeadRot(yaw);
    }

    static float getYawTo(Vec3 from, Vec3 to) {
        return (float) (Mth.atan2(from.x - to.x, to.z - from.z) * Mth.RAD_TO_DEG);
    }

    private static @Nullable Vec3 findGroundNear(ServerLevel level, Vec3 pos) {
        return findGround(level, pos, pos.y + GROUND_SEARCH_UP, pos.y - GROUND_SEARCH_DOWN);
    }

    private static @Nullable Vec3 findGround(ServerLevel level, Vec3 pos, double top, double bottom) {
        for (int y = Mth.floor(top); y >= Mth.floor(bottom); y--) {
            VoxelShape below = getCollisionShape(level, BlockPos.containing(pos.x, y - 1, pos.z));
            if (below.isEmpty()) continue;
            Vec3 feet = new Vec3(pos.x, y - 1 + below.max(Direction.Axis.Y), pos.z);
            if (level.noCollision(getStandingBox(feet))) return feet;
        }
        return null;
    }

    private static boolean canStandAt(ServerLevel level, Vec3 feet) {
        return !getCollisionShape(level, BlockPos.containing(feet.x, feet.y - 0.5, feet.z)).isEmpty()
                && level.noCollision(getStandingBox(feet));
    }

    private static VoxelShape getCollisionShape(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).getCollisionShape(level, pos);
    }

    private static AABB getStandingBox(Vec3 feet) {
        return new AABB(feet.x - SEAT_HALF_WIDTH, feet.y + 0.01, feet.z - SEAT_HALF_WIDTH,
                feet.x + SEAT_HALF_WIDTH, feet.y + SEAT_HEIGHT, feet.z + SEAT_HALF_WIDTH);
    }

    static boolean canCameraSee(ServerLevel level, Vec3 cameraPos, Vec3 beastPos, Vec3 pokemonPos, PokemonEntity entity) {
        return level.noCollision(new AABB(cameraPos, cameraPos).inflate(0.3))
                && hasClearLine(level, cameraPos, beastPos.add(0, entity.getBbHeight() / 2, 0), entity)
                && hasClearLine(level, cameraPos, pokemonPos.add(0, 0.6, 0), entity);
    }

    private static boolean hasClearLine(ServerLevel level, Vec3 from, Vec3 to, PokemonEntity entity) {
        ClipContext line = new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, entity);
        return level.clip(line).getType() == HitResult.Type.MISS;
    }
}
