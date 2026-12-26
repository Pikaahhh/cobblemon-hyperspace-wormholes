package dev.hyperspacewormholes.hyperspace;

import com.cobblemon.mod.common.api.pokemon.PokemonProperties;
import com.cobblemon.mod.common.api.spawning.detail.PokemonHerdSpawnDetail;
import com.cobblemon.mod.common.api.spawning.detail.PokemonSpawnDetail;
import com.cobblemon.mod.common.api.spawning.detail.SpawnDetail;
import com.cobblemon.mod.common.api.spawning.position.SpawnablePosition;
import com.cobblemon.mod.common.api.spawning.position.SpawnablePositionType;
import com.metacontent.cobblenav.spawndata.BlockConditions;
import com.metacontent.cobblenav.spawndata.CheckedSpawnData;
import com.metacontent.cobblenav.spawndata.SpawnData;
import com.metacontent.cobblenav.spawndata.resultdata.SpawnResultData;
import com.metacontent.cobblenav.utils.WeightedBucket;
import kotlin.Pair;
import kotlin.ranges.IntRange;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

/** Shows your trip's spawns in CobbleNav's list while you're in Hyperspace. */
public class CobbleNavSpawns {
    private static final List<String> BUCKETS = List.of("common", "uncommon", "rare", "ultra-rare");
    private static final String ALPHA_BUCKET = "boss";

    public static Pair<WeightedBucket, List<CheckedSpawnData>> check(ServerPlayer player, String bucketName) {
        if (!player.level().dimension().equals(Hyperspace.HYPERSPACE)) return null;
        boolean alpha = bucketName.equals(ALPHA_BUCKET);
        int index = alpha ? 0 : BUCKETS.indexOf(bucketName);
        if (index < 0) return new Pair<>(new WeightedBucket(bucketName, 0f), List.of());

        WorldData.Trip trip = WorldData.get(player.server).trips.get(player.getUUID());
        int stars = Spawns.stars(trip);
        List<List<Spawns.Listed>> buckets = Spawns.pool(trip);
        IntRange levels = new IntRange(DonutBoosts.minLevel(stars), DonutBoosts.maxLevel(stars));
        SpawnablePositionType<?> grounded = SpawnablePosition.Companion.getByName("grounded");
        List<Spawns.Listed> pool = alpha ? buckets.stream().flatMap(List::stream).distinct().toList() : buckets.get(index);
        List<CheckedSpawnData> list = new ArrayList<>();
        for (Spawns.Listed entry : pool) {
            SpawnDetail detail;
            if (alpha && (buckets.get(2).contains(entry) || buckets.get(3).contains(entry))) {
                PokemonHerdSpawnDetail herd = new PokemonHerdSpawnDetail();
                List<PokemonHerdSpawnDetail.Herdable> members = new ArrayList<>();
                members.add(member(entry, true));
                List<Spawns.Listed> kinds = Spawns.herdKinds(entry);
                for (int i = 0; i < Math.max(2, kinds.size()); i++) members.add(member(kinds.get(i % kinds.size()), false));
                herd.setHerdablePokemon(members);
                herd.setLevelRange(levels);
                detail = herd;
            } else {
                PokemonSpawnDetail single = new PokemonSpawnDetail();
                single.setPokemon(PokemonProperties.Companion.parse(entry.properties()));
                single.setLevelRange(levels);
                detail = single;
            }
            detail.setId("hyperspace-" + entry.name().replace(' ', '-'));
            detail.setBucket(bucketName);
            if (grounded != null) detail.setSpawnablePositionType(grounded);

            SpawnResultData result = SpawnResultData.Companion.fromDetail(detail, player);
            if (result == null) continue;
            SpawnData data = new SpawnData(detail.getId(), result, "grounded", bucketName, 1f, null,
                    List.of(), List.of(), new BlockConditions(new HashSet<>()), new BlockConditions(new HashSet<>()));
            double share = 1.0 / pool.size();
            if (Spawns.wholeList(trip)) {
                share = entry.entry().weight() / pool.stream().mapToDouble(other -> other.entry().weight()).sum();
            }
            list.add(new CheckedSpawnData(data, (float) (100 * share)));
        }
        float chance = alpha ? Spawns.alphaChance(trip)
                : Spawns.bucketChances(buckets, Spawns.rarity(trip), Spawns.wholeList(trip))[index];
        return new Pair<>(new WeightedBucket(bucketName, chance), list);
    }

    private static PokemonHerdSpawnDetail.Herdable member(Spawns.Listed entry, boolean leader) {
        PokemonHerdSpawnDetail.Herdable member = new PokemonHerdSpawnDetail.Herdable();
        member.setPokemon(PokemonProperties.Companion.parse(entry.properties()));
        member.setLeader(leader);
        member.setFollower(!leader);
        return member;
    }
}
