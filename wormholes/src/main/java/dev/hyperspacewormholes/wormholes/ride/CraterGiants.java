package dev.hyperspacewormholes.wormholes.ride;

import com.cobblemon.mod.common.api.Priority;
import com.cobblemon.mod.common.api.battles.model.actor.BattleActor;
import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.api.pokemon.PokemonProperties;
import com.cobblemon.mod.common.battles.pokemon.BattlePokemon;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.pokemon.Pokemon;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.world.*;
import java.util.*;
import java.util.function.ToDoubleFunction;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

// There are two sorts of giant Celesteela in the Ultra Crater. Most stand in the big craters as scenery and can't be caught.
// The other one is the Pokemon waiting for you. It's only giant until it's caught
public final class CraterGiants {
    public static final String CATCHABLE_TAG = "hyperspace_wormholes.crater_celesteela";
    private static final String SCENERY_TAG = "hyperspace_wormholes.crater_giant";
    private static final String ORIGINAL_SCALE = "hyperspace_wormholes:crater_scale";
    private static final String CRATER_ASPECT = "hyperspace_crater_giant";
    private static final Set<String> STILL = Set.of(PlantXurkitrees.STATUE);
    private static final Set<String> GIANT = Set.of(CRATER_ASPECT, PlantXurkitrees.STATUE);
    private static final float MIN_SCALE = 5f;
    private static final float MAX_SCALE = 7f;
    private static final float CATCHABLE_SCALE = 4f;
    // The hitbox it gets here instead of its own, in blocks at a scale of 1
    private static final float BODY_WIDTH = 2.5f;
    private static final float BODY_HEIGHT = 6.5f;
    private static final int CHECK_INTERVAL_TICKS = 40;
    private static final int FLOOR_SEARCH_DEPTH = 48;
    private static final double REACH = 40;
    // piece_1 to piece_4 and piece_11, counting from 0 like Spot.kind
    private static final Set<Integer> BIG_CRATER_KINDS = Set.of(0, 1, 2, 3, 10);
    private static final int SAME_SPOT_RANGE = 4;
    private static final Queue<PokemonEntity> TO_SETTLE = new ArrayDeque<>();
    private static final Queue<PokemonEntity> TO_DISCARD = new ArrayDeque<>();

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> {
            TO_SETTLE.clear();
            TO_DISCARD.clear();
        });
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> tick(event.getServer()));
        Wormholes.onEntityLoad((entity, level) -> {
            if (entity instanceof PokemonEntity pokemon) onLoad(pokemon, level);
        });
        CobblemonEvents.POKEMON_CAPTURED.subscribe(Priority.HIGHEST, event -> {
            restoreScale(event.getPokemon());
        });
        CobblemonEvents.BATTLE_STARTED_POST.subscribe(Priority.NORMAL, event -> {
            for (BattleActor actor : event.getBattle().getActors()) {
                for (BattlePokemon pokemon : actor.getPokemonList()) {
                    PokemonEntity entity = pokemon.getEntity();
                    if (entity != null && entity.getTags().contains(CATCHABLE_TAG)) StaticPokemon.swapAspects(entity, STILL, Set.of());
                }
            }
        });
    }

    public static @Nullable EntityDimensions getBodySize(PokemonEntity entity) {
        if (!isCraterGiant(entity)) return null;
        float scale = entity.getPokemon().getForm().getBaseScale() * entity.getPokemon().getScaleModifier();
        return EntityDimensions.scalable(BODY_WIDTH * scale, BODY_HEIGHT * scale);
    }

    static boolean shouldBeGiant(PokemonEntity entity) {
        return entity.level().dimension() == Wormholes.ULTRA_CRATER && StaticPokemon.isSpecies(entity, "celesteela");
    }

    static void makeCatchableGiant(PokemonEntity entity) {
        Pokemon pokemon = entity.getPokemon();
        pokemon.getPersistentData().putFloat(ORIGINAL_SCALE, pokemon.getScaleModifier());
        pokemon.setScaleModifier(CATCHABLE_SCALE);
        entity.addTag(CATCHABLE_TAG);
        StaticPokemon.swapAspects(entity, Set.of(), GIANT);
        entity.refreshDimensions();
    }

    private static void restoreScale(Pokemon pokemon) {
        CompoundTag data = pokemon.getPersistentData();
        if (!data.contains(ORIGINAL_SCALE)) return;
        pokemon.setScaleModifier(data.getFloat(ORIGINAL_SCALE));
        data.remove(ORIGINAL_SCALE);
        StaticPokemon.swapAspects(pokemon, GIANT, Set.of());
    }

    public static boolean isCraterGiant(PokemonEntity entity) {
        return hasGiantAspect(entity) || entity.getPokemon().getAspects().contains(CRATER_ASPECT);
    }

    public static boolean hasGiantAspect(PokemonEntity entity) {
        return entity.getEntityData().get(PokemonEntity.getASPECTS()).contains(CRATER_ASPECT);
    }

    public static boolean isInReach(Player player, PokemonEntity giant) {
        if (!isCraterGiant(giant) || giant.getOwner() != null || player.level() != giant.level()) return false;
        if (OwnEncounters.isHiddenFrom(giant, player)) return false;
        return findLookedAtPos(player, giant).isPresent();
    }

    private static Optional<Vec3> findLookedAtPos(Player player, PokemonEntity giant) {
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getLookAngle().scale(REACH));
        return getBodySize(giant).makeBoundingBox(giant.position()).clip(eye, end);
    }

    public static @Nullable PokemonEntity findLookedAt(Player player) {
        AABB around = player.getBoundingBox().inflate(REACH);
        ToDoubleFunction<PokemonEntity> distance =
                giant -> findLookedAtPos(player, giant).orElseThrow().distanceToSqr(player.getEyePosition());
        return player.level().getEntitiesOfClass(PokemonEntity.class, around, giant -> isInReach(player, giant)).stream()
                .min(Comparator.comparingDouble(distance)).orElse(null);
    }

    private static void onLoad(PokemonEntity pokemon, ServerLevel level) {
        if (pokemon.getTags().contains(CATCHABLE_TAG) && pokemon.getPokemon().getPersistentData().contains(ORIGINAL_SCALE)) {
            StaticPokemon.swapAspects(pokemon, Set.of(), pokemon.isBattling() ? Set.of() : STILL);
            pokemon.refreshDimensions();
        } else if (pokemon.getTags().contains(SCENERY_TAG)) {
            if (!isInGiantCrater(pokemon, level)) {
                TO_DISCARD.add(pokemon);
                return;
            }
            StaticPokemon.swapAspects(pokemon, Set.of(), STILL);
        } else {
            return;
        }
        StaticPokemon.setSpawnYaw(pokemon, pokemon.getYRot());
        TO_SETTLE.add(pokemon);
    }

    private static boolean isInGiantCrater(PokemonEntity pokemon, ServerLevel level) {
        CraterLayout.Spot zone = CraterLayout.getNearestZone(pokemon.getBlockX(), pokemon.getBlockZ());
        for (CraterLayout.Spot crater : getGiantCraters(level, zone)) {
            int dx = Math.abs(crater.x() - pokemon.getBlockX());
            int dz = Math.abs(crater.z() - pokemon.getBlockZ());
            if (dx <= SAME_SPOT_RANGE && dz <= SAME_SPOT_RANGE) return true;
        }
        return false;
    }

    static Vec3 findFloor(ServerLevel level, Vec3 pos) {
        BlockPos top = BlockPos.containing(pos);
        int bottom = Math.max(level.getMinBuildHeight(), top.getY() - FLOOR_SEARCH_DEPTH);
        double floor = Double.NEGATIVE_INFINITY;
        for (BlockPos column : BlockPos.betweenClosed(top.offset(-1, 0, -1), top.offset(1, 0, 1))) {
            BlockPos.MutableBlockPos cursor = column.mutable();
            for (; cursor.getY() >= bottom; cursor.move(Direction.DOWN)) {
                VoxelShape shape = level.getBlockState(cursor).getCollisionShape(level, cursor);
                if (shape.isEmpty()) continue;
                floor = Math.max(floor, cursor.getY() + shape.max(Direction.Axis.Y));
                break;
            }
        }
        if (floor == Double.NEGATIVE_INFINITY) return pos;
        return new Vec3(pos.x, floor, pos.z);
    }

    private static void dropToFloor(PokemonEntity pokemon) {
        if (pokemon.isRemoved()) return;
        Vec3 floor = findFloor((ServerLevel) pokemon.level(), pokemon.position());
        if (Math.abs(floor.y - pokemon.getY()) <= 0.05) return;
        pokemon.moveTo(floor.x, floor.y, floor.z, pokemon.getYRot(), pokemon.getXRot());
    }

    private static List<CraterLayout.Spot> getGiantCraters(ServerLevel level, CraterLayout.Spot zone) {
        return CraterLayout.findGiants(level.getSeed(), zone).stream()
                .filter(crater -> BIG_CRATER_KINDS.contains(crater.kind())).toList();
    }

    private static void tick(MinecraftServer server) {
        while (!TO_DISCARD.isEmpty()) TO_DISCARD.poll().discard();
        while (!TO_SETTLE.isEmpty()) dropToFloor(TO_SETTLE.poll());
        if (server.getTickCount() % CHECK_INTERVAL_TICKS != 0 || !WormholePokemon.isImplemented("celesteela")) return;
        ServerLevel level = server.getLevel(Wormholes.ULTRA_CRATER);
        if (level == null) return;

        Set<Long> seen = new HashSet<>();
        for (ServerPlayer player : level.players()) {
            CraterLayout.Spot zone = CraterLayout.getNearestZone(player.getBlockX(), player.getBlockZ());
            if (!seen.add(ChunkPos.asLong(zone.x(), zone.z()))) continue;
            for (CraterLayout.Spot crater : getGiantCraters(level, zone)) spawnGiant(level, crater.x(), crater.z());
        }
    }

    private static void spawnGiant(ServerLevel level, int x, int z) {
        if (!StaticPokemon.needsScenery(level, x, z, SAME_SPOT_RANGE, SCENERY_TAG)) return;
        long hash = (long) x * 0x9E3779B97F4A7C15L ^ (long) z * 0xC2B2AE3D27D4EB4FL;
        hash ^= hash >>> 31;
        float scale = MIN_SCALE + (MAX_SCALE - MIN_SCALE) * ((hash >>> 40) & 0xFF) / 255f;
        float yaw = ((hash >>> 16) & 0x3FF) * 360f / 1024f;
        try {
            PokemonEntity entity = PokemonProperties.Companion.parse("celesteela").createEntity(level);
            entity.getPokemon().setScaleModifier(scale);
            entity.refreshDimensions();
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            StaticPokemon.standAt(entity, findFloor(level, new Vec3(x + 0.5, y, z + 0.5)), yaw);
            for (Holder<Attribute> speed : List.of(Attributes.MOVEMENT_SPEED, Attributes.FLYING_SPEED)) {
                if (entity.getAttributes().hasAttribute(speed)) entity.getAttribute(speed).setBaseValue(0);
            }
            entity.setNoGravity(true);
            StaticPokemon.swapAspects(entity, Set.of(), STILL);
            StaticPokemon.spawnScenery(entity, SCENERY_TAG, yaw);
        } catch (RuntimeException e) {
            Wormholes.LOGGER.error("Couldn't stand a giant Celesteela in the Ultra Crater", e);
        }
    }
}
