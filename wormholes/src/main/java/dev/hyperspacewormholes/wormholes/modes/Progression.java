package dev.hyperspacewormholes.wormholes.modes;

import com.cobblemon.mod.common.api.Priority;
import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.pokemon.*;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.hyperspacewormholes.wormholes.*;
import dev.hyperspacewormholes.wormholes.boss.*;
import dev.hyperspacewormholes.wormholes.ride.*;
import java.util.*;
import kotlin.Unit;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import org.jetbrains.annotations.Nullable;

public final class Progression {
    public static final String FROM_WORMHOLE = "hyperspace_wormholes.from_wormhole";
    public static final String MINIBOSS_ASPECT = "hyperspace_miniboss";
    private static final String LANG_KEY = "progression.hyperspace_wormholes.";
    private static final Set<String> SPECIAL_LABELS = Set.of("legendary", "mythical", "paradox");
    private static final Set<String> ALWAYS_CATCHABLE = Set.of("necrozma", "hoopa");

    public record Progress(List<String> ultraBeasts, boolean necrozma, boolean hoopa) {
        public static final Progress NONE = new Progress(List.of(), false, false);
        public static final Codec<Progress> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.listOf().optionalFieldOf("ultra_beasts", List.of()).forGetter(Progress::ultraBeasts),
                Codec.BOOL.optionalFieldOf("necrozma", false).forGetter(Progress::necrozma),
                Codec.BOOL.optionalFieldOf("hoopa", false).forGetter(Progress::hoopa)).apply(instance, Progress::new));

        public boolean hasBeaten(String beast) {
            return ultraBeasts.contains(beast);
        }

        Progress with(String beast) {
            List<String> beasts = new ArrayList<>(ultraBeasts);
            if (!hasBeaten(beast)) beasts.add(beast);
            return new Progress(List.copyOf(beasts), necrozma, hoopa);
        }

        Progress without(String beast) {
            return new Progress(ultraBeasts.stream().filter(beaten -> !beaten.equals(beast)).toList(), necrozma, hoopa);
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
    private static final Map<UUID, Boolean> RODE_IN_OWN_MODE = new HashMap<>();
    private static @Nullable MinecraftServer server;

    private Progression() {}

    static void register() {
        CobblemonEvents.THROWN_POKEBALL_HIT.subscribe(Priority.NORMAL, event -> {
            if (event.isCanceled() || !(event.getPokeBall().getOwner() instanceof ServerPlayer player)) return Unit.INSTANCE;
            if (blockCatch(player, event.getPokemon())) event.cancel();
            return Unit.INSTANCE;
        });
        MinibossStages.register();
        ServerLifecycleEvents.SERVER_STARTED.register(started -> server = started);
        Minibosses.register();
        ServerLifecycleEvents.SERVER_STOPPED.register(stopped -> {
            RODE_IN_OWN_MODE.clear();
            server = null;
        });
        CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) ->
                dispatcher.register(ProgressionCommand.createNode()));
    }

    public static Progress getProgress(ServerPlayer player) {
        return player.getAttachedOrElse(PROGRESS, Progress.NONE);
    }

    static void save(ServerPlayer player, Progress progress) {
        player.setAttached(PROGRESS, progress);
    }

    public static void reset(ServerPlayer player) {
        player.removeAttached(PROGRESS);
    }

    public static boolean hasBeatenNecrozma(@Nullable ServerPlayer player) {
        return player != null && getProgress(player).necrozma();
    }

    public static boolean hasBeatenHoopa(@Nullable ServerPlayer player) {
        return player != null && getProgress(player).hoopa();
    }

    public static List<String> getRequired() {
        return getUltraBeasts(UltraBeasts.Counts.REQUIRED);
    }

    public static List<String> getPostGame() {
        return getUltraBeasts(UltraBeasts.Counts.POST_GAME);
    }

    public static List<String> getRemaining(ServerPlayer player) {
        Progress progress = getProgress(player);
        return getRequired().stream().filter(beast -> !progress.hasBeaten(beast)).toList();
    }

    private static List<String> getUltraBeasts(UltraBeasts.Counts counts) {
        return WormholePokemon.getPossibleUltraBeasts().stream().filter(name -> getCounts(name) == counts)
                .filter(Progression::canBeFound).toList();
    }

    private static boolean canBeFound(String name) {
        UltraBeasts.Beast beast = UltraBeasts.getBeast(name);
        if (beast == null) return false;
        return beast.home() == null || server == null || server.getLevel(beast.home()) != null;
    }

    private static @Nullable UltraBeasts.Counts getCounts(String beast) {
        UltraBeasts.Beast found = UltraBeasts.getBeast(getBeastId(beast));
        return found == null ? null : found.counts();
    }

    private static @Nullable UltraBeasts.Counts readCounts(String properties) {
        return Arrays.stream(properties.trim().split("\\s+")).filter(part -> part.startsWith("species=")).findFirst()
                .map(part -> getCounts(getBeastId(part.substring("species=".length())))).orElse(null);
    }

    static boolean isRequired(String properties) {
        return readCounts(properties) == UltraBeasts.Counts.REQUIRED;
    }

    public static boolean isLeftOut(String properties) {
        return readCounts(properties) == UltraBeasts.Counts.NONE;
    }

    static boolean isLeftOut(Pokemon pokemon) {
        return getCounts(getBeastId(pokemon)) == UltraBeasts.Counts.NONE;
    }

    public static String getBeastId(String species) {
        UltraBeasts.Beast found = UltraBeasts.getBeast(species);
        if (found != null && found.progressAs() != null) return found.progressAs();
        return UltraBeasts.getName(species);
    }

    static String getBeastId(Pokemon pokemon) {
        return getBeastId(pokemon.getSpecies().getResourceIdentifier().getPath());
    }

    static void onArrived(@Nullable ServerPlayer rider, List<ServerPlayer> passengers) {
        if (rider != null) RODE_IN_OWN_MODE.put(rider.getUUID(), true);
        for (ServerPlayer passenger : passengers) {
            if (passenger == rider) continue;
            boolean counts = HwModes.isInSameMode(passenger, rider);
            RODE_IN_OWN_MODE.put(passenger.getUUID(), counts);
            if (!counts && HwModes.playsProgression(passenger)) sendMessage(passenger, "ride_not_counted", ChatFormatting.GRAY);
        }
    }

    static boolean didRideCount(ServerPlayer player) {
        return HwModes.isProgressionForced(player.server) || RODE_IN_OWN_MODE.getOrDefault(player.getUUID(), true);
    }

    static @Nullable String pickWhiteDestination(ServerPlayer rider, @Nullable String pokemon, int rings, RandomSource random) {
        Progress progress = getProgress(rider);
        List<String> remaining = getRemaining(rider);
        String picked;
        if (progress.necrozma()) picked = WormholePokemon.ultraBeastWorld(rings, random);
        else if (remaining.isEmpty()) picked = WormholePokemon.createUltraBeast("necrozma", random);
        else picked = pickUnfinishedWorld(progress, remaining, rings, random);
        return picked != null ? picked : pokemon;
    }

    private static @Nullable String pickUnfinishedWorld(Progress progress, List<String> remaining, int rings, RandomSource random) {
        double beatenWeight = GameplayConfig.get().progressionBeatenUltraBeastWeight;
        String picked = WormholePokemon.ultraBeastWorld(rings, random, beast -> switch (getCounts(beast)) {
            case REQUIRED -> progress.hasBeaten(getBeastId(beast)) ? beatenWeight : 1;
            case NONE -> 1;
            case null, default -> 0;
        });
        if (picked != null) return picked;
        return WormholePokemon.ultraBeastWorld(rings, random, beast -> remaining.contains(beast) ? 1 : 0);
    }

    private static boolean blockCatch(ServerPlayer player, PokemonEntity entity) {
        if (!HwModes.playsProgression(player)) return false;
        String reason = findCatchProblem(player, entity);
        if (reason == null) return false;
        sendMessage(player, "cant_catch." + reason, ChatFormatting.RED, entity.getPokemon().getSpecies().getTranslatedName());
        return true;
    }

    private static @Nullable String findCatchProblem(ServerPlayer player, PokemonEntity entity) {
        Pokemon pokemon = entity.getPokemon();
        Species species = pokemon.getSpecies();
        if (ALWAYS_CATCHABLE.contains(species.getResourceIdentifier().getPath())) return null;
        boolean fromWormhole = entity.getTags().contains(FROM_WORMHOLE);
        if (WormholePokemon.isUltraBeast(species)) {
            if (isLeftOut(pokemon)) return null;
            if (fromWormhole && !didRideCount(player)) return "not_your_ride";
            if (!hasBeatenNecrozma(player)) return "ultra_beast";
            Boss boss = Bosses.get(entity);
            boolean isBeaten = boss != null && boss.getPhase() == Boss.Phase.CATCH;
            return fromWormhole && !isBeaten ? "battle_first" : null;
        }

        if (species.getLabels().stream().noneMatch(SPECIAL_LABELS::contains)) return null;
        boolean fromHyperspace = pokemon.getPersistentData().getBoolean("hyperspace_boss");
        if (fromHyperspace && !hasBeatenHoopa(player)) return "hyperspace_legendary";
        if (fromWormhole && !didRideCount(player)) return "not_your_ride";
        return fromWormhole && !hasBeatenNecrozma(player) ? "legendary" : null;
    }

    static void markBeaten(ServerPlayer player, String beast) {
        Progress progress = getProgress(player);
        if (!HwModes.playsProgression(player) || !didRideCount(player) || progress.hasBeaten(beast)) return;
        save(player, progress.with(beast));

        int total = getRequired().size();
        int remaining = getRemaining(player).size();
        String message = remaining > 0 ? "ultra_beast_beaten" : "ultra_beast_beaten.last";
        sendMessage(player, message, ChatFormatting.GOLD, total - remaining, total, remaining);
        if (remaining == 0 && !progress.necrozma()) sendMessage(player, "all_ultra_beasts", ChatFormatting.GOLD);
    }

    public static void necrozmaDefeated(ServerPlayer player) {
        if (!HwModes.playsProgression(player) || getProgress(player).necrozma()) return;
        if (!didRideCount(player)) {
            sendMessage(player, "necrozma_not_counted.ride", ChatFormatting.GRAY);
            return;
        }
        if (!getRemaining(player).isEmpty()) {
            sendMessage(player, "necrozma_not_counted", ChatFormatting.GRAY);
            return;
        }
        save(player, getProgress(player).withNecrozma(true));
        sendMessage(player, "necrozma_beaten", ChatFormatting.GOLD);
    }

    public static void hoopaDefeated(ServerPlayer player) {
        if (!HwModes.playsProgression(player) || getProgress(player).hoopa()) return;
        save(player, getProgress(player).withHoopa(true));
        sendMessage(player, "hoopa_beaten", ChatFormatting.GOLD);
    }

    static void sendMessage(ServerPlayer player, String key, ChatFormatting style, Object... args) {
        player.sendSystemMessage(Component.translatable(LANG_KEY + key, args).withStyle(style));
    }
}
