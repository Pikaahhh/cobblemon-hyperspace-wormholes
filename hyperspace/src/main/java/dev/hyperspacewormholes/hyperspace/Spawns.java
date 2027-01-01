package dev.hyperspacewormholes.hyperspace;

import com.cobblemon.mod.common.*;
import com.cobblemon.mod.common.api.Priority;
import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.api.pokemon.PokemonProperties;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.pokemon.*;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.ride.WormholePokemon;
import java.util.*;
import kotlin.Unit;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.memory.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.server.*;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

public class Spawns {
    private static final int MAX_NEARBY = 9;
    private static final int START_TICKS = 60;
    private static final int DROP_CLEAR_TICKS = 100;
    private static final float HERD_CHANCE = 0.1f;
    private static final int HERD_RANGE = 8;
    private static final int NEARBY_RANGE = 32;
    private static final int DESPAWN_RANGE = 64;
    private static final String BORN = "hyperspace_born";
    private static final String HERD_LEADER = "hyperspace_herd";

    private static final List<Entity> leftovers = new ArrayList<>();
    private static final Map<Integer, Integer> dropClearTicks = new HashMap<>();
    private static final Map<UUID, Integer> arrivalTicks = new HashMap<>();

    public static void register() {
        CobblemonEvents.ENTITY_SPAWN.subscribe(Priority.NORMAL, event -> {
            if (Hyperspace.inHyperspace(event.getEntity())) event.cancel();
            return Unit.INSTANCE;
        });
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> tick(event.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> loadEntries(event.getServer().getResourceManager()));
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> {
            leftovers.clear();
            dropClearTicks.clear();
            BossCries.clear();
        });
        NeoForge.EVENT_BUS.addListener((OnDatapackSyncEvent event) -> {
            // Runs when someone joins too
            if (event.getPlayer() == null) loadEntries(event.getPlayerList().getServer().getResourceManager());
        });
        Wormholes.onEntityLoad((entity, level) -> {
            if (level.dimension() != Hyperspace.HYPERSPACE || !(entity instanceof PokemonEntity pokemon) || !pokemon.getPokemon().isWild()
                    || HoopaEvent.isEventEntity(entity)) return;
            if (Zones.isLeftover(entity.blockPosition(), pokemon.getPokemon().getPersistentData().getLong(BORN))) leftovers.add(entity);
        });
    }

    private static void loadEntries(ResourceManager resources) {
        MegaForm.loadAllowed(resources);
        SpawnPool.load();
        LegendaryPool.load();
    }

    public static void clearDrops(int island) {
        dropClearTicks.put(island, DROP_CLEAR_TICKS);
    }

    static List<? extends PokemonEntity> getWild(ServerLevel level) {
        return level.getEntities(CobblemonEntities.POKEMON, entity -> entity.getPokemon().isWild());
    }

    private static void tick(MinecraftServer server) {
        // Can't remove entities while they're still loading
        leftovers.forEach(Entity::discard);
        leftovers.clear();
        int now = server.getTickCount();
        BossCries.playEchoes(now);
        ServerLevel hyperspace = server.getLevel(Hyperspace.HYPERSPACE);
        if (hyperspace == null) return;
        if (now % 5 == 0) removeStartingDrops(hyperspace);
        if (now % 10 == 0) removeFarAway(hyperspace);
        if (now % 40 == 0) OtherPlayersLegendaries.sync(hyperspace);
        if (now % 20 != 0) return;
        followHerds(hyperspace);
        arrivalTicks.keySet().removeIf(id -> hyperspace.getPlayerByUUID(id) == null || !WorldData.get(server).trips.containsKey(id));
        for (ServerPlayer player : hyperspace.players()) {
            if (!player.isSpectator() && player.isAlive()) spawnAround(hyperspace, player, now);
        }
    }

    private static void removeStartingDrops(ServerLevel hyperspace) {
        dropClearTicks.keySet().removeIf(island -> !Zones.isZone(island));
        for (int island : dropClearTicks.keySet()) {
            AABB area = new AABB(Zones.getMiddle(island)).inflate(48, 64, 48);
            hyperspace.getEntities((Entity) null, area, Spawns::isDrop).forEach(Entity::discard);
        }
        dropClearTicks.replaceAll((island, ticks) -> ticks - 5);
        dropClearTicks.values().removeIf(ticks -> ticks <= 0);
    }

    private static void removeFarAway(ServerLevel hyperspace) {
        for (PokemonEntity entity : getWild(hyperspace)) {
            boolean keep;
            if (BossSpawns.isBoss(entity.getPokemon())) keep = BossSpawns.isOwnerOnIsland(hyperspace, entity);
            else keep = hyperspace.getNearestPlayer(entity, DESPAWN_RANGE) != null;
            if (!keep) entity.discard();
        }
        hyperspace.getEntities(EntityTypeTest.forClass(Entity.class),
                entity -> isDrop(entity) && hyperspace.getNearestPlayer(entity, DESPAWN_RANGE) == null).forEach(Entity::discard);
    }

    private static boolean isDrop(Entity entity) {
        return entity instanceof ItemEntity || entity instanceof ExperienceOrb;
    }

    private static void spawnAround(ServerLevel level, ServerPlayer player, int now) {
        WorldData.Trip trip = WorldData.trip(player);
        if (HoopaEvent.isRunning(trip.island)) return;
        if (trip.megaPending && BossSpawns.spawnMega(level, player, trip)) trip.megaPending = false;
        if (trip.legendaryPending && !trip.legendaryDone) BossSpawns.spawnLegendaries(level, trip, player);

        if (trip.legendaryPending && !trip.legendaryDone) return;
        if (getWild(level).stream().map(PokemonEntity::getPokemon)
                .anyMatch(pokemon -> BossSpawns.isBoss(pokemon) && player.getUUID().equals(BossSpawns.getOwner(pokemon)))) return;
        if (trip != WorldData.Trip.NONE && now - arrivalTicks.computeIfAbsent(player.getUUID(), id -> now) < START_TICKS) return;

        long nearby = getWild(level).stream().filter(entity -> entity.distanceToSqr(player) < NEARBY_RANGE * NEARBY_RANGE).count();
        for (int i = 0; i < 2 && nearby < trip.powers.getMaxNearby(MAX_NEARBY); i++) {
            if (spawnWild(level, player, trip)) nearby++;
        }
    }

    private static boolean spawnWild(ServerLevel level, ServerPlayer player, WorldData.Trip trip) {
        RandomSource random = level.getRandom();
        SpawnPool pool = SpawnPool.get(trip).filterFor(player);
        SpawnEntry picked = pool.pick(trip.rarity, random);
        if (picked == null) return false;
        if (pool.isRare(picked) && random.nextFloat() < HERD_CHANCE) return spawnHerd(level, picked, player.blockPosition(), trip, random);

        Pokemon pokemon = picked.create(DonutBoosts.rollWildLevel(trip.getStarsOrOne(), random), random);
        rollAlpha(level.getServer(), pokemon, picked, trip.alphaChance, random);
        rollShiny(pokemon, picked, trip, Math.max(1f, Cobblemon.INSTANCE.getConfig().getShinyRate()), random);
        if (!picked.has(PokemonProperties::getScaleModifier)) trip.powers.applySize(pokemon, random);
        return spawnNear(level, pokemon, player.blockPosition(), random) != null;
    }

    private static boolean spawnHerd(ServerLevel level, SpawnEntry picked, BlockPos centre, WorldData.Trip trip, RandomSource random) {
        float shinyRate = Math.max(1f, Cobblemon.INSTANCE.getConfig().getShinyRate());
        Pokemon leader = picked.create(DonutBoosts.getMaxLevel(trip.getStarsOrOne()), random);
        rollAlpha(level.getServer(), leader, picked, 1, random);
        if (!picked.has(PokemonProperties::getHeldItem)) {
            String type = picked.getPrimaryType().getName().toLowerCase(Locale.ROOT);
            PokemonProperties.Companion.parse("held_item=cobblemon:" + type + "_gem").apply(leader);
        }
        rollShiny(leader, picked, trip, shinyRate, random);
        PokemonEntity leaderEntity = spawnNear(level, leader, centre, random);
        if (leaderEntity == null) return false;

        List<SpawnEntry> followerEntries = getHerdEntries(picked);
        int followers = 3 + random.nextInt(3);
        for (int i = 0; i < followers; i++) {
            SpawnEntry followerEntry = followerEntries.get(random.nextInt(followerEntries.size()));
            Pokemon follower = followerEntry.create(DonutBoosts.rollWildLevel(trip.getStarsOrOne(), random), random);
            rollShiny(follower, followerEntry, trip, shinyRate, random);
            if (!followerEntry.has(PokemonProperties::getScaleModifier)) trip.powers.applySize(follower, random);
            follower.getPersistentData().putUUID(HERD_LEADER, leaderEntity.getUUID());
            spawnNear(level, follower, leaderEntity.blockPosition(), random);
        }
        return true;
    }

    static List<SpawnEntry> getHerdEntries(SpawnEntry leader) {
        List<SpawnEntry> kinds = new ArrayList<>();
        Species current = leader.species();
        while (current.getPreEvolution() != null) {
            Species pre = current.getPreEvolution().getSpecies();
            if (!pre.getImplemented() || pre == leader.species() || kinds.stream().anyMatch(kind -> kind.species().equals(pre))) break;
            String id = pre.getResourceIdentifier().toString();
            // Keeps the leader's form if there's one for this stage. Anything with a = was only meant for the leader
            SpawnEntry sameForm = SpawnEntry.of((id + " " + leader.words()).replaceAll(" [^ ]*=[^ ]*", ""));
            kinds.add(sameForm.form() == null ? SpawnEntry.of(id) : sameForm);
            current = pre;
        }
        if (kinds.isEmpty()) return List.of(leader);
        return kinds;
    }

    static void rollAlpha(MinecraftServer server, Pokemon pokemon, SpawnEntry entry, float chance, RandomSource random) {
        if (!entry.has(PokemonProperties::isAlpha) && random.nextFloat() < chance && WormholePokemon.canBeAlpha(server, entry.species())) {
            pokemon.setAlpha(true);
        }
    }

    static void rollShiny(Pokemon pokemon, SpawnEntry entry, WorldData.Trip trip, float oneIn, RandomSource random) {
        if (!entry.has(PokemonProperties::getShiny) && random.nextFloat() < Math.max(1, trip.shinyRolls) / oneIn) pokemon.setShiny(true);
    }

    private static @Nullable PokemonEntity spawnNear(ServerLevel level, Pokemon pokemon, BlockPos centre, RandomSource random) {
        PokemonEntity entity = new PokemonEntity(level, pokemon, CobblemonEntities.POKEMON);
        BlockPos pos = SpawnSpots.findNear(level, centre, entity.getDimensions(entity.getPose()), random);
        if (pos != null && spawnAt(level, entity, pos, random)) return entity;
        return null;
    }

    static boolean spawnAt(ServerLevel level, PokemonEntity entity, BlockPos pos, RandomSource random) {
        entity.getPokemon().getPersistentData().putLong(BORN, level.getGameTime());
        entity.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, random.nextFloat() * 360f, 0f);
        return level.addFreshEntity(entity);
    }

    private static void followHerds(ServerLevel level) {
        for (PokemonEntity entity : getWild(level)) {
            CompoundTag data = entity.getPokemon().getPersistentData();
            if (!data.hasUUID(HERD_LEADER) || entity.isBattling()) continue;
            if (!(level.getEntity(data.getUUID(HERD_LEADER)) instanceof PokemonEntity leader) || !leader.isAlive()) {
                data.remove(HERD_LEADER);
            } else if (entity.distanceToSqr(leader) > HERD_RANGE * HERD_RANGE) {
                entity.addTag(QuickBattles.FIT_PATH);
                entity.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(leader, 0.35f, 3));
            }
        }
    }
}
