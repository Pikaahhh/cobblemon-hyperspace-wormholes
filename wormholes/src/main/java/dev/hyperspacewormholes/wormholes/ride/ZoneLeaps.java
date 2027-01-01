package dev.hyperspacewormholes.wormholes.ride;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.world.Zone;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

public final class ZoneLeaps {
    private static final String LEAP_TAG = "hyperspace_wormholes.leap";
    private static final double START_DISTANCE = 24;
    private static final double REVEAL_RANGE = 7;
    private static final double LEAP_SPEED = 1.4;
    private static final double LANDS_IN_FRONT = 2;
    private static final int RUMBLE_TICKS = 60;
    private static final int TAKE_OFF_TICK = RUMBLE_TICKS + 14;
    private static final int JUMP_ANIMATION_LEAD = 13;
    private static final int AIR_ANIMATION_TICKS = 24;
    private static final int WALL_SEARCH_RANGE = 12;
    private static final List<Leap> LEAPS = new ArrayList<>();

    private static final class Leap {
        final PokemonEntity entity;
        Vec3 spot;
        Vec3 startPos;
        int ticks = -1;

        Leap(PokemonEntity entity, Vec3 spot) {
            this.entity = entity;
            this.spot = spot;
        }

        boolean tickUntilDone() {
            if (entity.isRemoved()) return true;
            if (ticks < 0) {
                if (OwnEncounters.getNearestPlayer(entity, spot, REVEAL_RANGE) == null) return false;
                ticks = 0;
                startPos = entity.position();
                spot = findLanding(level(), spot, startPos);
                OwnEncounters.runForViewerOf(entity, () -> WormholeSounds.playRumble(level(), startPos));
            }

            ticks++;
            int airTicks = ticks - TAKE_OFF_TICK;
            if (ticks == RUMBLE_TICKS) WormholeSounds.playCry(entity);
            if (airTicks == 1 - JUMP_ANIMATION_LEAD) playAnimation(entity, "jump");
            if (airTicks <= 0) return false;

            if (airTicks == 1) entity.setNoGravity(true);
            if ((airTicks - 1) % AIR_ANIMATION_TICKS == 0) playAnimation(entity, "air");
            double leapLength = Math.max(1, Math.ceil(startPos.distanceTo(spot) / LEAP_SPEED));
            double progress = Math.min(1, airTicks / leapLength);
            double leapHeight = Math.max(4, 0.3 * (spot.y - startPos.y) + 6);
            Vec3 pos = startPos.lerp(spot, progress).add(0, leapHeight * 4 * progress * (1 - progress), 0);
            WildsShadows.place(entity, pos, WildsShadows.getYawTo(startPos, spot));
            if (progress >= 1) land();
            return progress >= 1;
        }

        private void land() {
            OwnEncounters.runForViewerOf(entity, () -> WildsShadows.playThud(level(), spot, 2f, 0.7f, 24, 0.9, 0.06));
            Player player = OwnEncounters.getNearestPlayer(entity, spot, -1);
            float yaw = player != null ? WildsShadows.getYawTo(spot, player.position()) : entity.getYRot();
            WildsShadows.place(entity, spot, yaw);
            entity.setNoGravity(false);
            entity.removeTag(LEAP_TAG);
            playAnimation(entity, "land");
        }

        ServerLevel level() {
            return (ServerLevel) entity.level();
        }
    }

    public static void register() {
        Wormholes.onEntityLoad(ZoneLeaps::onLoad);
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> LEAPS.removeIf(Leap::tickUntilDone));
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> LEAPS.clear());
    }

    static boolean isLeapWorld(Level level) {
        return level.dimension() == Wormholes.ULTRA_JUNGLE;
    }

    static void hideAwayFrom(ServerLevel level, PokemonEntity entity, Zone zone, Vec3 arrival) {
        Vec3 spot = zone.getStandingPos(zone.spot());
        Vec3 away = new Vec3(spot.x - arrival.x, 0, spot.z - arrival.z);
        double baseAngle = 0;
        if (away.lengthSqr() > 1e-6) baseAngle = Mth.atan2(away.z, away.x);

        int x = 0;
        int z = 0;
        for (int step = 0; step < 12; step++) {
            double angle = baseAngle + Math.toRadians(30 * ((step + 1) / 2) * (step % 2 == 0 ? 1 : -1));
            x = Mth.floor(spot.x + Math.cos(angle) * START_DISTANCE);
            z = Mth.floor(spot.z + Math.sin(angle) * START_DISTANCE);
            if (!zone.hasBlockAtOrBelow(x, level.getMaxBuildHeight(), z)) break;
        }

        level.getChunk(x >> 4, z >> 4);
        int surface = LandingGround.getGeneratedHeight(level, Heightmap.Types.WORLD_SURFACE_WG, x, z);
        int ground = Math.max(level.getSeaLevel(), surface);
        StaticPokemon.standAt(entity, new Vec3(x + 0.5, ground, z + 0.5), WildsShadows.getYawTo(new Vec3(x, ground, z), spot));
        entity.setNoAi(true);
        entity.addTag(LEAP_TAG);
        level.addFreshEntity(entity);
    }

    private static void onLoad(Entity entity, ServerLevel level) {
        if (!(entity instanceof PokemonEntity pokemon) || !pokemon.getTags().contains(LEAP_TAG)) return;
        if (LEAPS.stream().anyMatch(leap -> leap.entity == pokemon)) return;
        if (!isLeapWorld(level)) {
            pokemon.removeTag(LEAP_TAG);
            return;
        }
        Zone zone = UltraZones.getZone(level).getNearest(pokemon.getX(), pokemon.getZ());
        if (zone.spot() != null) LEAPS.add(new Leap(pokemon, zone.getStandingPos(zone.spot())));
    }

    private static Vec3 findLanding(ServerLevel level, Vec3 spot, Vec3 from) {
        boolean alongX = Math.abs(spot.x - from.x) > Math.abs(spot.z - from.z);
        Vec3 pos;
        if (alongX) {
            double x = spot.x - LANDS_IN_FRONT * Math.signum(spot.x - from.x);
            pos = new Vec3(x, spot.y, getMiddleBetweenWalls(level, spot, Direction.Axis.Z));
        } else {
            double z = spot.z - LANDS_IN_FRONT * Math.signum(spot.z - from.z);
            pos = new Vec3(getMiddleBetweenWalls(level, spot, Direction.Axis.X), spot.y, z);
        }
        BlockPos below = BlockPos.containing(pos.x, pos.y - 0.5, pos.z);
        boolean hasGround = !level.getBlockState(below).getCollisionShape(level, below).isEmpty();
        if (hasGround && LandingGround.isPassable(level, BlockPos.containing(pos))) return pos;
        return spot;
    }

    private static double getMiddleBetweenWalls(ServerLevel level, Vec3 spot, Direction.Axis axis) {
        BlockPos feet = BlockPos.containing(spot);
        int low = getDistanceToWall(level, feet, Direction.fromAxisAndDirection(axis, Direction.AxisDirection.NEGATIVE));
        int high = getDistanceToWall(level, feet, Direction.fromAxisAndDirection(axis, Direction.AxisDirection.POSITIVE));
        if (low == 0 || high == 0) return spot.get(axis);
        return feet.get(axis) + (1 + high - low) / 2.0;
    }

    private static int getDistanceToWall(ServerLevel level, BlockPos from, Direction side) {
        for (int distance = 1; distance <= WALL_SEARCH_RANGE; distance++) {
            if (!LandingGround.isPassable(level, from.relative(side, distance))) return distance;
        }
        return 0;
    }

    private static void playAnimation(PokemonEntity entity, String animation) {
        String group = entity.getPokemon().getSpecies().getResourceIdentifier().getPath() + "_leap";
        entity.playAnimation("q.bedrock_primary('" + group + "', '" + animation + "', q.curve('one'))", List.of());
    }
}
