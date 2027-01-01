package dev.hyperspacewormholes.wormholes.ride;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.entity.WormholeEntity;
import java.util.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

public final class PokemonArrivals {
    private static final int OPENS_AT = 40;
    private static final int DROPS_AT = OPENS_AT + 15;
    private static final int DESCENT_TICKS = 50;
    private static final int LANDS_AT = DROPS_AT + DESCENT_TICKS;
    static final int TICKS_UNTIL_CLOSED = LANDS_AT + 10 + WormholeEntity.CLOSE_TICKS;
    private static final int PORTAL_HALF_WIDTH = 3;
    private static final int PORTAL_DEPTH = 4;
    private static final double MAX_DROP = 7;
    static final double PORTAL_GAP = 0.4;
    private static final float FACING_DOWN = 90f;
    private static final String NEEDS_GRAVITY_TAG = "hyperspace_wormholes.needs_gravity";
    private static final String NEEDS_AI_TAG = "hyperspace_wormholes.needs_ai";
    private static final List<Emergence> ACTIVE = new ArrayList<>();

    private static final class Emergence {
        final PokemonEntity entity;
        final Vec3 landingPos;
        final float yaw;
        final WormholeKind type;
        final boolean rainbow;
        Vec3 startPos;
        int age;

        Emergence(PokemonEntity entity, Vec3 landingPos, float yaw, WormholeKind type, boolean rainbow) {
            this.entity = entity;
            this.landingPos = landingPos;
            this.yaw = yaw;
            this.type = type;
            this.rainbow = rainbow;
        }

        ServerLevel level() {
            return (ServerLevel) entity.level();
        }
    }

    static void start(PokemonEntity entity, Vec3 landingPos, float yaw, WormholeKind type, boolean rainbow) {
        entity.setPos(landingPos);
        ACTIVE.add(new Emergence(entity, landingPos, yaw, type, rainbow));
    }

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> ACTIVE.removeIf(PokemonArrivals::tickUntilDone));
        ServerEntityEvents.ENTITY_LOAD.register(PokemonArrivals::onLoad);
    }

    // If the chunk unloads on the way down, the Pokemon gets saved floating there with no AI
    private static void onLoad(Entity entity, ServerLevel level) {
        if (!(entity instanceof PokemonEntity pokemon) || ACTIVE.stream().anyMatch(arrival -> arrival.entity == pokemon)) return;
        letGo(pokemon);
    }

    private static void letGo(PokemonEntity entity) {
        if (entity.removeTag(NEEDS_GRAVITY_TAG)) entity.setNoGravity(false);
        if (entity.removeTag(NEEDS_AI_TAG)) entity.setNoAi(false);
    }

    private static boolean tickUntilDone(Emergence arrival) {
        PokemonEntity entity = arrival.entity;
        arrival.age++;
        if (arrival.age == OPENS_AT) openPortal(arrival);
        if (arrival.age == DROPS_AT) dropPokemon(arrival);
        if (arrival.age <= DROPS_AT) return false;
        if (entity.isRemoved()) return true;

        float remaining = 1 - Math.min(1f, (arrival.age - DROPS_AT) / (float) DESCENT_TICKS);
        entity.setPos(arrival.startPos.lerp(arrival.landingPos, 1 - remaining * remaining));
        entity.setDeltaMovement(Vec3.ZERO);
        entity.setYRot(arrival.yaw);
        entity.setYBodyRot(arrival.yaw);
        entity.fallDistance = 0;
        if (arrival.age < LANDS_AT) return false;
        letGo(entity);
        return true;
    }

    private static void openPortal(Emergence arrival) {
        PokemonEntity entity = arrival.entity;
        ServerLevel level = arrival.level();
        double dropHeight = 0;
        for (double height = 0.5; height <= MAX_DROP; height += 0.5) {
            entity.setPos(arrival.landingPos.add(0, height, 0));
            if (!level.noCollision(entity)) break;
            dropHeight = height;
        }
        entity.setPos(arrival.landingPos);
        double portalHeight = entity.getBbHeight() + PORTAL_GAP;
        while (dropHeight > 0 && !isPortalClear(level, arrival.landingPos.add(0, dropHeight + portalHeight, 0))) {
            dropHeight -= 0.5;
        }
        arrival.startPos = arrival.landingPos.add(0, dropHeight, 0);
        Vec3 portalPos = arrival.startPos.add(0, portalHeight, 0);
        if (!isPortalClear(level, portalPos)) clearPortal(level, portalPos);

        WormholeEntity portal = Wormholes.WORMHOLE.create(level);
        portal.setDecorative(true);
        portal.setKind(arrival.type);
        portal.setRainbow(arrival.rainbow);
        portal.setLifetime(TICKS_UNTIL_CLOSED - OPENS_AT);
        portal.moveTo(portalPos.x, portalPos.y - WormholeEntity.SIZE / 2, portalPos.z, arrival.yaw, FACING_DOWN);
        OwnEncounters.copyOwner(portal, entity);
        level.addFreshEntity(portal);
        OwnEncounters.runForViewerOf(entity, () -> WormholeSounds.playOpen(level, portalPos, 0.5f, 1.9f));
    }

    private static void dropPokemon(Emergence arrival) {
        PokemonEntity entity = arrival.entity;
        Vec3 startPos = arrival.startPos;
        entity.moveTo(startPos.x, startPos.y, startPos.z, arrival.yaw, 0f);
        if (!entity.isNoGravity()) entity.addTag(NEEDS_GRAVITY_TAG);
        if (!entity.isNoAi()) entity.addTag(NEEDS_AI_TAG);
        entity.setNoGravity(true);
        entity.setNoAi(true);
        arrival.level().addFreshEntity(entity);
        OwnEncounters.runForViewerOf(entity, () -> {
            ServerLevel level = arrival.level();
            level.playSound(null, startPos.x, startPos.y, startPos.z, SoundEvents.PORTAL_TRAVEL, SoundSource.NEUTRAL, 0.3f, 1.8f);
            if (arrival.type != WormholeType.GOLD && arrival.type != WormholeType.WHITE) return;
            SoundEvent cry = SoundEvent.createVariableRangeEvent(LegendRoar.getCryId(entity.getPokemon()));
            level.playSound(null, startPos.x, startPos.y, startPos.z, cry, SoundSource.NEUTRAL, 3f, 1f);
        });
    }

    static boolean isPortalClear(ServerLevel level, Vec3 portalPos) {
        for (BlockPos pos : getPortalBlocks(portalPos)) {
            if (LandingGround.isBlocked(level, pos)) return false;
        }
        return true;
    }

    private static void clearPortal(ServerLevel level, Vec3 portalPos) {
        for (BlockPos pos : getPortalBlocks(portalPos)) {
            if (!LandingClearing.isClearableGrowth(level.getBlockState(pos))) continue;
            level.setBlockAndUpdate(pos, LandingClearing.getEmptyBlock(level));
        }
    }

    private static Iterable<BlockPos> getPortalBlocks(Vec3 portalPos) {
        BlockPos centre = BlockPos.containing(portalPos);
        BlockPos from = centre.offset(-PORTAL_HALF_WIDTH, 0, -PORTAL_HALF_WIDTH);
        BlockPos to = centre.offset(PORTAL_HALF_WIDTH, PORTAL_DEPTH, PORTAL_HALF_WIDTH);
        return BlockPos.betweenClosed(from, to);
    }

    public static void finishAll() {
        for (Emergence arrival : ACTIVE) {
            if (arrival.age < DROPS_AT) {
                StaticPokemon.standAt(arrival.entity, arrival.landingPos, arrival.yaw);
                arrival.level().addFreshEntity(arrival.entity);
            } else if (!arrival.entity.isRemoved()) {
                arrival.entity.setPos(arrival.landingPos);
                letGo(arrival.entity);
            }
        }
        ACTIVE.clear();
    }
}
