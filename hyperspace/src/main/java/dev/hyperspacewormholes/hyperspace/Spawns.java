package dev.hyperspacewormholes.hyperspace;

import com.cobblemon.mod.common.Cobblemon;
import com.cobblemon.mod.common.CobblemonEntities;
import com.cobblemon.mod.common.api.Priority;
import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.api.pokemon.PokemonProperties;
import com.cobblemon.mod.common.api.pokemon.PokemonSpecies;
import com.cobblemon.mod.common.api.pokemon.evolution.Evolution;
import com.cobblemon.mod.common.api.types.ElementalType;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.pokemon.FormData;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.cobblemon.mod.common.pokemon.Species;
import com.cobblemon.mod.common.pokemon.properties.UncatchableProperty;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.hyperspacewormholes.wormholes.GameplayConfig;
import dev.hyperspacewormholes.wormholes.PokemonEntry;
import dev.hyperspacewormholes.wormholes.PokemonTags;
import dev.hyperspacewormholes.wormholes.modes.HwModes;
import dev.hyperspacewormholes.wormholes.ride.WormholePokemon;
import kotlin.Unit;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.io.Reader;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.IntStream;

/** Spawns the wild Pokemon and bosses in Hyperspace. */
public class Spawns {
    public static int maxNearby = 9;
    private static final int[] POOL_SIZES = {3, 2, 2, 1};
    private static final int[] BAND_LOW = {0, 341, 461, 541};
    private static final int[] BAND_HIGH = {340, 460, 540, Integer.MAX_VALUE};
    private static final int MAX_POOLS = 64;
    public static final String HERD = "hyperspace_herd";
    public static float herdChance = 0.1f;
    public static int megaLevel = 200;
    private static final Set<String> NOT_SPAWNED = Set.of("cosmog", "cosmoem", "solgaleo", "lunala");
    private static final Set<String> MONUMENT_LEGENDS = Set.of(
            "articuno", "zapdos", "moltres", "mew", "celebi", "entei", "raikou", "suicune", "lugia", "hooh",
            "latias", "latios", "regirock", "regice", "registeel", "uxie", "mesprit", "azelf", "dialga", "palkia",
            "giratina", "heatran", "regigigas", "cresselia", "darkrai", "victini", "cobalion", "terrakion",
            "virizion", "reshiram", "zekrom", "kyurem", "keldeo", "meloetta", "enamorus", "hoopa", "xerneas",
            "yveltal", "cosmog", "marshadow", "zacian", "zamazenta", "eternatus", "regieleki", "regidrago",
            "glastrier", "spectrier", "calyrex", "wochien", "chienpao", "tinglu", "chiyu");
    public static final String GUARD = "hyperspaceguard";
    public static final String GUARD_MARKER = "[hyperspace_wormholes]";

    public static final String BOSS = "hyperspace_boss";
    public static final String BORN = "hyperspace_born";
    private static final Set<String> MEGA_MODS = Set.of("mega_showdown", "zamega");
    private static final Set<String> EXTRA_MEGAS = Set.of("rayquaza mega");
    private static Set<String> allowedMegas = Set.of();
    private static final List<Entity> leftovers = new ArrayList<>();
    public static final String MEGA = "hyperspace_mega";
    public static final String OWNER = "hyperspace_owner";
    public static final String REVERT = "hyperspace_revert";
    public static final String OWN_SIZE = "hyperspace_own_size";
    public static final Set<String> PARADOX_LEGENDS = Set.of("walkingwake", "ironleaves", "gougingfire", "ragingbolt",
            "ironboulder", "ironcrown");
    private static final Map<String, String[]> STRONGEST = Map.ofEntries(
            Map.entry("mewtwo", new String[]{"mega_evolution=mega_x", "mega_evolution=mega_y", "mega_evolution=none"}),
            Map.entry("rayquaza", new String[]{"mega_evolution=mega", "mega_evolution=none"}),
            Map.entry("latias", new String[]{"mega_evolution=mega", "mega_evolution=none"}),
            Map.entry("latios", new String[]{"mega_evolution=mega", "mega_evolution=none"}),
            Map.entry("groudon", new String[]{"reversion_state=primal", "reversion_state=standard"}),
            Map.entry("kyogre", new String[]{"reversion_state=primal", "reversion_state=standard"}),
            Map.entry("zacian", new String[]{"behemoth_warrior=crowned", "behemoth_warrior=hero"}),
            Map.entry("zamazenta", new String[]{"behemoth_warrior=crowned", "behemoth_warrior=hero"}),
            Map.entry("dialga", new String[]{"orb_forme=origin", "orb_forme=altered"}),
            Map.entry("palkia", new String[]{"orb_forme=origin", "orb_forme=altered"}),
            Map.entry("giratina", new String[]{"orb_forme=origin", "orb_forme=altered"}));

    private static List<Listed> tagged = List.of();
    private static List<Listed> legendTagged = List.of();
    private static final Map<String, List<List<Listed>>> pools = new HashMap<>();
    private static final Map<String, Boolean> wholeLists = new HashMap<>();
    private static int loads;
    private static final Map<Integer, Integer> sweeping = new HashMap<>();

    public record Listed(Species species, String words, FormData form, PokemonEntry entry) {
        public String name() {
            String id = species.getResourceIdentifier().toString().replaceFirst("^cobblemon:", "");
            return words.isEmpty() ? id : id + " " + words;
        }

        public String properties() {
            return "species=" + species.getResourceIdentifier() + (words.isEmpty() ? "" : " " + words);
        }

        public Iterable<ElementalType> types() {
            return form == null ? species.getTypes() : form.getTypes();
        }

        public ElementalType primaryType() {
            return form == null ? species.getPrimaryType() : form.getPrimaryType();
        }

        String shown() {
            String id = species.getResourceIdentifier().toString();
            return form == null || form.getAspects().isEmpty() ? id : id + " " + String.join(" ", form.getAspects());
        }

        int bst() {
            Map<?, Integer> stats = form == null ? species.getBaseStats() : form.getBaseStats();
            return stats.values().stream().mapToInt(Integer::intValue).sum();
        }

        public Pokemon create(int level, RandomSource random) {
            int own = entry.level(level, random);
            if (words.isEmpty()) return species.create(own);
            PokemonProperties properties = PokemonProperties.Companion.parse(properties());
            properties.setLevel(own);
            return properties.create();
        }
    }

    private record Echo(ServerPlayer player, Holder<SoundEvent> sound, int at, float volume) {
    }

    private static final float[] ECHOES = {0.55f, 0.3f, 0.15f};
    private static final List<Echo> echoes = new ArrayList<>();
    private static final Map<UUID, Integer> arrived = new HashMap<>();

    public static void register() {
        CobblemonEvents.ENTITY_SPAWN.subscribe(Priority.NORMAL, event -> {
            if (event.getEntity().level().dimension().equals(Hyperspace.HYPERSPACE)) event.cancel();
            return Unit.INSTANCE;
        });
        ServerTickEvents.END_SERVER_TICK.register(Spawns::tick);
        ServerLifecycleEvents.SERVER_STARTED.register(server -> load(server.getResourceManager()));
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resources, success) -> load(server.getResourceManager()));
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (!level.dimension().equals(Hyperspace.HYPERSPACE)) return;
            if (!(entity instanceof PokemonEntity pokemon) || !pokemon.getPokemon().isWild()) return;
            if (HoopaEvent.ours(entity)) return;
            long born = pokemon.getPokemon().getPersistentData().getLong(BORN);
            if (Zones.leftover(entity.blockPosition(), born)) leftovers.add(entity);
        });
    }

    private static void tick(MinecraftServer server) {
        for (Entity entity : leftovers) entity.discard();
        leftovers.clear();

        int now = server.getTickCount();
        echoes.removeIf(echo -> {
            if (now < echo.at()) return false;
            ServerPlayer player = echo.player();
            if (!player.isRemoved()) {
                player.connection.send(new ClientboundSoundPacket(echo.sound(), SoundSource.NEUTRAL,
                        player.getX(), player.getY(), player.getZ(), echo.volume(), 1f, player.getRandom().nextLong()));
            }
            return true;
        });

        ServerLevel hyperspace = server.getLevel(Hyperspace.HYPERSPACE);
        if (hyperspace == null) return;

        if (now % 5 == 0) {
            sweeping.entrySet().removeIf(entry -> {
                AABB box = new AABB(Zones.middle(entry.getKey())).inflate(48, 64, 48);
                for (Entity entity : hyperspace.getEntities((Entity) null, box, Spawns::isLoose)) entity.discard();
                entry.setValue(entry.getValue() - 5);
                return entry.getValue() <= 0;
            });
        }

        WorldData data = WorldData.get(server);
        if (now % 10 == 0) {
            for (PokemonEntity entity : wild(hyperspace)) {
                boolean keep = isBoss(entity.getPokemon()) ? ownerHere(hyperspace, data, entity)
                        : hyperspace.getNearestPlayer(entity, 64) != null;
                if (!keep) entity.discard();
            }
            clearLooseItems(hyperspace);
        }
        if (now % 40 == 0) OtherPlayersLegendaries.sync(hyperspace);
        if (now % 20 != 0) return;
        followHerds(hyperspace);

        arrived.keySet().removeIf(id -> hyperspace.getPlayerByUUID(id) == null || !data.trips.containsKey(id));
        for (ServerPlayer player : hyperspace.players()) {
            if (player.isSpectator() || !player.isAlive()) continue;
            WorldData.Trip trip = data.trips.get(player.getUUID());
            if (trip != null && HoopaEvent.held(trip.island)) continue;
            if (trip != null && trip.megaPending && spawnMega(hyperspace, player, trip)) {
                trip.megaPending = false;
                data.setDirty();
            }
            if (trip != null && !trip.legendaryDone && trip.legendaryPending) spawnLegendary(hyperspace, data, trip, player);
            if (ownsBoss(hyperspace, player) || trip != null && !trip.legendaryDone && trip.legendaryPending) continue;
            if (trip != null && now - arrived.computeIfAbsent(player.getUUID(), id -> now) < 60) continue;

            int nearby = (int) wild(hyperspace).stream().filter(entity -> entity.distanceToSqr(player) < 32 * 32).count();
            int cap = trip == null ? maxNearby : trip.powers.nearbyCap(maxNearby);
            for (int i = 0; i < 2 && nearby < cap; i++) {
                if (spawn(hyperspace, player, trip)) nearby++;
            }
        }
    }

    public static void sweep(int island) {
        sweeping.put(island, 100);
    }

    private static void clearLooseItems(ServerLevel level) {
        List<Entity> loose = new ArrayList<>();
        for (Entity entity : level.getAllEntities()) {
            if (isLoose(entity) && level.getNearestPlayer(entity, 64) == null) loose.add(entity);
        }
        for (Entity entity : loose) entity.discard();
    }

    private static boolean isLoose(Entity entity) {
        return entity instanceof ItemEntity || entity instanceof ExperienceOrb;
    }

    public static boolean isBoss(Pokemon pokemon) {
        CompoundTag data = pokemon.getPersistentData();
        return data != null && data.getBoolean(BOSS);
    }

    public static String megaBoss(Pokemon pokemon) {
        CompoundTag data = pokemon.getPersistentData();
        return data != null && data.contains(MEGA) ? data.getString(MEGA) : null;
    }

    public static UUID owner(Pokemon pokemon) {
        CompoundTag data = pokemon.getPersistentData();
        return data != null && data.hasUUID(OWNER) ? data.getUUID(OWNER) : null;
    }

    private static boolean ownerHere(ServerLevel level, WorldData data, PokemonEntity entity) {
        UUID owner = owner(entity.getPokemon());
        WorldData.Trip trip = owner == null ? null : data.trips.get(owner);
        if (trip == null || level.getPlayerByUUID(owner) == null) return false;
        int island = Zones.islandAt(entity.blockPosition());
        return island < 0 || island == trip.island;
    }

    private static boolean ownsBoss(ServerLevel level, ServerPlayer player) {
        return wild(level).stream()
                .anyMatch(entity -> isBoss(entity.getPokemon()) && player.getUUID().equals(owner(entity.getPokemon())));
    }

    static List<? extends PokemonEntity> wild(ServerLevel level) {
        return level.getEntities(CobblemonEntities.POKEMON, entity -> entity.getPokemon().isWild());
    }

    private static boolean spawn(ServerLevel level, ServerPlayer player, WorldData.Trip trip) {
        RandomSource random = level.getRandom();
        BlockPos pos = findSpot(level, player.blockPosition(), random);
        if (pos == null) return false;
        List<List<Listed>> buckets = pool(trip).stream()
                .map(bucket -> bucket.stream().filter(listed -> listed.entry().allows(player)).toList())
                .toList();
        Listed picked = pickSpecies(buckets, rarity(trip), wholeList(trip), random);
        if (picked == null) return false;
        if ((buckets.get(2).contains(picked) || buckets.get(3).contains(picked)) && random.nextFloat() < herdChance) {
            return spawnHerd(level, picked, pos, trip, random);
        }
        Pokemon pokemon = picked.create(level(stars(trip), random), random);
        if (picked.entry().set().isAlpha() == null && random.nextFloat() < alphaChance(trip)
                && WormholePokemon.mayBeAlpha(level.getServer(), picked.species())) {
            pokemon.setAlpha(true);
        }
        rollShiny(pokemon, picked, trip, random);
        rollSize(pokemon, picked, trip, random);
        return place(level, pokemon, pos, random) != null;
    }

    private static boolean spawnHerd(ServerLevel level, Listed picked, BlockPos pos, WorldData.Trip trip, RandomSource random) {
        List<Listed> kinds = herdKinds(picked);
        Pokemon leader = picked.create(DonutBoosts.maxLevel(stars(trip)), random);
        if (picked.entry().set().isAlpha() == null
                && WormholePokemon.mayBeAlpha(level.getServer(), picked.species())) {
            leader.setAlpha(true);
        }
        if (picked.entry().set().getHeldItem() == null) {
            String type = picked.primaryType().getName().toLowerCase(Locale.ROOT);
            PokemonProperties.Companion.parse("held_item=cobblemon:" + type + "_gem").apply(leader);
        }
        rollShiny(leader, picked, trip, random);
        PokemonEntity head = place(level, leader, pos, random);
        if (head == null) return false;
        int followers = 3 + random.nextInt(3);
        for (int i = 0; i < followers; i++) {
            BlockPos spot = findSpot(level, pos, random);
            if (spot == null) continue;
            Listed kind = kinds.get(random.nextInt(kinds.size()));
            Pokemon follower = kind.create(level(stars(trip), random), random);
            rollShiny(follower, kind, trip, random);
            rollSize(follower, kind, trip, random);
            follower.getPersistentData().putUUID(HERD, head.getUUID());
            place(level, follower, spot, random);
        }
        return true;
    }

    private static int level(int stars, RandomSource random) {
        int min = DonutBoosts.minLevel(stars);
        return min + random.nextInt(DonutBoosts.maxLevel(stars) - min + 1);
    }

    static List<Listed> herdKinds(Listed leader) {
        Species species = leader.species();
        List<Listed> kinds = new ArrayList<>();
        Species current = species;
        while (current.getPreEvolution() != null) {
            Species pre = current.getPreEvolution().getSpecies();
            if (pre == null || !pre.getImplemented() || pre == species) break;
            if (kinds.stream().anyMatch(kind -> kind.species().equals(pre))) break;
            Listed same = listed((pre.getResourceIdentifier() + " " + leader.words()).replaceAll(" [^ ]*=[^ ]*", ""));
            if (same == null || same.form() == null) {
                same = new Listed(pre, "", null, PokemonEntry.of(pre.getResourceIdentifier().toString()));
            }
            kinds.add(same);
            current = pre;
        }
        if (kinds.isEmpty()) kinds.add(leader);
        return kinds;
    }

    private static void followHerds(ServerLevel level) {
        for (PokemonEntity entity : wild(level)) {
            CompoundTag data = entity.getPokemon().getPersistentData();
            if (!data.hasUUID(HERD) || entity.isBattling()) continue;
            Entity leader = level.getEntity(data.getUUID(HERD));
            if (!(leader instanceof PokemonEntity) || !leader.isAlive()) {
                data.remove(HERD);
                continue;
            }
            if (entity.distanceToSqr(leader) > 8 * 8) {
                entity.addTag(QuickBattles.FIT_PATH);
                entity.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(leader, 0.35f, 3));
            }
        }
    }

    private static void rollShiny(Pokemon pokemon, Listed listed, WorldData.Trip trip, RandomSource random) {
        if (listed.entry().set().getShiny() != null) return;
        int rolls = trip == null ? 1 : Math.max(1, trip.shiny);
        if (random.nextFloat() < rolls / Math.max(1f, Cobblemon.INSTANCE.getConfig().getShinyRate())) {
            pokemon.setShiny(true);
        }
    }

    private static void rollSize(Pokemon pokemon, Listed listed, WorldData.Trip trip, RandomSource random) {
        if (trip != null && listed.entry().set().getScaleModifier() == null) trip.powers.size(pokemon, random);
    }

    public static float alphaChance(WorldData.Trip trip) {
        return trip == null ? DonutBoosts.ALPHA_CHANCE : trip.alphaChance;
    }

    private static void spawnLegendary(ServerLevel level, WorldData data, WorldData.Trip starterTrip, ServerPlayer starter) {
        RandomSource random = level.getRandom();
        Listed legend = starterTrip.legendarySpecies != null ? namedLegendary(starterTrip.legendarySpecies) : null;
        if (legend == null) legend = pickLegendary(types(starterTrip), starter, random);
        if (legend == null) {
            starterTrip.legendaryDone = true;
            starterTrip.legendaryPending = false;
            data.setDirty();
            return;
        }
        Species species = legend.species();
        List<BlockPos> taken = new ArrayList<>(wild(level).stream().filter(entity -> isBoss(entity.getPokemon()))
                .map(Entity::blockPosition).toList());
        for (ServerPlayer player : level.players()) {
            WorldData.Trip trip = data.trips.get(player.getUUID());
            if (trip == null || trip.island != starterTrip.island || trip.legendaryDone) continue;
            if (!HwModes.hyperspaceLegendaryAvailable(player)) {
                trip.legendaryDone = true;
                trip.legendaryPending = false;
                data.setDirty();
                HwModes.hyperspaceLegendaryHeld(player);
                continue;
            }
            BlockPos pos = Zones.isZone(trip.island) ? middleSpot(level, Zones.middle(trip.island), taken) : null;
            if (pos == null) pos = findSpot(level, player.blockPosition(), random);
            if (pos == null) continue;
            Pokemon pokemon = boss(legend, trip, player, random);
            if (place(level, pokemon, pos, random) == null) continue;
            taken.add(pos);
            trip.legendaryDone = true;
            trip.legendaryPending = false;
            data.setDirty();
            if (HwModes.playsProgression(player)) HyperspaceAdvancements.legendary(player);
            announce(level, player, species, random);
            OtherPlayersLegendaries.sync(level);
        }
    }

    private static Pokemon boss(Listed legend, WorldData.Trip trip, ServerPlayer owner, RandomSource random) {
        Species species = legend.species();
        PokemonProperties set = legend.entry().set();
        Pokemon pokemon = legend.create(level(stars(trip), random), random);
        PokemonProperties.Companion.parse("ability=" + GUARD).apply(pokemon);
        String[] forms = legend.form() == null ? STRONGEST.get(species.getResourceIdentifier().getPath()) : null;
        if (forms != null && !legend.words().contains(forms[0].split("=")[0] + "=")) {
            int form = RandomSource.create(trip.poolSeed).nextInt(forms.length - 1);
            PokemonProperties.Companion.parse(forms[form]).apply(pokemon);
            pokemon.getPersistentData().putString(REVERT, forms[forms.length - 1]);
        }
        pokemon.getPersistentData().putBoolean(BOSS, true);
        pokemon.getPersistentData().putUUID(OWNER, owner.getUUID());
        if (set.isAlpha() == null && random.nextFloat() < Math.max(alphaChance(trip), trip.legendaryAlpha)
                && WormholePokemon.mayBeAlpha(owner.server, species)) {
            pokemon.setAlpha(true);
        }
        if (set.getScaleModifier() == null) pokemon.setScaleModifier(2f);
        else pokemon.getPersistentData().putBoolean(OWN_SIZE, true);
        int rolls = Math.max(1, trip.shiny);
        if (set.getShiny() == null && random.nextFloat()
                < rolls / GameplayConfig.specialShinyRate(GameplayConfig.get().hyperspaceLegendaryShinyOneIn)) {
            pokemon.setShiny(true);
        }
        pokemon.setCurrentHealth(pokemon.getMaxHealth());
        return pokemon;
    }

    private static void announce(ServerLevel level, ServerPlayer player, Species species, RandomSource random) {
        ResourceLocation cry = species.getNationalPokedexNumber() > 1025
                ? ResourceLocation.fromNamespaceAndPath("cobblemon", "pokemon." + species.getResourceIdentifier().getPath() + ".cry")
                : Hyperspace.id("cry." + species.getNationalPokedexNumber());
        Holder<SoundEvent> sound = Holder.direct(SoundEvent.createVariableRangeEvent(cry));
        player.connection.send(new ClientboundSoundPacket(sound, SoundSource.NEUTRAL,
                player.getX(), player.getY(), player.getZ(), 1f, 1f, random.nextLong()));
        for (int i = 0; i < ECHOES.length; i++) {
            echoes.add(new Echo(player, sound, level.getServer().getTickCount() + 8 * (i + 1), ECHOES[i]));
        }
    }

    public record MegaForm(Species species, FormData form, String aspect) {
        public String name() {
            return species.getResourceIdentifier().getPath() + (aspect.equals("mega") ? "" : aspect.substring(4));
        }
    }

    public static List<MegaForm> megaForms() {
        List<MegaForm> megas = new ArrayList<>();
        for (Species species : PokemonSpecies.getImplemented()) {
            for (FormData form : species.getForms()) {
                for (String aspect : form.getAspects()) {
                    if (aspect.startsWith("mega") && megaAllowed(species, aspect)) megas.add(new MegaForm(species, form, aspect));
                }
            }
        }
        return megas;
    }

    private static void loadMegas(ResourceManager resources) {
        Set<String> found = new HashSet<>(EXTRA_MEGAS);
        Map<ResourceLocation, List<Resource>> files = resources.listResourceStacks("mega_showdown/mega",
                path -> path.getPath().endsWith(".json"));
        for (Map.Entry<ResourceLocation, List<Resource>> entry : files.entrySet()) {
            Resource file = null;
            for (Resource resource : entry.getValue()) {
                for (String mod : MEGA_MODS) {
                    if (resource.sourcePackId().contains(mod)) file = resource;
                }
            }
            if (file == null) continue;
            try (Reader reader = file.openAsReader()) {
                JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
                JsonObject applied = json.getAsJsonObject("aspect_conditions").getAsJsonObject("apply");
                for (JsonElement element : applied.getAsJsonArray("aspects")) {
                    String aspect = element.getAsString();
                    if (!aspect.startsWith("mega_evolution=")) continue;
                    for (JsonElement name : json.getAsJsonArray("pokemons")) {
                        String species = name.getAsString().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
                        found.add(species + " " + aspect.substring("mega_evolution=".length()));
                    }
                }
            } catch (Exception e) {
                Hyperspace.LOGGER.warn("Couldn't read mega file {}", entry.getKey(), e);
            }
        }
        if (found.size() == EXTRA_MEGAS.size()) {
            Hyperspace.LOGGER.warn("No Mega Showdown or ZA Mega mega files found, Hyperspace Megas aren't filtered");
            found.clear();
        }
        allowedMegas = found;
    }

    private static List<Listed> read(String tag) {
        List<Listed> found = new ArrayList<>();
        for (PokemonEntry entry : PokemonTags.get(Hyperspace.id(tag))) {
            Listed listed = entry.check(tag + ".json", true) ? listed(entry) : null;
            if (listed != null && listed.species().getImplemented()) found.add(listed);
        }
        return found;
    }

    private static Listed listed(PokemonEntry entry) {
        Species species = entry.species();
        return species == null ? null : new Listed(species, entry.words(), entry.form(species), entry);
    }

    static Listed listed(String name) {
        return listed(PokemonEntry.of(name));
    }

    private static Listed namedLegendary(String name) {
        Listed plain = listed(name);
        for (Listed legend : legendTagged) {
            if (legend.name().equals(name)) return legend;
        }
        if (plain == null || !plain.words().isEmpty()) return plain;
        for (Listed legend : legendTagged) {
            if (legend.species().equals(plain.species()) && legend.form() == null) return legend;
        }
        return plain;
    }

    private static void load(ResourceManager resources) {
        loadMegas(resources);
        tagged = read("hyperspace");
        pools.clear();
        wholeLists.clear();
        loads++;
        legendTagged = read("legendaries");
    }

    private static boolean megaAllowed(Species species, String aspect) {
        return allowedMegas.isEmpty() || allowedMegas.contains(species.getResourceIdentifier().getPath() + " " + aspect);
    }

    public static List<MegaForm> megaForms(String name) {
        return megaForms().stream()
                .filter(mega -> mega.name().equals(name) || mega.species().getResourceIdentifier().getPath().equals(name)).toList();
    }

    private static boolean spawnMega(ServerLevel level, ServerPlayer player, WorldData.Trip trip) {
        RandomSource random = level.getRandom();
        BlockPos pos = findSpot(level, player.blockPosition(), random);
        if (pos == null) return false;
        List<MegaForm> any = trip.megaSpecies != null ? megaForms(trip.megaSpecies) : megaForms();
        List<MegaForm> matching = any.stream().filter(mega -> hasType(mega.form().getTypes(), types(trip))).toList();
        List<MegaForm> pool = trip.megaSpecies != null || matching.isEmpty() ? any : matching;
        if (pool.isEmpty()) return true;

        MegaForm pick = pool.get(random.nextInt(pool.size()));
        Pokemon pokemon = pick.species().create(megaLevel);
        PokemonProperties.Companion.parse("mega_evolution=" + pick.aspect()).apply(pokemon);
        PokemonProperties.Companion.parse("ability=hyperspacemega").apply(pokemon);
        UncatchableProperty.INSTANCE.uncatchable().apply(pokemon);
        pokemon.getPersistentData().putString(MEGA, pick.aspect());
        pokemon.setScaleModifier(2f);
        pokemon.setCurrentHealth(pokemon.getMaxHealth());
        if (place(level, pokemon, pos, random) == null) return false;
        for (ServerPlayer near : level.players()) {
            if (near.distanceToSqr(pos.getX(), pos.getY(), pos.getZ()) < 64 * 64) announce(level, near, pick.species(), random);
        }
        return true;
    }

    private static PokemonEntity place(ServerLevel level, Pokemon pokemon, BlockPos pos, RandomSource random) {
        pokemon.getPersistentData().putLong(BORN, level.getGameTime());
        PokemonEntity entity = new PokemonEntity(level, pokemon, CobblemonEntities.POKEMON);
        entity.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, random.nextFloat() * 360f, 0f);
        return level.addFreshEntity(entity) ? entity : null;
    }

    private static Listed pickSpecies(List<List<Listed>> buckets, int rarity, boolean weigh, RandomSource random) {
        float[] chances = bucketChances(buckets, rarity, weigh);
        float roll = random.nextFloat();
        int bucket = 0;
        while (bucket < 3 && roll >= chances[bucket]) {
            roll -= chances[bucket];
            bucket++;
        }
        int found = nonEmpty(buckets, bucket);
        if (found < 0) return null;
        List<Listed> pool = buckets.get(found);
        return weigh ? weighted(pool, random) : pool.get(random.nextInt(pool.size()));
    }

    private static Listed weighted(List<Listed> pool, RandomSource random) {
        double first = pool.get(0).entry().weight();
        if (pool.stream().allMatch(listed -> listed.entry().weight() == first)) {
            return pool.get(random.nextInt(pool.size()));
        }
        double roll = random.nextDouble() * pool.stream().mapToDouble(listed -> listed.entry().weight()).sum();
        for (Listed listed : pool) {
            roll -= listed.entry().weight();
            if (roll < 0) return listed;
        }
        return pool.get(pool.size() - 1);
    }

    private static int nonEmpty(List<List<Listed>> buckets, int bucket) {
        for (int i = bucket; i >= 0; i--) {
            if (!buckets.get(i).isEmpty()) return i;
        }
        for (int i = 0; i < 4; i++) {
            if (!buckets.get(i).isEmpty()) return i;
        }
        return -1;
    }

    public static List<String> types(WorldData.Trip trip) {
        return trip == null || trip.types.isEmpty() ? List.of("ghost") : trip.types;
    }

    public static int rarity(WorldData.Trip trip) {
        return trip == null ? 0 : trip.rarity;
    }

    public static boolean isLegend(Species species) {
        if (PARADOX_LEGENDS.contains(species.getResourceIdentifier().getPath())) return true;
        Set<String> labels = species.getLabels();
        return labels.contains("legendary") && !labels.contains("ultra_beast") && !labels.contains("paradox");
    }

    public static boolean legendary(Species species) {
        return legendTagged.stream().anyMatch(legend -> legend.species().equals(species))
                || species.getLabels().contains("legendary") || species.getLabels().contains("mythical");
    }

    public static List<Listed> legendPool() {
        List<Listed> pool = new ArrayList<>();
        boolean monuments = GameplayConfig.get().leaveToMonuments() && FabricLoader.getInstance().isModLoaded("legendarymonuments");
        for (Species species : PokemonSpecies.getImplemented()) {
            String path = species.getResourceIdentifier().getPath();
            if (NOT_SPAWNED.contains(path) || monuments && MONUMENT_LEGENDS.contains(path)) continue;
            if (!species.getBehaviour().getMoving().getWalk().getCanWalk()
                    && !species.getBehaviour().getMoving().getFly().getCanFly()) {
                continue;
            }
            for (Listed legend : legendTagged) {
                if (legend.species().equals(species)) pool.add(legend);
            }
        }
        return pool;
    }

    public static Listed pickLegendary(List<String> types, ServerPlayer player, RandomSource random) {
        List<Listed> any = legendPool().stream().filter(legend -> legend.entry().allows(player)).toList();
        List<Listed> matching = any.stream().filter(legend -> hasType(legend.types(), types)).toList();
        List<Listed> pool = matching.isEmpty() ? any : matching;
        return pool.isEmpty() ? null : weighted(pool, random);
    }

    public static int stars(WorldData.Trip trip) {
        return trip == null ? 1 : Math.max(1, trip.stars);
    }

    public static List<List<Listed>> pool(WorldData.Trip trip) {
        if (pools.size() > MAX_POOLS) {
            pools.clear();
            wholeLists.clear();
        }
        return pools.computeIfAbsent(poolKey(trip),
                key -> pick(types(trip), tier(stars(trip)), trip == null ? 0 : trip.poolSeed));
    }

    private static String poolKey(WorldData.Trip trip) {
        return tier(stars(trip)) + " " + types(trip) + " " + (trip == null ? 0 : trip.poolSeed);
    }

    static boolean wholeList(WorldData.Trip trip) {
        List<List<Listed>> buckets = pool(trip);
        List<String> types = types(trip);
        int tier = tier(stars(trip));
        return wholeLists.computeIfAbsent(poolKey(trip),
                key -> candidates(entry -> hasType(entry.types(), types) && fits(entry.species(), tier), buckets).isEmpty());
    }

    static List<List<Listed>> roll(int stars, List<String> types, long seed) {
        return pick(types, tier(Math.max(1, stars)), seed);
    }

    static int loads() {
        return loads;
    }

    private static int tier(int stars) {
        if (stars <= 1) return 0;
        return stars == 2 ? 1 : 2;
    }

    private static List<List<Listed>> pick(List<String> types, int tier, long seed) {
        RandomSource random = RandomSource.create(seed);
        List<List<Listed>> buckets = new ArrayList<>();
        for (int i = 0; i < 4; i++) buckets.add(new ArrayList<>());
        fill(buckets, candidates(entry -> hasType(entry.types(), types) && fits(entry.species(), tier), buckets), random);
        if (missing(buckets)) {
            fill(buckets, candidates(entry -> hasType(entry.types(), types)
                    && !entry.species().getLabels().contains("baby"), buckets), random);
        }
        if (missing(buckets)) fill(buckets, candidates(entry -> fits(entry.species(), tier), buckets), random);
        return buckets;
    }

    private static List<Listed> candidates(Predicate<Listed> test, List<List<Listed>> buckets) {
        List<Listed> found = new ArrayList<>();
        for (Listed entry : tagged) {
            if (!entry.species().getBehaviour().getMoving().getWalk().getCanWalk() || !test.test(entry)) continue;
            if (buckets.stream().noneMatch(bucket -> bucket.contains(entry))) found.add(entry);
        }
        found.sort(Comparator.comparing((Listed entry) -> entry.species().getName()).thenComparing(Listed::words));
        return found;
    }

    private static void fill(List<List<Listed>> buckets, List<Listed> left, RandomSource random) {
        for (int b = 0; b < 4; b++) {
            int band = b;
            List<Listed> natives = new ArrayList<>(left.stream().filter(entry -> band(entry.bst()) == band).toList());
            while (buckets.get(b).size() < POOL_SIZES[b] && !natives.isEmpty()) {
                Listed chosen = weighted(natives, random);
                natives.remove(chosen);
                left.remove(chosen);
                buckets.get(b).add(chosen);
            }
        }
        for (int b = 3; b >= 0; b--) {
            int band = b;
            while (buckets.get(b).size() < POOL_SIZES[b] && !left.isEmpty()) {
                Listed closest = left.stream().min(Comparator.comparingInt(entry -> distance(entry.bst(), band))).orElseThrow();
                left.remove(closest);
                buckets.get(b).add(closest);
            }
        }
    }

    private static boolean missing(List<List<Listed>> buckets) {
        return IntStream.range(0, 4).anyMatch(b -> buckets.get(b).size() < POOL_SIZES[b]);
    }

    private static int band(int total) {
        for (int b = 0; b < 3; b++) {
            if (total <= BAND_HIGH[b]) return b;
        }
        return 3;
    }

    private static int distance(int total, int band) {
        if (total < BAND_LOW[band]) return BAND_LOW[band] - total;
        return total > BAND_HIGH[band] ? total - BAND_HIGH[band] : 0;
    }

    private static List<Species> chain(Species species) {
        List<Species> chain = new ArrayList<>();
        chain.add(species);
        Species current = species;
        while (current.getPreEvolution() != null) {
            Species pre = current.getPreEvolution().getSpecies();
            if (pre == null || !pre.getImplemented() || pre.getLabels().contains("baby") || chain.contains(pre)) break;
            chain.add(0, pre);
            current = pre;
        }
        return chain;
    }

    private static boolean fits(Species species, int tier) {
        if (species.getLabels().contains("baby")) return false;
        int depth = chain(species).size() - 1;
        if (tier == 0) return depth == 0;
        if (tier == 1) return depth == 1 || depth == 0 && !canEvolve(species);
        return !canEvolve(species);
    }

    private static float[] weights(int rarity) {
        float[] weights = {60f, 28f * (float) Math.pow(1.2, rarity), 10f * (float) Math.pow(1.35, rarity),
                2f * (float) Math.pow(1.5, rarity)};
        float total = weights[0] + weights[1] + weights[2] + weights[3];
        for (int i = 0; i < 4; i++) weights[i] /= total;
        return weights;
    }

    public static float[] bucketChances(List<List<Listed>> buckets, int rarity, boolean weigh) {
        float[] chances = weights(rarity);
        float[] result = new float[4];
        for (int i = 0; i < 4; i++) {
            int target = nonEmpty(buckets, i);
            if (target >= 0) result[target] += chances[i];
        }
        if (!weigh) return result;
        float before = 0;
        float after = 0;
        for (int i = 0; i < 4; i++) {
            before += result[i];
            if (result[i] > 0) {
                result[i] *= (float) buckets.get(i).stream()
                        .mapToDouble(listed -> listed.entry().weight()).average().orElse(1);
            }
            after += result[i];
        }
        if (after > 0) {
            for (int i = 0; i < 4; i++) result[i] *= before / after;
        }
        return result;
    }

    private static boolean canEvolve(Species species) {
        for (Evolution evolution : species.getEvolutions()) {
            String name = evolution.getResult().getSpecies();
            if (name == null) continue;
            Species next = name.contains(":")
                    ? PokemonSpecies.getByIdentifier(ResourceLocation.parse(name))
                    : PokemonSpecies.getByName(name.toLowerCase(Locale.ROOT));
            if (next != null && next.getImplemented()) return true;
        }
        return false;
    }

    private static boolean hasType(Iterable<ElementalType> speciesTypes, List<String> types) {
        for (ElementalType type : speciesTypes) {
            if (types.contains(type.getName().toLowerCase(Locale.ROOT))) return true;
        }
        return false;
    }

    private static BlockPos findSpot(ServerLevel level, BlockPos center, RandomSource random) {
        for (int attempt = 0; attempt < 12; attempt++) {
            int dx = random.nextInt(25) - 12;
            int dz = random.nextInt(25) - 12;
            if (dx * dx + dz * dz < 16) continue;
            for (int dy = 6; dy >= -8; dy--) {
                BlockPos pos = center.offset(dx, dy, dz);
                if (standable(level, pos)) return pos;
            }
        }
        return null;
    }

    private static BlockPos middleSpot(ServerLevel level, BlockPos middle, List<BlockPos> taken) {
        for (int radius = 0; radius <= 12; radius++) {
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) continue;
                    for (int dy = 8; dy >= -8; dy--) {
                        BlockPos pos = middle.offset(dx, dy, dz);
                        if (taken.stream().anyMatch(other -> other.distSqr(pos) < 5 * 5)) break;
                        if (standable(level, pos)) return pos;
                    }
                }
            }
        }
        return null;
    }

    private static boolean standable(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)
                && isOpen(level, pos) && isOpen(level, pos.above());
    }

    private static boolean isOpen(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.getCollisionShape(level, pos).isEmpty() && state.getFluidState().isEmpty();
    }
}
