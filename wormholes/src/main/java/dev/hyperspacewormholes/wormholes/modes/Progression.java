package dev.hyperspacewormholes.wormholes.modes;

import com.cobblemon.mod.common.api.Priority;
import com.cobblemon.mod.common.api.battles.model.PokemonBattle;
import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.api.pokemon.PokemonProperties;
import com.cobblemon.mod.common.battles.ActiveBattlePokemon;
import com.cobblemon.mod.common.battles.BattleRegistry;
import com.cobblemon.mod.common.battles.BattleStartResult;
import com.cobblemon.mod.common.battles.ErroredBattleStart;
import com.cobblemon.mod.common.battles.SuccessfulBattleStart;
import com.cobblemon.mod.common.battles.actor.PlayerBattleActor;
import com.cobblemon.mod.common.battles.pokemon.BattlePokemon;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.net.messages.client.battle.BattleMusicPacket;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.cobblemon.mod.common.util.PlayerExtensionsKt;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.hyperspacewormholes.wormholes.GameplayConfig;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.boss.Boss;
import dev.hyperspacewormholes.wormholes.boss.BossConfig;
import dev.hyperspacewormholes.wormholes.boss.BossDef;
import dev.hyperspacewormholes.wormholes.boss.BossDefs;
import dev.hyperspacewormholes.wormholes.boss.Bosses;
import dev.hyperspacewormholes.wormholes.boss.ShowdownPool;
import dev.hyperspacewormholes.wormholes.network.BossTransitionPayload;
import dev.hyperspacewormholes.wormholes.network.MinibossCameraPayload;
import dev.hyperspacewormholes.wormholes.ride.OwnEncounters;
import dev.hyperspacewormholes.wormholes.ride.UltraBeasts;
import dev.hyperspacewormholes.wormholes.ride.WormholePokemon;
import kotlin.Unit;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Progression mode's rules and each player's progress (PROGRESS: Ultra Beasts beaten, Necrozma, Hoopa). Standard players
 * aren't touched. Wormhole Ultra Beasts are minibosses (miniboss), and nothing from wormholes can be caught before
 * Necrozma. White wormholes lead to the story Ultra Beasts still needed, then to Necrozma (whiteDestination).
 * Hyperspace legendaries wait for Hoopa. On a shared ride the rider's mode decides (HwModes, arrived).
 */
public final class Progression {
    public static final String FROM_WORMHOLE = "hyperspace_wormholes.from_wormhole";
    /** An Ultra Beast made a miniboss (uncatchable while it is one); a stray one loaded again is put back (loaded). */
    static final String MINIBOSS_TAG = "hyperspace_wormholes.miniboss";
    static final String DEF = "ultra_beast";
    private static final String KEY = "progression.hyperspace_wormholes.";
    /** Ticks after a miniboss that can't be caught is beaten before it goes anyway, if its battles haven't ended. */
    private static final int GONE_LIMIT = 200;
    /** A miniboss's aspect, which the client's battle camera leaves out of its wide shot (BattleCamera). */
    public static final String MINIBOSS_ASPECT = "hyperspace_miniboss";
    /** The miniboss battle's opening: Necrozma's flashes and bars (NecrozmaFight.opening), held black a little shorter. */
    private static final BossTransitionPayload OPENING = new BossTransitionPayload(false, 8, 12, 16, 12, 0);
    /** A spread stage: the gap between the two Pokemon, the player's clearance behind theirs, and how far models reach. */
    private static final double STAGE_GAP = 4, BEHIND = 2, LOOKS = 1.25;
    private static final int SPREAD_STEPS = 6, APART_EVERY = 5;
    private static final double BACK_STEP = 1, BACK_MOST = 8;
    private static final double OPENING_REACH = 48, SEAT_GAP = 3, SEAT_UP = 3, SEAT_DOWN = 4, SEAT_HALF = 0.6, SEAT_HEIGHT = 1.8;
    private static final int SEAT_SEARCH = 3, FACE_EVERY = 5, FACE_TICKS = 60;
    private static final double[] SEAT_SIDES = {0, 1.5, -1.5, 3, -3};
    private static final Map<UUID, Opening> OPENINGS = new HashMap<>();
    private static @Nullable MinecraftServer server;
    private static final Set<String> SPECIAL = Set.of("legendary", "mythical", "paradox");
    private static final Set<String> ALWAYS_CATCHABLE = Set.of("necrozma", "hoopa");
    /** Hyperspace's mark on its legendary and Mega bosses (Spawns.BOSS, in the hyperspace part of the mod). */
    private static final String HYPERSPACE_BOSS = "hyperspace_boss";

    public record Progress(List<String> ultraBeasts, boolean necrozma, boolean hoopa) {
        public static final Progress NONE = new Progress(List.of(), false, false);
        public static final Codec<Progress> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.listOf().optionalFieldOf("ultra_beasts", List.of()).forGetter(Progress::ultraBeasts),
                Codec.BOOL.optionalFieldOf("necrozma", false).forGetter(Progress::necrozma),
                Codec.BOOL.optionalFieldOf("hoopa", false).forGetter(Progress::hoopa)
        ).apply(instance, Progress::new));

        public boolean beat(String beast) {
            return ultraBeasts.contains(beast);
        }

        Progress with(String beast) {
            if (beat(beast)) return this;
            List<String> out = new ArrayList<>(ultraBeasts);
            out.add(beast);
            return new Progress(List.copyOf(out), necrozma, hoopa);
        }

        Progress without(String beast) {
            List<String> out = new ArrayList<>(ultraBeasts);
            out.remove(beast);
            return new Progress(List.copyOf(out), necrozma, hoopa);
        }

        Progress withNecrozma(boolean beaten) {
            return new Progress(ultraBeasts, beaten, hoopa);
        }

        Progress withHoopa(boolean beaten) {
            return new Progress(ultraBeasts, necrozma, beaten);
        }
    }

    public static final AttachmentType<Progress> PROGRESS = AttachmentRegistry.create(Wormholes.id("progression"),
            builder -> builder.persistent(Progress.CODEC).copyOnDeath());

    /** Whether the player's latest ride counts for them (arrived); a player with none counts. */
    private static final Map<UUID, Boolean> TRIPS = new HashMap<>();
    private static final Map<PokemonEntity, Miniboss> MINIBOSSES = new IdentityHashMap<>();

    private Progression() {}

    static void register() {
        PayloadTypeRegistry.playS2C().register(MinibossCameraPayload.TYPE, MinibossCameraPayload.CODEC);
        MinibossStages.register();
        ServerLifecycleEvents.SERVER_STARTED.register(started -> server = started);
        ServerTickEvents.END_SERVER_TICK.register(server -> tick());
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (entity instanceof PokemonEntity pokemon && pokemon.getTags().contains(MINIBOSS_TAG) && Bosses.of(pokemon) == null) {
                pokemon.removeTag(MINIBOSS_TAG);
                PokemonProperties.Companion.parse("uncatchable=false").apply(pokemon);
                minibossAspect(pokemon.getPokemon(), false);
            }
        });
        // a caught miniboss (Bosses.prize copies it) isn't one any more
        CobblemonEvents.POKEMON_CAPTURED.subscribe(Priority.NORMAL, event -> {
            minibossAspect(event.getPokemon(), false);
            return Unit.INSTANCE;
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            MINIBOSSES.clear();
            TRIPS.clear();
            OPENINGS.clear();
            Progression.server = null;
        });
        // /progression command
        CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> dispatcher.register(ProgressionCommand.node()));
    }

    // ---- progress ----

    public static Progress progress(ServerPlayer player) {
        return player.getAttachedOrElse(PROGRESS, Progress.NONE);
    }

    static void save(ServerPlayer player, Progress progress) {
        player.setAttached(PROGRESS, progress);
    }

    public static void reset(ServerPlayer player) {
        player.removeAttached(PROGRESS);
    }

    public static boolean necrozmaBeaten(@Nullable ServerPlayer player) {
        return player != null && progress(player).necrozma();
    }

    public static boolean hoopaBeaten(@Nullable ServerPlayer player) {
        return player != null && progress(player).hoopa();
    }

    /**
     * Every Ultra Beast Progression asks for before Necrozma: the ones marked required in their files (UltraBeasts) that a
     * white wormhole can lead to. By default they're the seven met before Necrozma in USUM.
     */
    public static List<String> required() {
        return WormholePokemon.ultraBeastWorldSpecies().stream().filter(beast -> counts(beast) == UltraBeasts.Counts.REQUIRED)
                .filter(Progression::reachable).toList();
    }

    /** The post-game Ultra Beasts a white wormhole can lead to once Necrozma is beaten. */
    public static List<String> postGame() {
        return WormholePokemon.ultraBeastWorldSpecies().stream().filter(beast -> counts(beast) == UltraBeasts.Counts.POST_GAME)
                .filter(Progression::reachable).toList();
    }

    /** Whether a white wormhole can lead to this Ultra Beast: its world, if it has one, is on the server. */
    static boolean reachable(String beast) {
        UltraBeasts.Beast found = UltraBeasts.named(beast);
        if (found == null) return false;
        MinecraftServer now = server;
        return found.home() == null || now == null || now.getLevel(found.home()) != null;
    }

    /** How this Ultra Beast counts in Progression, going by its progress_as if it has one. Null if it has no file. */
    static @Nullable UltraBeasts.Counts counts(String beast) {
        UltraBeasts.Beast found = UltraBeasts.named(beastId(beast));
        return found == null ? null : found.counts();
    }

    /** The species in these wormhole Pokemon properties, as its progress is kept (beastId), or null. */
    private static @Nullable String beastIn(String properties) {
        for (String part : properties.trim().split("\\s+")) {
            if (part.startsWith("species=")) return beastId(part.substring("species=".length()));
        }
        return null;
    }

    /** Whether these wormhole Pokemon properties are an Ultra Beast of the story (not a post-game one). */
    static boolean storyBeast(String properties) {
        String beast = beastIn(properties);
        return beast != null && counts(beast) == UltraBeasts.Counts.REQUIRED;
    }

    /** Whether these wormhole Pokemon properties are an Ultra Beast whose file leaves it out of Progression. */
    public static boolean leftOut(String properties) {
        String beast = beastIn(properties);
        return beast != null && counts(beast) == UltraBeasts.Counts.NONE;
    }

    private static boolean leftOut(Pokemon pokemon) {
        return counts(beastOf(pokemon)) == UltraBeasts.Counts.NONE;
    }

    public static List<String> unbeaten(ServerPlayer player) {
        Progress progress = progress(player);
        return required().stream().filter(beast -> !progress.beat(beast)).toList();
    }

    public static boolean allUltraBeastsBeaten(ServerPlayer player) {
        return unbeaten(player).isEmpty();
    }

    /** The name an Ultra Beast's progress is kept under: its species without the namespace, or its file's progress_as
     *  (Poipole for Naganadel). */
    public static String beastId(String species) {
        String name = UltraBeasts.nameOf(species);
        UltraBeasts.Beast found = UltraBeasts.named(name);
        return found != null && found.progressAs() != null ? found.progressAs() : name;
    }

    private static String beastOf(Pokemon pokemon) {
        return beastId(pokemon.getSpecies().getResourceIdentifier().getPath());
    }

    // ---- shared rides ----

    static void arrived(@Nullable ServerPlayer rider, List<ServerPlayer> passengers) {
        if (rider != null) TRIPS.put(rider.getUUID(), true);
        for (ServerPlayer passenger : passengers) {
            if (passenger == rider) continue;
            boolean counts = HwModes.countsTowardsProgression(passenger, rider);
            TRIPS.put(passenger.getUUID(), counts);
            if (!counts && HwModes.playsProgression(passenger)) tell(passenger, "ride_not_counted", ChatFormatting.GRAY);
        }
    }

    /** Whether the player's latest ride counts for them. Every ride does while forceProgressionMode is on. */
    static boolean tripCounts(ServerPlayer player) {
        return HwModes.progressionForced(player.server) || TRIPS.getOrDefault(player.getUUID(), true);
    }

    // ---- white wormholes ----

    static @Nullable String whiteDestination(ServerPlayer rider, @Nullable String pokemon, int rings, RandomSource random) {
        Progress progress = progress(rider);
        String picked;
        if (progress.necrozma()) {
            picked = WormholePokemon.ultraBeastWorld(rings, random);
        } else {
            List<String> left = unbeaten(rider);
            if (left.isEmpty()) {
                picked = WormholePokemon.ultraBeastNamed("necrozma", random);
            } else {
                double beaten = GameplayConfig.get().progressionBeatenUltraBeastWeight;
                picked = WormholePokemon.ultraBeastWorld(rings, random, beast -> switch (counts(beast)) {
                    case REQUIRED -> progress.beat(beastId(beast)) ? beaten : 1;
                    case NONE -> 1;
                    case null, default -> 0;
                });
                if (picked == null) picked = WormholePokemon.ultraBeastWorld(rings, random, beast -> left.contains(beast) ? 1 : 0);
            }
        }
        return picked != null ? picked : pokemon;
    }

    // ---- catching ----

    static boolean mayCatch(ServerPlayer player, PokemonEntity entity) {
        Pokemon pokemon = entity.getPokemon();
        Set<String> labels = pokemon.getSpecies().getLabels();
        boolean beast = WormholePokemon.isUltraBeast(pokemon.getSpecies());
        boolean legend = !beast && labels.stream().anyMatch(SPECIAL::contains);
        if ((!beast && !legend) || ALWAYS_CATCHABLE.contains(pokemon.getSpecies().getResourceIdentifier().getPath())) return true;
        if (beast && leftOut(pokemon)) return true;
        if (legend && pokemon.getPersistentData().getBoolean(HYPERSPACE_BOSS) && !hoopaBeaten(player)) {
            return refuse(player, "cant_catch.hyperspace_legendary", pokemon);
        }
        boolean wormhole = entity.getTags().contains(FROM_WORMHOLE);
        if (wormhole && !tripCounts(player)) return refuse(player, "cant_catch.not_your_ride", pokemon);
        if (beast) {
            if (!necrozmaBeaten(player)) return refuse(player, "cant_catch.ultra_beast", pokemon);
            Boss boss = Bosses.of(entity);
            if (wormhole && (boss == null || boss.phase() != Boss.Phase.CATCH)) return refuse(player, "cant_catch.battle_first", pokemon);
            return true;
        }
        if (wormhole && !necrozmaBeaten(player)) return refuse(player, "cant_catch.legendary", pokemon);
        return true;
    }

    private static boolean refuse(ServerPlayer player, String key, Pokemon pokemon) {
        player.sendSystemMessage(Component.translatable(KEY + key, pokemon.getSpecies().getTranslatedName()).withStyle(ChatFormatting.RED));
        return false;
    }

    // ---- Ultra Beast minibosses ----

    /** The boss data for this Ultra Beast's miniboss: its own (ultra_beast_&lt;species&gt;) or the shared one. */
    static @Nullable BossDef def(String beast) {
        BossDef own = BossDefs.get(Wormholes.id(DEF + "_" + beast));
        return own != null ? own : BossDefs.get(Wormholes.id(DEF));
    }

    /** Makes a wormhole's Ultra Beast a miniboss when a Progression player battles it, or null to battle it as usual. */
    public static @Nullable Boss miniboss(ServerPlayer player, PokemonEntity entity) {
        if (entity.level().isClientSide() || !HwModes.playsProgression(player)) return null;
        Pokemon pokemon = entity.getPokemon();
        if (!pokemon.isWild() || !entity.getTags().contains(FROM_WORMHOLE) || entity.getBattleId() != null
                || !WormholePokemon.isUltraBeast(pokemon.getSpecies()) || leftOut(pokemon)) return null;
        UUID owner = OwnEncounters.owner(entity);
        if (owner != null && !owner.equals(player.getUUID())) return null;
        if (!ShowdownPool.available()) return null;
        String beast = beastOf(pokemon);
        BossDef def = def(beast);
        if (def == null) return null;
        if (!entity.getTags().contains(MINIBOSS_TAG)) {
            // the boss data's properties go on it, its level only ever raising the Ultra Beast's
            int level = pokemon.getLevel();
            if (!def.properties.isBlank()) PokemonProperties.Companion.parse(def.properties).apply(entity);
            if (pokemon.getLevel() < level) pokemon.setLevel(level);
            pokemon.heal();
            entity.addTag(MINIBOSS_TAG);
        }
        minibossAspect(pokemon, true);
        PokemonProperties.Companion.parse("uncatchable").apply(entity);
        Miniboss fight = new Miniboss(entity, beast);
        Boss boss = Bosses.adopt(entity, def, null, fight);
        MINIBOSSES.put(entity, fight);
        Wormholes.LOGGER.debug("[progression] {} is a miniboss for {} ({}, level {}, {}/{} HP)", beast, player.getGameProfile().getName(),
                def.id, pokemon.getLevel(), boss.hp(), boss.max());
        return boss;
    }

    private static final class Miniboss implements Boss.Rules {
        final PokemonEntity entity;
        final String beast;
        final List<UUID> beatenBy = new ArrayList<>();
        boolean beaten, catchable;
        int ticks;

        Miniboss(PokemonEntity entity, String beast) {
            this.entity = entity;
            this.beast = beast;
        }

        @Override
        public boolean defeated(Boss boss) {
            beaten = true;
            catchable = true;
            for (ServerPlayer player : boss.players()) {
                beatenBy.add(player.getUUID());
                beat(player, beast);
                if (!HwModes.playsProgression(player) || !necrozmaBeaten(player) || !tripCounts(player)) catchable = false;
            }
            Wormholes.LOGGER.debug("[progression] miniboss {} beaten by {}: {}", beast, beatenBy, catchable ? "catch phase" : "it slips away");
            if (catchable) return false;
            boss.endAllAsWins();
            return true;
        }

        @Override
        public boolean saved() {
            return false;
        }
    }

    // ---- a miniboss battle's start ----

    /**
     * A Progression player's battle with a wormhole's Ultra Beast (BossJoinMixin), or null for any other battle. The
     * battle starts after the opening transition, on the world's stage (MinibossStages) with its fixed camera, or on a
     * clear spot facing the Ultra Beast when there is no usable stage.
     */
    public static @Nullable BattleStartResult minibossBattle(ServerPlayer player, PokemonEntity entity, @Nullable UUID lead) {
        if (entity.level().isClientSide() || !HwModes.playsProgression(player) || !entity.getTags().contains(FROM_WORMHOLE)
                || !entity.getPokemon().isWild() || !WormholePokemon.isUltraBeast(entity.getPokemon().getSpecies())
                || leftOut(entity.getPokemon())) return null;
        UUID owner = OwnEncounters.owner(entity);
        if (owner != null && !owner.equals(player.getUUID())) return null;
        Boss boss = Bosses.of(entity);
        if (boss == null) boss = miniboss(player, entity);
        if (boss == null) return null;
        Miniboss fight = MINIBOSSES.get(entity);
        if (OPENINGS.containsKey(player.getUUID()) || boss.fighting(player) || boss.phase() != Boss.Phase.FIGHT
                || fight != null && fight.beaten) return new ErroredBattleStart();
        if (!ServerPlayNetworking.canSend(player, BossTransitionPayload.TYPE)) {
            seatFor(boss, player, entity);
            return boss.join(player, lead);
        }
        recall(player);
        ResourceLocation music = boss.def().music;
        if (music != null) new BattleMusicPacket(music, 1f, 1f, true).sendToPlayer(player);
        ServerPlayNetworking.send(player, OPENING);
        OPENINGS.put(player.getUUID(), new Opening(player, entity, boss, lead, music != null));
        Wormholes.LOGGER.debug("[progression] {}'s miniboss battle with {} opens (music {})", player.getGameProfile().getName(),
                beastOf(entity.getPokemon()), music);
        return new ErroredBattleStart();
    }

    private static final class Opening {
        final ServerPlayer player;
        final PokemonEntity entity;
        final Boss boss;
        final @Nullable UUID lead;
        final boolean music;
        @Nullable Vec3 seat;
        boolean joined;
        int ticks;

        Opening(ServerPlayer player, PokemonEntity entity, Boss boss, @Nullable UUID lead, boolean music) {
            this.player = player;
            this.entity = entity;
            this.boss = boss;
            this.lead = lead;
            this.music = music;
        }
    }

    private static void openings() {
        for (Iterator<Opening> it = OPENINGS.values().iterator(); it.hasNext(); ) {
            Opening o = it.next();
            o.ticks++;
            if (o.player.isRemoved() || o.entity.isRemoved() || Bosses.of(o.entity) != o.boss) {
                stopMusic(o);
                it.remove();
                continue;
            }
            if (!o.joined) {
                if (o.ticks < OPENING.black()) continue;
                o.joined = true;
                if (o.player.level() != o.entity.level() || !o.player.isAlive() || o.player.distanceTo(o.entity) > OPENING_REACH
                        || BattleRegistry.getBattleByParticipatingPlayer(o.player) != null || o.boss.phase() != Boss.Phase.FIGHT) {
                    stopMusic(o);
                    it.remove();
                    continue;
                }
                recall(o.player);
                MinibossStages.Stage stage = stage(o.boss, o.player, o.entity, o.lead);
                o.seat = stage != null ? stage.pokemon() : seatFor(o.boss, o.player, o.entity);
                if (!(o.boss.join(o.player, o.lead) instanceof SuccessfulBattleStart)) {
                    stopMusic(o);
                    it.remove();
                } else if (stage != null && cameraClear((ServerLevel) o.entity.level(), stage, o.entity)
                        && ServerPlayNetworking.canSend(o.player, MinibossCameraPayload.TYPE)) {
                    ServerPlayNetworking.send(o.player, new MinibossCameraPayload(stage.camera().x, stage.camera().y, stage.camera().z,
                            stage.look().x, stage.look().y, stage.look().z, stage.fov()));
                }
                continue;
            }
            // the Pokemon come out of their balls on the seat: turn them to the Ultra Beast as they land
            if (o.seat != null && o.ticks % FACE_EVERY == 0) face(o.player, o.entity);
            if (o.ticks >= OPENING.black() + FACE_TICKS) it.remove();
        }
    }

    /**
     * Places the Ultra Beast, the player and their Pokemon on the world's stage on the opening's black frame. Null when the
     * world has no stage or its spots aren't standable (seat finds one instead).
     */
    private static @Nullable MinibossStages.Stage stage(Boss boss, ServerPlayer player, PokemonEntity entity, @Nullable UUID lead) {
        ServerLevel level = (ServerLevel) entity.level();
        MinibossStages.Stage stage = MinibossStages.at(level, entity.getX(), entity.getZ());
        if (stage == null) return null;
        stage = spread(level, stage, entity, leadOf(player, lead));
        if (!standable(level, stage.pokemon()) || !standable(level, stage.player())) {
            Wormholes.LOGGER.warn("[progression] {}'s miniboss stage isn't standable here ({} / {}): finding a spot instead",
                    level.dimension().location(), stage.pokemon(), stage.player());
            return null;
        }
        if (stage.ultraBeast() != null) {
            Vec3 at = stage.ultraBeast();
            float yaw = facing(at, stage.player());
            boss.moveHome(at, yaw);
            entity.getEntityData().set(PokemonEntity.getSPAWN_DIRECTION(), Mth.wrapDegrees(yaw));
        }
        Vec3 at = stage.player();
        player.teleportTo(level, at.x, at.y, at.z, Set.of(), facing(at, entity.position()), 0f);
        boss.reserve(player.getUUID(), stage.pokemon(), at);
        Wormholes.LOGGER.debug("[progression] {}'s miniboss stage in {}: Pokemon {}, player {}, camera {}", player.getGameProfile().getName(),
                level.dimension().location(), stage.pokemon(), at, stage.camera());
        return stage;
    }

    /**
     * Spreads the stage for these two Pokemon's sizes: they end up at least size(both) + STAGE_GAP apart, the player's
     * Pokemon moving out first and the Ultra Beast stepping back where there's no ground. The camera pulls back to match.
     */
    private static MinibossStages.Stage spread(ServerLevel level, MinibossStages.Stage stage, PokemonEntity entity, @Nullable Pokemon lead) {
        Vec3 beast = stage.ultraBeast() != null ? stage.ultraBeast() : entity.position();
        Vec3 toPokemon = new Vec3(stage.pokemon().x - beast.x, 0, stage.pokemon().z - beast.z);
        Vec3 toPlayer = new Vec3(stage.player().x - beast.x, 0, stage.player().z - beast.z);
        double pokemonAt = toPokemon.length(), playerAt = toPlayer.length();
        if (pokemonAt < 0.5 || playerAt < 0.5) return stage;
        double beastSize = size(entity.getBbWidth(), entity.getBbHeight());
        double leadSize = lead == null ? 1 : size(lead.getForm().getHitbox().width() * lead.getForm().getBaseScale() * lead.getScaleModifier(),
                lead.getForm().getHitbox().height() * lead.getForm().getBaseScale() * lead.getScaleModifier());
        double apartWant = Math.max(pokemonAt, beastSize + leadSize + STAGE_GAP);
        double behind = Math.max(playerAt - pokemonAt, leadSize + BEHIND);
        Vec3 dir = toPokemon.scale(1 / pokemonAt), playerDir = toPlayer.scale(1 / playerAt);
        Vec3 middle0 = beast.add(dir.scale(pokemonAt / 2));
        double backMost = stage.ultraBeast() == null ? 0 : BACK_MOST;
        for (double back = 0; back <= backMost + 1e-6; back += BACK_STEP) {
            Vec3 b = beast;
            if (back > 0) {
                b = ground(level, beast.subtract(dir.scale(back)), beast.y + SEAT_UP, beast.y - SEAT_DOWN);
                if (b == null || !standable(level, b)) continue;
            }
            double pd = Math.max(pokemonAt, apartWant - back);
            Vec3 pokemon = ground(level, beast.add(dir.scale(pd)).with(Direction.Axis.Y, stage.pokemon().y),
                    stage.pokemon().y + SEAT_UP, stage.pokemon().y - SEAT_DOWN);
            Vec3 player = ground(level, beast.add(playerDir.scale(pd + behind)).with(Direction.Axis.Y, stage.player().y),
                    stage.player().y + SEAT_UP, stage.player().y - SEAT_DOWN);
            if (pokemon == null || player == null || !standable(level, pokemon) || !standable(level, player)) continue;
            double k = (pd + back) / pokemonAt;
            Vec3 middle = beast.add(dir.scale((pd - back) / 2));
            Vec3 camera = middle.add(stage.camera().subtract(middle0).scale(k));
            Vec3 look = middle.add(stage.look().subtract(middle0).scale(k));
            Vec3 beastMiddle = b.add(0, entity.getBbHeight() / 2, 0);
            if (!level.noCollision(new AABB(camera, camera).inflate(0.3)) || !sees(level, camera, beastMiddle, entity)
                    || !sees(level, camera, pokemon.add(0, 0.6, 0), entity)) continue;
            Wormholes.LOGGER.debug("[progression] miniboss layout: {} (size {}) and {} (size {}) {} apart: the Ultra Beast {} back, their Pokemon {} out, player {} behind it, camera x{}",
                    lead == null ? "?" : lead.getSpecies().getName(), f1(leadSize), entity.getPokemon().getSpecies().getName(), f1(beastSize),
                    f1(pd + back), f1(back), f1(pd), f1(behind), f1(k));
            return new MinibossStages.Stage(stage.ultraBeast() == null ? null : b, pokemon, player, camera, look, stage.fov());
        }
        Wormholes.LOGGER.debug("[progression] miniboss layout: no room to spread it here, the stage's own spots");
        return stage;
    }

    /** How far a Pokemon's model reaches out from its middle, roughly: half the larger of its hitbox's sides, times LOOKS. */
    private static double size(double width, double height) {
        return Math.max(width, height) / 2 * LOOKS;
    }

    private static String f1(double value) {
        return String.format(java.util.Locale.ROOT, "%.1f", value);
    }

    /** The Pokemon Boss.join will lead with: the lead asked for if it can fight, else the party's first that can. */
    private static @Nullable Pokemon leadOf(ServerPlayer player, @Nullable UUID lead) {
        Pokemon first = null;
        for (Pokemon pokemon : PlayerExtensionsKt.party(player)) {
            if (pokemon == null || pokemon.isFainted()) continue;
            if (lead != null && lead.equals(pokemon.getUuid())) return pokemon;
            if (first == null) first = pokemon;
        }
        return first;
    }

    /** The yaw that looks from one place toward another. */
    private static float facing(Vec3 from, Vec3 to) {
        return (float) (Mth.atan2(from.x - to.x, to.z - from.z) * Mth.RAD_TO_DEG);
    }

    private static boolean standable(ServerLevel level, Vec3 feet) {
        BlockPos below = BlockPos.containing(feet.x, feet.y - 0.5, feet.z);
        if (level.getBlockState(below).getCollisionShape(level, below).isEmpty()) return false;
        return level.noCollision(new AABB(feet.x - SEAT_HALF, feet.y + 0.01, feet.z - SEAT_HALF, feet.x + SEAT_HALF, feet.y + SEAT_HEIGHT,
                feet.z + SEAT_HALF));
    }

    /** Whether the stage's camera is in open air with a clear line to the Ultra Beast's middle and the Pokemon's spot. */
    private static boolean cameraClear(ServerLevel level, MinibossStages.Stage stage, PokemonEntity entity) {
        Vec3 camera = stage.camera();
        Vec3 middle = entity.position().add(0, entity.getBbHeight() / 2, 0);
        boolean clear = level.noCollision(new AABB(camera, camera).inflate(0.3))
                && sees(level, camera, middle, entity) && sees(level, camera, stage.pokemon().add(0, 0.6, 0), entity);
        if (!clear) Wormholes.LOGGER.warn("[progression] {}'s miniboss camera {} is blocked here: normal battle view",
                level.dimension().location(), camera);
        return clear;
    }

    private static boolean sees(ServerLevel level, Vec3 from, Vec3 to, PokemonEntity entity) {
        return level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, entity)).getType() == HitResult.Type.MISS;
    }

    private static void minibossAspect(Pokemon pokemon, boolean on) {
        if (pokemon.getForcedAspects().contains(MINIBOSS_ASPECT) == on) return;
        Set<String> forced = new HashSet<>(pokemon.getForcedAspects());
        if (on) forced.add(MINIBOSS_ASPECT);
        else forced.remove(MINIBOSS_ASPECT);
        pokemon.setForcedAspects(forced);
    }

    private static void stopMusic(Opening o) {
        if (o.music && !o.player.isRemoved()) new BattleMusicPacket(null, 1f, 1f, true).sendToPlayer(o.player);
    }

    private static void recall(ServerPlayer player) {
        for (Pokemon pokemon : PlayerExtensionsKt.party(player)) {
            PokemonEntity out = pokemon.getEntity();
            if (out != null && !out.isRemoved() && !out.isBattling()) out.recallWithAnimation();
        }
    }

    private static @Nullable Vec3 seatFor(Boss boss, ServerPlayer player, PokemonEntity entity) {
        Vec3 seat = seat((ServerLevel) entity.level(), entity, player);
        if (seat != null) boss.reserve(player.getUUID(), seat, player.position());
        Wormholes.LOGGER.debug("[progression] {}'s Pokemon go out at {}", player.getGameProfile().getName(), seat != null ? seat : "Cobblemon's spot");
        return seat;
    }

    /**
     * Where the player's Pokemon stands against the miniboss: on the line toward the player, SEAT_GAP past its edge, on
     * solid ground (or water) in sight of the Ultra Beast. Null when there's no such spot.
     */
    static @Nullable Vec3 seat(ServerLevel level, PokemonEntity boss, ServerPlayer player) {
        Vec3 from = boss.position();
        Vec3 toward = new Vec3(player.getX() - from.x, 0, player.getZ() - from.z);
        double apart = toward.length();
        Vec3 dir = apart > 0.5 ? toward.scale(1 / apart) : Vec3.directionFromRotation(0, boss.getYRot()).multiply(1, 0, 1).normalize();
        Vec3 side = new Vec3(-dir.z, 0, dir.x);
        double edge = boss.getBbWidth() / 2;
        double best = edge + SEAT_GAP;
        double most = Math.max(edge + 1, Math.min(best + 3, apart - 1));
        Vec3 middle = from.add(0, boss.getBbHeight() / 2, 0);
        List<Double> distances = new ArrayList<>();
        distances.add(Math.min(best, most));
        for (double d = 1; d <= SEAT_SEARCH; d++) {
            if (best - d >= edge + 1) distances.add(best - d);
            if (best + d <= most) distances.add(best + d);
        }
        for (double d : distances) {
            for (double s : SEAT_SIDES) {
                Vec3 at = from.add(dir.scale(d)).add(side.scale(s));
                Vec3 ground = ground(level, at, Math.max(from.y, player.getY()) + SEAT_UP, Math.min(from.y, player.getY()) - SEAT_DOWN);
                if (ground == null) continue;
                BlockHitResult hit = level.clip(new ClipContext(ground.add(0, 1, 0), middle, ClipContext.Block.COLLIDER,
                        ClipContext.Fluid.NONE, boss));
                if (hit.getType() == HitResult.Type.MISS) return ground;
            }
        }
        return null;
    }

    private static @Nullable Vec3 ground(ServerLevel level, Vec3 at, double top, double bottom) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = Mth.floor(top); y >= Mth.floor(bottom); y--) {
            pos.set(Mth.floor(at.x), y - 1, Mth.floor(at.z));
            VoxelShape below = level.getBlockState(pos).getCollisionShape(level, pos);
            if (below.isEmpty()) continue;
            Vec3 feet = new Vec3(at.x, y - 1 + below.max(Direction.Axis.Y), at.z);
            AABB room = new AABB(feet.x - SEAT_HALF, feet.y + 0.01, feet.z - SEAT_HALF, feet.x + SEAT_HALF, feet.y + SEAT_HEIGHT, feet.z + SEAT_HALF);
            if (level.noCollision(room)) return feet;
        }
        return null;
    }

    private static void face(ServerPlayer player, PokemonEntity boss) {
        PokemonBattle battle = BattleRegistry.getBattleByParticipatingPlayer(player);
        if (battle == null) return;
        for (ActiveBattlePokemon active : battle.getActivePokemon()) {
            BattlePokemon pokemon = active.getBattlePokemon();
            if (pokemon == null || !(pokemon.getActor() instanceof PlayerBattleActor actor) || !actor.getUuid().equals(player.getUUID())) continue;
            PokemonEntity out = pokemon.getEntity();
            if (out == null || out.isRemoved()) continue;
            float yaw = (float) (Mth.atan2(out.getX() - boss.getX(), boss.getZ() - out.getZ()) * Mth.RAD_TO_DEG);
            out.getNavigation().stop();
            out.setYRot(yaw);
            out.setYBodyRot(yaw);
            out.setYHeadRot(yaw);
        }
    }

    private static void tick() {
        if (!OPENINGS.isEmpty()) openings();
        if (MINIBOSSES.isEmpty()) return;
        for (Iterator<Map.Entry<PokemonEntity, Miniboss>> it = MINIBOSSES.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<PokemonEntity, Miniboss> entry = it.next();
            PokemonEntity entity = entry.getKey();
            Miniboss fight = entry.getValue();
            Boss boss = entity.isRemoved() ? null : Bosses.of(entity);
            if (boss == null) {
                it.remove();
                continue;
            }
            if (!fight.beaten) {
                if (entity.tickCount % APART_EVERY == 0) keepApart(entity, boss);
                continue;
            }
            fight.ticks++;
            boolean fighting = !boss.battles().isEmpty();
            // a boss with Rules ends its catch phase when nobody is fighting it or after BossConfig.catchSeconds
            int limit = fight.catchable ? BossConfig.get().catchSeconds * 20 : GONE_LIMIT;
            if (fighting && fight.ticks <= limit) continue;
            for (PokemonBattle battle : boss.battles()) battle.stop();
            if (!fight.catchable) vanish(entity, fight);
            entity.discard();
            it.remove();
        }
    }

    /** Keeps each player's Pokemon at least STAGE_GAP clear of the Ultra Beast for the whole battle. */
    private static void keepApart(PokemonEntity beast, Boss boss) {
        if (!(beast.level() instanceof ServerLevel level)) return;
        for (ServerPlayer player : boss.players()) {
            PokemonBattle battle = BattleRegistry.getBattleByParticipatingPlayer(player);
            if (battle == null) continue;
            for (ActiveBattlePokemon active : battle.getActivePokemon()) {
                BattlePokemon pokemon = active.getBattlePokemon();
                if (pokemon == null || !(pokemon.getActor() instanceof PlayerBattleActor actor) || !actor.getUuid().equals(player.getUUID())) continue;
                PokemonEntity out = pokemon.getEntity();
                if (out == null || out.isRemoved() || out.level() != level) continue;
                Vec3 away = new Vec3(out.getX() - beast.getX(), 0, out.getZ() - beast.getZ());
                double apart = away.length();
                double want = size(beast.getBbWidth(), beast.getBbHeight()) + size(out.getBbWidth(), out.getBbHeight()) + STAGE_GAP - 0.5;
                if (apart >= want - 0.25) continue;
                if (apart < 0.05) away = new Vec3(player.getX() - beast.getX(), 0, player.getZ() - beast.getZ());
                if (away.lengthSqr() < 1e-4) away = Vec3.directionFromRotation(0, beast.getYRot()).multiply(1, 0, 1);
                Vec3 dir = away.normalize();
                Vec3 at = beast.position().add(dir.scale(want));
                Vec3 ground = ground(level, at.with(Direction.Axis.Y, out.getY()), out.getY() + SEAT_UP, out.getY() - SEAT_DOWN);
                if (ground == null) {
                    // no ground behind their Pokemon: the Ultra Beast steps back instead
                    Vec3 back = beast.position().subtract(dir.scale(want - apart));
                    Vec3 beastGround = ground(level, back, beast.getY() + SEAT_UP, beast.getY() - SEAT_DOWN);
                    if (beastGround != null) {
                        boss.moveHome(beastGround, (float) (Mth.atan2(beastGround.x - out.getX(), out.getZ() - beastGround.z) * Mth.RAD_TO_DEG));
                        Wormholes.LOGGER.debug("[progression] {} stepped back from {}'s {} ({} blocks apart, wants {})", beast.getPokemon().getSpecies().getName(),
                                player.getGameProfile().getName(), out.getPokemon().getSpecies().getName(),
                                String.format(java.util.Locale.ROOT, "%.1f", apart), String.format(java.util.Locale.ROOT, "%.1f", want));
                        continue;
                    }
                }
                double y = ground != null ? ground.y : out.getY();
                float yaw = (float) (Mth.atan2(at.x - beast.getX(), beast.getZ() - at.z) * Mth.RAD_TO_DEG);
                out.getNavigation().stop();
                out.setDeltaMovement(Vec3.ZERO);
                out.moveTo(at.x, y, at.z, yaw, out.getXRot());
                out.setYBodyRot(yaw);
                out.setYHeadRot(yaw);
                Wormholes.LOGGER.debug("[progression] {}'s {} was {} blocks from {}: moved back to {}", player.getGameProfile().getName(),
                        out.getPokemon().getSpecies().getName(), String.format(java.util.Locale.ROOT, "%.1f", apart),
                        beast.getPokemon().getSpecies().getName(), String.format(java.util.Locale.ROOT, "%.1f", want));
            }
        }
    }

    private static void vanish(PokemonEntity entity, Miniboss fight) {
        if (entity.level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.PORTAL, entity.getX(), entity.getY() + entity.getBbHeight() / 2, entity.getZ(), 60,
                    entity.getBbWidth() / 2, entity.getBbHeight() / 2, entity.getBbWidth() / 2, 0.4);
            for (UUID id : fight.beatenBy) {
                ServerPlayer player = level.getServer().getPlayerList().getPlayer(id);
                if (player != null && HwModes.playsProgression(player)) {
                    player.sendSystemMessage(Component.translatable(KEY + "ultra_beast_escaped", entity.getPokemon().getSpecies().getTranslatedName())
                            .withStyle(ChatFormatting.GRAY));
                }
            }
        }
    }

    /** A Progression player has beaten this Ultra Beast (a miniboss): counted unless their ride doesn't count for them. */
    static void beat(ServerPlayer player, String beast) {
        if (!HwModes.playsProgression(player) || !tripCounts(player)) return;
        Progress progress = progress(player);
        if (progress.beat(beast)) return;
        progress = progress.with(beast);
        save(player, progress);
        List<String> required = required();
        Progress now = progress;
        long done = required.stream().filter(now::beat).count();
        Wormholes.LOGGER.debug("[progression] {} beat {} ({} of {})", player.getGameProfile().getName(), beast, done, required.size());
        // the message says how many Ultra Beasts are defeated and how many are left
        long left = required.size() - done;
        player.sendSystemMessage(Component.translatable(KEY + (left > 0 ? "ultra_beast_beaten" : "ultra_beast_beaten.last"),
                done, required.size(), left).withStyle(ChatFormatting.GOLD));
        if (done >= required.size() && !progress.necrozma()) tell(player, "all_ultra_beasts", ChatFormatting.GOLD);
    }

    /** Necrozma was beaten with this player in the fight: counts once every Ultra Beast is beaten. */
    public static void necrozmaDefeated(ServerPlayer player) {
        if (!HwModes.playsProgression(player) || progress(player).necrozma()) return;
        if (!tripCounts(player)) {
            tell(player, "necrozma_not_counted.ride", ChatFormatting.GRAY);
            return;
        }
        if (!allUltraBeastsBeaten(player)) {
            tell(player, "necrozma_not_counted", ChatFormatting.GRAY);
            return;
        }
        save(player, progress(player).withNecrozma(true));
        Wormholes.LOGGER.debug("[progression] {} beat Necrozma", player.getGameProfile().getName());
        tell(player, "necrozma_beaten", ChatFormatting.GOLD);
    }

    /** This player fought Hoopa Unbound when it was beaten (HoopaEvent). */
    public static void hoopaDefeated(ServerPlayer player) {
        if (!HwModes.playsProgression(player) || progress(player).hoopa()) return;
        save(player, progress(player).withHoopa(true));
        Wormholes.LOGGER.debug("[progression] {} beat Hoopa", player.getGameProfile().getName());
        tell(player, "hoopa_beaten", ChatFormatting.GOLD);
    }

    /** Whether Hyperspace may give this player a legendary: in Progression only once they've beaten Hoopa. */
    public static boolean hyperspaceLegendaryAllowed(@Nullable ServerPlayer player) {
        return !HwModes.playsProgression(player) || hoopaBeaten(player);
    }

    /** Hyperspace held back the legendary of a Progression player's trip (Spawns). */
    public static void hyperspaceLegendaryHeld(ServerPlayer player) {
        tell(player, "hyperspace_legendary_held", ChatFormatting.GRAY);
    }

    private static void tell(ServerPlayer player, String key, ChatFormatting style) {
        player.sendSystemMessage(Component.translatable(KEY + key).withStyle(style));
    }
}
