package dev.hyperspacewormholes.wormholes.modes;

import com.cobblemon.mod.common.api.Priority;
import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.hyperspacewormholes.wormholes.GameplayConfig;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.ride.WormholePokemon;
import dev.hyperspacewormholes.wormholes.ride.WormholeType;
import dev.hyperspacewormholes.wormholes.network.ModeChoicePayload;
import dev.hyperspacewormholes.wormholes.network.ModePromptPayload;
import kotlin.Unit;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Each player's H&W mode, saved on the player (Wormholes.HW_MODE). A player who hasn't picked is sent ModePromptPayload
 * on every join until they do; after that only an operator can change it (/progression mode). The hooks below are
 * where Progression changes the rules; in Standard each lets everything through. On a shared ride the rider's mode
 * decides. Other mods can turn the mode screen off (disableModeScreen) and set modes (setMode).
 */
public final class HwModes {
    public static final boolean PROGRESSION_BUILT = true;
    private static volatile boolean screenDisabled;
    /** The tag every Pokemon past a wormhole gets; Progression's catch rules apply to these. */
    public static final String FROM_WORMHOLE = Progression.FROM_WORMHOLE;

    private HwModes() {}

    /** For other mods: never show the mode screen. Call once at start-up; players who haven't picked play Standard. */
    public static void disableModeScreen() {
        if (!screenDisabled) Wormholes.LOGGER.debug("Another mod turned off the H&W mode screen");
        screenDisabled = true;
    }

    /** Whether players who haven't picked a mode are shown the mode screen. */
    public static boolean modeScreenShown() {
        return !screenDisabled && GameplayConfig.local().showModeScreen;
    }

    /** For other mods: gives the player this mode, as if they had picked it, without a chat line or the screen. */
    public static void setMode(ServerPlayer player, HwMode mode) {
        set(player, mode);
        Wormholes.LOGGER.debug("{}'s H&W mode was set to {}", player.getGameProfile().getName(), mode.id());
    }

    public static void register() {
        PayloadTypeRegistry.playS2C().register(ModePromptPayload.TYPE, ModePromptPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(ModeChoicePayload.TYPE, ModeChoicePayload.CODEC);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> prompt(handler.getPlayer()));
        ServerPlayNetworking.registerGlobalReceiver(ModeChoicePayload.TYPE, (payload, context) -> choose(context.player(), payload.mode()));
        CobblemonEvents.THROWN_POKEBALL_HIT.subscribe(Priority.NORMAL, event -> {
            Entity thrower = event.getPokeBall().getOwner();
            if (thrower instanceof ServerPlayer player && !event.isCanceled() && !mayCatch(player, event.getPokemon())) event.cancel();
            return Unit.INSTANCE;
        });
        Progression.register();
    }

    /** The mode the player picked, or null if they never have. */
    public static @Nullable HwMode chosen(ServerPlayer player) {
        return HwMode.byId(player.getAttached(Wormholes.HW_MODE));
    }

    /** The player's mode; one who hasn't picked yet plays Standard. */
    public static HwMode of(@Nullable ServerPlayer player) {
        HwMode mode = player == null ? null : chosen(player);
        return mode == null ? HwMode.STANDARD : mode;
    }

    /** Whether Progression's rules apply to this player. */
    public static boolean playsProgression(@Nullable ServerPlayer player) {
        return PROGRESSION_BUILT && of(player) == HwMode.PROGRESSION;
    }

    public static void set(ServerPlayer player, HwMode mode) {
        player.setAttached(Wormholes.HW_MODE, mode.id());
    }

    /** Forgets the player's answer and asks them again (when the mode screen is on). */
    public static void reset(ServerPlayer player) {
        player.removeAttached(Wormholes.HW_MODE);
        prompt(player);
    }

    private static void prompt(ServerPlayer player) {
        if (modeScreenShown() && chosen(player) == null && ServerPlayNetworking.canSend(player, ModePromptPayload.TYPE)) {
            ServerPlayNetworking.send(player, ModePromptPayload.INSTANCE);
        }
    }

    private static void choose(ServerPlayer player, String id) {
        HwMode mode = HwMode.byId(id);
        if (mode == null || chosen(player) != null || !modeScreenShown()) return;
        set(player, mode);
        Wormholes.LOGGER.debug("{} picked the {} H&W mode", player.getGameProfile().getName(), mode.id());
        player.sendSystemMessage(chosenMessage(mode).withStyle(ChatFormatting.GRAY));
    }

    public static MutableComponent chosenMessage(HwMode mode) {
        return mode == HwMode.PROGRESSION && !PROGRESSION_BUILT
                ? Component.translatable("mode.hyperspace_wormholes.chosen.progression_later")
                : Component.translatable("mode.hyperspace_wormholes.chosen", Component.translatable(mode.translationKey()));
    }

    /** The mode a ride plays by: its rider's. */
    public static HwMode rideMode(@Nullable ServerPlayer rider) {
        return of(rider);
    }

    /** Whether a passenger gets their own copy: not a legendary or Ultra Beast on a Standard ride if they play Progression. */
    public static boolean getsOwnCopy(@Nullable ServerPlayer rider, ServerPlayer passenger, boolean legendOrUltraBeast) {
        if (!legendOrUltraBeast || passenger == rider) return true;
        return !(of(passenger) == HwMode.PROGRESSION && rideMode(rider) != HwMode.PROGRESSION);
    }

    /** Whether what happens on a ride counts towards this player's Progression: not on someone else's Standard ride. */
    public static boolean countsTowardsProgression(ServerPlayer player, @Nullable ServerPlayer rider) {
        return rider == null || rider == player || rideMode(rider) == of(player);
    }

    /**
     * getsOwnCopy for these properties: a Progression passenger who hasn't beaten Necrozma also gets no legendary or
     * post-game Ultra Beast, only the story Ultra Beasts.
     */
    public static boolean getsOwnCopy(@Nullable ServerPlayer rider, ServerPlayer passenger, String properties) {
        boolean special = WormholePokemon.isLegendOrUltraBeast(properties);
        if (!getsOwnCopy(rider, passenger, special)) return false;
        if (!special || passenger == rider || !playsProgression(passenger) || Progression.necrozmaBeaten(passenger)) return true;
        return WormholePokemon.isUltraBeast(properties) && Progression.storyBeast(properties);
    }

    /** Whether a legendary can wait past the rider's coloured wormholes: in Progression only after Necrozma. */
    public static boolean legendaryAvailable(@Nullable ServerPlayer rider, String species) {
        return !playsProgression(rider) || Progression.necrozmaBeaten(rider);
    }

    /** With the difficulty colours, a gold wormhole holds a red one's Pokemon for a Progression rider without legendaries. */
    public static WormholeType wormholeType(@Nullable ServerPlayer rider, WormholeType type) {
        return type == WormholeType.GOLD && !legendaryAvailable(rider, "") ? WormholeType.RED : type;
    }

    /** What a white wormhole leads to; pokemon is Standard's pick (pity included), rings and random roll Progression's. */
    public static @Nullable String whiteDestination(@Nullable ServerPlayer rider, @Nullable String pokemon, int rings, RandomSource random) {
        return playsProgression(rider) ? Progression.whiteDestination(rider, pokemon, rings, random) : pokemon;
    }

    public static boolean mayCatch(ServerPlayer player, PokemonEntity pokemon) {
        return !playsProgression(player) || Progression.mayCatch(player, pokemon);
    }

    /** Whether a wormhole Pokemon may be shiny for this player: not an Ultra Beast in Progression before Necrozma. */
    public static boolean shinyAllowed(@Nullable ServerPlayer player, String properties) {
        return !playsProgression(player) || Progression.necrozmaBeaten(player) || !WormholePokemon.isUltraBeast(properties);
    }

    /** A ride has arrived: remembers whether it counts for each Progression passenger (Progression.arrived). */
    public static void arrived(@Nullable ServerPlayer rider, List<ServerPlayer> passengers) {
        Progression.arrived(rider, passengers);
    }

    public static int[] distortionStarWeights(@Nullable ServerPlayer player) {
        return playsProgression(player) ? GameplayConfig.get().distortionStarWeights : GameplayConfig.get().standardDistortionStarWeights;
    }

    /** Splices without Hoopa that make the next one Hoopa's (0: no pity). Progression has none. */
    public static int hoopaPity(@Nullable ServerPlayer player) {
        return playsProgression(player) ? 0 : GameplayConfig.get().hoopaPity;
    }

    /** Whether a Hyperspace trip may hold a legendary for this player: in Progression once they've beaten Hoopa. */
    public static boolean hyperspaceLegendaryAvailable(@Nullable ServerPlayer player) {
        return Progression.hyperspaceLegendaryAllowed(player);
    }

    /** This player beat Hoopa Unbound (HoopaEvent). */
    public static void beatHoopa(ServerPlayer player) {
        Progression.hoopaDefeated(player);
    }

    /** A Progression player's trip legendary was held back (no Hoopa yet): tells them. */
    public static void hyperspaceLegendaryHeld(ServerPlayer player) {
        Progression.hyperspaceLegendaryHeld(player);
    }
}
