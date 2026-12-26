package dev.hyperspacewormholes.wormholes.modes;

import com.cobblemon.mod.common.api.Priority;
import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.hyperspacewormholes.wormholes.GameplayConfig;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.network.ModeChoicePayload;
import dev.hyperspacewormholes.wormholes.network.ModePromptPayload;
import dev.hyperspacewormholes.wormholes.ride.WormholePokemon;
import dev.hyperspacewormholes.wormholes.ride.WormholeType;
import kotlin.Unit;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** Each player's H&W mode and what it changes for them. */
public final class HwModes {
    public static final boolean PROGRESSION_BUILT = true;
    public static final String FROM_WORMHOLE = Progression.FROM_WORMHOLE;
    private static volatile boolean screenDisabled;

    private HwModes() {}

    public static void disableModeScreen() {
        if (!screenDisabled) Wormholes.LOGGER.debug("Another mod turned off the H&W mode screen");
        screenDisabled = true;
    }

    public static boolean modeScreenShown() {
        return !screenDisabled && GameplayConfig.local().showModeScreen;
    }

    public static boolean modeScreenShown(@Nullable MinecraftServer server) {
        return modeScreenShown() && !progressionForced(server);
    }

    public static boolean progressionForced(@Nullable MinecraftServer server) {
        return PROGRESSION_BUILT && server != null && server.getGameRules().getBoolean(Wormholes.FORCE_PROGRESSION_MODE);
    }

    public static void forceChanged(@Nullable MinecraftServer server, boolean forced) {
        if (server == null) return;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            HwMode picked = chosen(player);
            if (picked == HwMode.PROGRESSION) continue;
            if (forced) {
                player.sendSystemMessage(Component.translatable("mode.hyperspace_wormholes.forced.on").withStyle(ChatFormatting.GRAY));
            } else if (picked == null && modeScreenShown(server)) {
                prompt(player);
            } else {
                player.sendSystemMessage(Component.translatable("mode.hyperspace_wormholes.forced.off",
                        Component.translatable(of(player).translationKey())).withStyle(ChatFormatting.GRAY));
            }
        }
    }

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

    public static @Nullable HwMode chosen(ServerPlayer player) {
        return HwMode.byId(player.getAttached(Wormholes.HW_MODE));
    }

    public static HwMode of(@Nullable ServerPlayer player) {
        if (player == null) return HwMode.STANDARD;
        if (progressionForced(player.server)) return HwMode.PROGRESSION;
        HwMode mode = chosen(player);
        return mode == null ? HwMode.STANDARD : mode;
    }

    public static boolean playsProgression(@Nullable ServerPlayer player) {
        return PROGRESSION_BUILT && of(player) == HwMode.PROGRESSION;
    }

    public static void set(ServerPlayer player, HwMode mode) {
        player.setAttached(Wormholes.HW_MODE, mode.id());
    }

    public static void reset(ServerPlayer player) {
        player.removeAttached(Wormholes.HW_MODE);
        prompt(player);
    }

    private static void prompt(ServerPlayer player) {
        if (modeScreenShown(player.server) && chosen(player) == null && ServerPlayNetworking.canSend(player, ModePromptPayload.TYPE)) {
            ServerPlayNetworking.send(player, ModePromptPayload.INSTANCE);
        }
    }

    private static void choose(ServerPlayer player, String id) {
        HwMode mode = HwMode.byId(id);
        if (mode == null || chosen(player) != null || !modeScreenShown()) return;
        set(player, mode);
        Wormholes.LOGGER.debug("{} picked the {} H&W mode", player.getGameProfile().getName(), mode.id());
        player.sendSystemMessage(withForcedNote(player, chosenMessage(mode)).withStyle(ChatFormatting.GRAY));
    }

    public static MutableComponent chosenMessage(HwMode mode) {
        return mode == HwMode.PROGRESSION && !PROGRESSION_BUILT
                ? Component.translatable("mode.hyperspace_wormholes.chosen.progression_later")
                : Component.translatable("mode.hyperspace_wormholes.chosen", Component.translatable(mode.translationKey()));
    }

    public static MutableComponent withForcedNote(ServerPlayer player, MutableComponent message) {
        return progressionForced(player.server)
                ? message.append(" ").append(Component.translatable("mode.hyperspace_wormholes.forced.note")) : message;
    }

    public static HwMode rideMode(@Nullable ServerPlayer rider) {
        return of(rider);
    }

    public static boolean getsOwnCopy(@Nullable ServerPlayer rider, ServerPlayer passenger, boolean legendOrUltraBeast) {
        if (!legendOrUltraBeast || passenger == rider || progressionForced(passenger.server)) return true;
        return !(of(passenger) == HwMode.PROGRESSION && rideMode(rider) != HwMode.PROGRESSION);
    }

    public static boolean countsTowardsProgression(ServerPlayer player, @Nullable ServerPlayer rider) {
        return rider == null || rider == player || rideMode(rider) == of(player);
    }

    public static boolean getsOwnCopy(@Nullable ServerPlayer rider, ServerPlayer passenger, String properties) {
        boolean special = WormholePokemon.isLegendOrUltraBeast(properties) && !Progression.leftOut(properties);
        if (!getsOwnCopy(rider, passenger, special)) return false;
        if (!special || passenger == rider || !playsProgression(passenger) || Progression.necrozmaBeaten(passenger)) return true;
        return WormholePokemon.isUltraBeast(properties) && Progression.storyBeast(properties);
    }

    public static boolean legendaryAvailable(@Nullable ServerPlayer rider, String species) {
        return !playsProgression(rider) || Progression.necrozmaBeaten(rider);
    }

    public static WormholeType wormholeType(@Nullable ServerPlayer rider, WormholeType type) {
        return type == WormholeType.GOLD && !legendaryAvailable(rider, "") ? WormholeType.RED : type;
    }

    public static @Nullable String whiteDestination(@Nullable ServerPlayer rider, @Nullable String pokemon, int rings, RandomSource random) {
        return playsProgression(rider) ? Progression.whiteDestination(rider, pokemon, rings, random) : pokemon;
    }

    public static boolean mayCatch(ServerPlayer player, PokemonEntity pokemon) {
        return !playsProgression(player) || Progression.mayCatch(player, pokemon);
    }

    public static boolean shinyAllowed(@Nullable ServerPlayer player, String properties) {
        return !playsProgression(player) || Progression.necrozmaBeaten(player) || !WormholePokemon.isUltraBeast(properties)
                || Progression.leftOut(properties);
    }

    public static void arrived(@Nullable ServerPlayer rider, List<ServerPlayer> passengers) {
        Progression.arrived(rider, passengers);
    }

    public static int[] distortionStarWeights(@Nullable ServerPlayer player) {
        return playsProgression(player) ? GameplayConfig.get().distortionStarWeights : GameplayConfig.get().standardDistortionStarWeights;
    }

    public static int hoopaPity(@Nullable ServerPlayer player) {
        return playsProgression(player) ? 0 : GameplayConfig.get().hoopaPity;
    }

    public static boolean hyperspaceLegendaryAvailable(@Nullable ServerPlayer player) {
        return Progression.hyperspaceLegendaryAllowed(player);
    }

    public static void beatHoopa(ServerPlayer player) {
        Progression.hoopaDefeated(player);
    }

    public static void hyperspaceLegendaryHeld(ServerPlayer player) {
        Progression.hyperspaceLegendaryHeld(player);
    }
}
