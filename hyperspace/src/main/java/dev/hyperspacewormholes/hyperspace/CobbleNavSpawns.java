package dev.hyperspacewormholes.hyperspace;

import com.cobblemon.mod.common.api.pokemon.PokemonProperties;
import com.cobblemon.mod.common.api.spawning.detail.*;
import com.cobblemon.mod.common.api.spawning.position.*;
import com.metacontent.cobblenav.spawndata.*;
import com.metacontent.cobblenav.spawndata.resultdata.SpawnResultData;
import com.metacontent.cobblenav.utils.WeightedBucket;
import java.util.*;
import kotlin.Pair;
import kotlin.ranges.IntRange;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

public class CobbleNavSpawns {
    private static final List<String> BUCKETS = List.of("common", "uncommon", "rare", "ultra-rare");
    private static final String ALPHA_BUCKET = "boss";

    public static Pair<WeightedBucket, List<CheckedSpawnData>> getSpawns(ServerPlayer player, String bucketName) {
        boolean isAlphaBucket = bucketName.equals(ALPHA_BUCKET);
        int index = BUCKETS.indexOf(bucketName);
        if (index < 0 && !isAlphaBucket) return new Pair<>(new WeightedBucket(bucketName, 0f), List.of());

        WorldData.Trip trip = WorldData.trip(player);
        SpawnPool pool = SpawnPool.get(trip);
        List<SpawnEntry> entries;
        if (isAlphaBucket) entries = pool.buckets().stream().flatMap(bucket -> bucket.entries().stream()).distinct().toList();
        else entries = pool.buckets().get(index).entries();
        double total = entries.stream().mapToDouble(entry -> entry.pokemonEntry().weight()).sum();
        List<CheckedSpawnData> list = new ArrayList<>();
        for (SpawnEntry entry : entries) {
            boolean leadsHerd = isAlphaBucket && pool.isRare(entry);
            int stars = trip.getStarsOrOne();
            SpawnDetail detail = leadsHerd ? createHerd(entry, stars) : createSpawn(entry, stars);
            SpawnData data = createData(detail, entry, bucketName, player);
            if (data == null) continue;
            double share = pool.isComplete() ? entry.pokemonEntry().weight() / total : 1.0 / entries.size();
            list.add(new CheckedSpawnData(data, (float) (100 * share)));
        }

        float chance = isAlphaBucket ? trip.alphaChance : pool.getBucketChances(trip.rarity)[index];
        return new Pair<>(new WeightedBucket(bucketName, chance), list);
    }

    private static @Nullable SpawnData createData(SpawnDetail detail, SpawnEntry entry, String bucketName, ServerPlayer player) {
        detail.setId("hyperspace-" + entry.getName().replace(' ', '-'));
        detail.setBucket(bucketName);
        SpawnablePositionType<?> grounded = SpawnablePosition.Companion.getByName("grounded");
        if (grounded != null) detail.setSpawnablePositionType(grounded);
        SpawnResultData result = SpawnResultData.Companion.fromDetail(detail, player);
        if (result == null) return null;
        return new SpawnData(detail.getId(), result, "grounded", bucketName, 1f, null,
                List.of(), List.of(), new BlockConditions(new HashSet<>()), new BlockConditions(new HashSet<>()));
    }

    private static SpawnDetail createSpawn(SpawnEntry entry, int stars) {
        PokemonSpawnDetail detail = new PokemonSpawnDetail();
        detail.setPokemon(PokemonProperties.Companion.parse(entry.getProperties()));
        detail.setLevelRange(new IntRange(DonutBoosts.getMinLevel(stars), DonutBoosts.getMaxLevel(stars)));
        return detail;
    }

    private static SpawnDetail createHerd(SpawnEntry leader, int stars) {
        List<PokemonHerdSpawnDetail.Herdable> members = new ArrayList<>();
        members.add(createMember(leader, true));
        List<SpawnEntry> followers = Spawns.getHerdEntries(leader);
        for (int i = 0; i < Math.max(2, followers.size()); i++) {
            members.add(createMember(followers.get(i % followers.size()), false));
        }

        PokemonHerdSpawnDetail detail = new PokemonHerdSpawnDetail();
        detail.setHerdablePokemon(members);
        detail.setLevelRange(new IntRange(DonutBoosts.getMinLevel(stars), DonutBoosts.getMaxLevel(stars)));
        return detail;
    }

    private static PokemonHerdSpawnDetail.Herdable createMember(SpawnEntry entry, boolean leader) {
        PokemonHerdSpawnDetail.Herdable member = new PokemonHerdSpawnDetail.Herdable();
        member.setPokemon(PokemonProperties.Companion.parse(entry.getProperties()));
        member.setLeader(leader);
        member.setFollower(!leader);
        return member;
    }
}
