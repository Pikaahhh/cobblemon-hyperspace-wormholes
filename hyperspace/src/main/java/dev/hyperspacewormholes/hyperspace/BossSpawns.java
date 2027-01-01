package dev.hyperspacewormholes.hyperspace;

import com.cobblemon.mod.common.CobblemonEntities;
import com.cobblemon.mod.common.api.pokemon.PokemonProperties;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.cobblemon.mod.common.pokemon.properties.UncatchableProperty;
import dev.hyperspacewormholes.wormholes.GameplayConfig;
import dev.hyperspacewormholes.wormholes.modes.HwModes;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.*;
import org.jetbrains.annotations.Nullable;

public class BossSpawns {
    private static final int MEGA_LEVEL = 200;
    private static final float BOSS_SCALE = 2f;
    private static final int CRY_RANGE = 64;

    public static final String GUARD_ABILITY = "hyperspaceguard";
    public static final String GUARD_MARKER = "[hyperspace_wormholes]";

    public static final String BOSS = "hyperspace_boss";
    public static final String OWNER = "hyperspace_owner";
    public static final String REVERT_FORM = "hyperspace_revert";
    public static final String CUSTOM_SIZE = "hyperspace_own_size";
    private static final String MEGA_ASPECT = "hyperspace_mega";

    // The last one is what it goes back to once you've caught it
    private static final Map<String, List<String>> STRONGEST_FORMS = Map.ofEntries(
            Map.entry("mewtwo", List.of("mega_evolution=mega_x", "mega_evolution=mega_y", "mega_evolution=none")),
            Map.entry("rayquaza", List.of("mega_evolution=mega", "mega_evolution=none")),
            Map.entry("latias", List.of("mega_evolution=mega", "mega_evolution=none")),
            Map.entry("latios", List.of("mega_evolution=mega", "mega_evolution=none")),
            Map.entry("groudon", List.of("reversion_state=primal", "reversion_state=standard")),
            Map.entry("kyogre", List.of("reversion_state=primal", "reversion_state=standard")),
            Map.entry("zacian", List.of("behemoth_warrior=crowned", "behemoth_warrior=hero")),
            Map.entry("zamazenta", List.of("behemoth_warrior=crowned", "behemoth_warrior=hero")),
            Map.entry("dialga", List.of("orb_forme=origin", "orb_forme=altered")),
            Map.entry("palkia", List.of("orb_forme=origin", "orb_forme=altered")),
            Map.entry("giratina", List.of("orb_forme=origin", "orb_forme=altered")));

    public static boolean isBoss(Pokemon pokemon) {
        return pokemon.getPersistentData().getBoolean(BOSS);
    }

    public static @Nullable UUID getOwner(Pokemon pokemon) {
        CompoundTag data = pokemon.getPersistentData();
        if (data.hasUUID(OWNER)) return data.getUUID(OWNER);
        return null;
    }

    public static String getMegaAspect(Pokemon pokemon) {
        return pokemon.getPersistentData().getString(MEGA_ASPECT);
    }

    static boolean isOwnerOnIsland(ServerLevel level, PokemonEntity entity) {
        UUID owner = getOwner(entity.getPokemon());
        if (owner == null || !(level.getPlayerByUUID(owner) instanceof ServerPlayer player)) return false;
        int island = Zones.getIslandAt(entity.blockPosition());
        return WorldData.trip(player) != WorldData.Trip.NONE && (island < 0 || island == WorldData.trip(player).island);
    }

    static void spawnLegendaries(ServerLevel level, WorldData.Trip starterTrip, ServerPlayer starter) {
        RandomSource random = level.getRandom();
        SpawnEntry legend = null;
        if (!starterTrip.legendarySpecies.isEmpty()) legend = LegendaryPool.find(starterTrip.legendarySpecies);
        if (legend == null) legend = LegendaryPool.pick(starterTrip.getTypesOrGhost(), starter, random);
        if (legend == null) {
            setLegendaryDone(starterTrip);
            return;
        }

        List<BlockPos> usedPositions = new ArrayList<>(Spawns.getWild(level).stream().filter(entity -> isBoss(entity.getPokemon()))
                .map(Entity::blockPosition).toList());
        for (ServerPlayer player : level.players()) {
            WorldData.Trip trip = WorldData.trip(player);
            if (trip == WorldData.Trip.NONE || trip.island != starterTrip.island || trip.legendaryDone) continue;
            if (!HwModes.hyperspaceLegendaryAvailable(player)) {
                setLegendaryDone(trip);
                HwModes.hyperspaceLegendaryHeld(player);
                continue;
            }
            PokemonEntity boss = new PokemonEntity(level, createBoss(legend, trip, player, random), CobblemonEntities.POKEMON);
            BlockPos pos = null;
            if (Zones.isZone(trip.island)) {
                pos = SpawnSpots.findForBoss(level, Zones.getMiddle(trip.island), boss.getDimensions(boss.getPose()), usedPositions);
            }
            if (pos == null) pos = findNearPlayer(level, player, boss, random);
            if (pos == null || !Spawns.spawnAt(level, boss, pos, random)) continue;
            usedPositions.add(pos);
            setLegendaryDone(trip);
            if (HwModes.playsProgression(player)) HyperspaceAdvancements.fire(player, "legendary");
            BossCries.play(player, legend.species(), random);
            OtherPlayersLegendaries.sync(level);
        }
    }

    private static @Nullable BlockPos findNearPlayer(ServerLevel level, ServerPlayer player, PokemonEntity boss, RandomSource random) {
        EntityDimensions size = boss.getDimensions(boss.getPose());
        BlockPos pos = SpawnSpots.findNear(level, player.blockPosition(), size, random);
        if (pos == null) pos = SpawnSpots.findForBoss(level, player.blockPosition(), size, List.of(player.blockPosition()));
        return pos;
    }

    private static void setLegendaryDone(WorldData.Trip trip) {
        trip.legendaryDone = true;
        trip.legendaryPending = false;
    }

    private static Pokemon createBoss(SpawnEntry legend, WorldData.Trip trip, ServerPlayer owner, RandomSource random) {
        Pokemon pokemon = legend.create(DonutBoosts.rollWildLevel(trip.getStarsOrOne(), random), random);
        CompoundTag data = pokemon.getPersistentData();
        PokemonProperties.Companion.parse("ability=" + GUARD_ABILITY).apply(pokemon);

        List<String> forms = STRONGEST_FORMS.getOrDefault(legend.species().getResourceIdentifier().getPath(), List.of());
        if (!forms.isEmpty() && legend.form() == null && !legend.words().contains(forms.getFirst().split("=")[0] + "=")) {
            int form = RandomSource.create(trip.poolSeed).nextInt(forms.size() - 1);
            PokemonProperties.Companion.parse(forms.get(form)).apply(pokemon);
            data.putString(REVERT_FORM, forms.getLast());
        }

        data.putBoolean(BOSS, true);
        data.putUUID(OWNER, owner.getUUID());
        Spawns.rollAlpha(owner.server, pokemon, legend, Math.max(trip.alphaChance, trip.legendaryAlphaChance), random);
        if (legend.has(PokemonProperties::getScaleModifier)) data.putBoolean(CUSTOM_SIZE, true);
        else pokemon.setScaleModifier(BOSS_SCALE);
        Spawns.rollShiny(pokemon, legend, trip, GameplayConfig.getSpecialShinyRate(GameplayConfig.get().hyperspaceLegendaryShinyOneIn), random);
        pokemon.setCurrentHealth(pokemon.getMaxHealth());
        return pokemon;
    }

    static boolean spawnMega(ServerLevel level, ServerPlayer player, WorldData.Trip trip) {
        RandomSource random = level.getRandom();
        List<MegaForm> pool = getMegaPool(trip);
        if (pool.isEmpty()) return true;
        MegaForm picked = pool.get(random.nextInt(pool.size()));

        Pokemon pokemon = picked.species().create(MEGA_LEVEL);
        PokemonProperties.Companion.parse("mega_evolution=" + picked.aspect()).apply(pokemon);
        PokemonProperties.Companion.parse("ability=hyperspacemega").apply(pokemon);
        UncatchableProperty.INSTANCE.uncatchable().apply(pokemon);
        pokemon.getPersistentData().putString(MEGA_ASPECT, picked.aspect());
        pokemon.setScaleModifier(BOSS_SCALE);
        pokemon.setCurrentHealth(pokemon.getMaxHealth());
        PokemonEntity boss = new PokemonEntity(level, pokemon, CobblemonEntities.POKEMON);
        BlockPos pos = findNearPlayer(level, player, boss, random);
        if (pos == null || !Spawns.spawnAt(level, boss, pos, random)) return false;

        for (ServerPlayer nearbyPlayer : level.players()) {
            if (nearbyPlayer.distanceToSqr(pos.getX(), pos.getY(), pos.getZ()) >= CRY_RANGE * CRY_RANGE) continue;
            BossCries.play(nearbyPlayer, picked.species(), random);
        }
        return true;
    }

    private static List<MegaForm> getMegaPool(WorldData.Trip trip) {
        if (!trip.megaSpecies.isEmpty()) return MegaForm.find(trip.megaSpecies);
        List<MegaForm> all = MegaForm.getAll();
        List<MegaForm> ofType = all.stream().filter(mega -> SpawnEntry.hasType(mega.form().getTypes(), trip.getTypesOrGhost())).toList();
        return ofType.isEmpty() ? all : ofType;
    }
}
