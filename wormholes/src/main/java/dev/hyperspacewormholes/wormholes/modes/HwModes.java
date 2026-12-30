package dev.hyperspacewormholes.wormholes.modes;

import dev.hyperspacewormholes.Packets;
import dev.hyperspacewormholes.wormholes.*;
import dev.hyperspacewormholes.wormholes.network.*;
import dev.hyperspacewormholes.wormholes.ride.*;
import java.util.*;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

public final class HwModes {
    public static final String FROM_WORMHOLE = Progression.FROM_WORMHOLE;
    private static volatile boolean screenDisabled;

    private HwModes() {}

    // Only other mods use this
    public static void disableModeScreen() {
        screenDisabled = true;
    }

    public static boolean isModeScreenShown() {
        return !screenDisabled && GameplayConfig.local().showModeScreen;
    }

    public static boolean isModeScreenShown(@Nullable MinecraftServer server) {
        return isModeScreenShown() && !isProgressionForced(server);
    }

    public static boolean isProgressionForced(@Nullable MinecraftServer server) {
        return server != null && server.getGameRules().getBoolean(Wormholes.FORCE_PROGRESSION_MODE);
    }

    public static void onForceChanged(@Nullable MinecraftServer server, boolean forced) {
        if (server == null) return;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            HwMode picked = getChosenMode(player);
            if (picked == HwMode.PROGRESSION) continue;
            if (forced) {
                sendMessage(player, Component.translatable("mode.hyperspace_wormholes.forced.on"));
            } else if (picked == null && isModeScreenShown(server)) {
                askForMode(player);
            } else {
                Component mode = Component.translatable(getMode(player).translationKey());
                sendMessage(player, Component.translatable("mode.hyperspace_wormholes.forced.off", mode));
            }
        }
    }

    private static void sendMessage(ServerPlayer player, MutableComponent text) {
        player.sendSystemMessage(text.withStyle(ChatFormatting.GRAY));
    }

    public static void register() {
        Packets.toClient(ModePromptPayload.TYPE, ModePromptPayload.CODEC);
        Packets.toServer(ModeChoicePayload.TYPE, ModeChoicePayload.CODEC, (payload, player) -> choose(player, payload.mode()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent event) -> askForMode((ServerPlayer) event.getEntity()));
        Progression.register();
    }

    public static @Nullable HwMode getChosenMode(ServerPlayer player) {
        return HwMode.byId(player.getExistingDataOrNull(Wormholes.HW_MODE));
    }

    public static HwMode getMode(@Nullable ServerPlayer player) {
        if (player == null) return HwMode.STANDARD;
        if (isProgressionForced(player.server)) return HwMode.PROGRESSION;
        return Objects.requireNonNullElse(getChosenMode(player), HwMode.STANDARD);
    }

    public static boolean playsProgression(@Nullable ServerPlayer player) {
        return getMode(player) == HwMode.PROGRESSION;
    }

    public static void setMode(ServerPlayer player, HwMode mode) {
        player.setData(Wormholes.HW_MODE, mode.id());
    }

    public static void reset(ServerPlayer player) {
        player.removeData(Wormholes.HW_MODE);
        askForMode(player);
    }

    private static void askForMode(ServerPlayer player) {
        if (isModeScreenShown(player.server) && getChosenMode(player) == null && player.connection.hasChannel(ModePromptPayload.TYPE)) {
            PacketDistributor.sendToPlayer(player, ModePromptPayload.INSTANCE);
        }
    }

    private static void choose(ServerPlayer player, String id) {
        HwMode mode = HwMode.byId(id);
        if (mode == null || getChosenMode(player) != null || !isModeScreenShown()) return;
        setMode(player, mode);
        sendMessage(player, addForcedNote(player, createChosenMessage(mode)));
    }

    public static MutableComponent createChosenMessage(HwMode mode) {
        return Component.translatable("mode.hyperspace_wormholes.chosen", Component.translatable(mode.translationKey()));
    }

    public static MutableComponent addForcedNote(ServerPlayer player, MutableComponent message) {
        if (!isProgressionForced(player.server)) return message;
        return message.append(" ").append(Component.translatable("mode.hyperspace_wormholes.forced.note"));
    }

    static boolean isInSameMode(ServerPlayer player, @Nullable ServerPlayer rider) {
        return rider == null || rider == player || getMode(rider) == getMode(player);
    }

    public static boolean getsOwnCopy(@Nullable ServerPlayer rider, ServerPlayer passenger, boolean legendOrUltraBeast) {
        if (!legendOrUltraBeast || passenger == rider || isProgressionForced(passenger.server)) return true;
        return !playsProgression(passenger) || playsProgression(rider);
    }

    public static boolean getsOwnCopy(@Nullable ServerPlayer rider, ServerPlayer passenger, String properties) {
        boolean special = WormholePokemon.isLegendOrUltraBeast(properties) && !Progression.isLeftOut(properties);
        if (!getsOwnCopy(rider, passenger, special)) return false;
        if (!special || passenger == rider || legendaryAvailable(passenger, "")) return true;
        return WormholePokemon.isUltraBeast(properties) && Progression.isRequired(properties);
    }

    public static boolean legendaryAvailable(@Nullable ServerPlayer rider, String species) {
        return !playsProgression(rider) || Progression.hasBeatenNecrozma(rider);
    }

    public static WormholeType wormholeType(@Nullable ServerPlayer rider, WormholeType type) {
        if (type == WormholeType.GOLD && !legendaryAvailable(rider, "")) return WormholeType.RED;
        return type;
    }

    public static @Nullable String whiteDestination(@Nullable ServerPlayer rider, @Nullable String pokemon, int rings,
                                                     RandomSource random) {
        if (playsProgression(rider)) return Progression.pickWhiteDestination(rider, pokemon, rings, random);
        return pokemon;
    }

    public static boolean shinyAllowed(@Nullable ServerPlayer player, String properties) {
        return legendaryAvailable(player, "") || !WormholePokemon.isUltraBeast(properties) || Progression.isLeftOut(properties);
    }

    public static void arrived(@Nullable ServerPlayer rider, List<ServerPlayer> passengers) {
        Progression.onArrived(rider, passengers);
    }

    public static int[] distortionStarWeights(@Nullable ServerPlayer player) {
        GameplayConfig config = GameplayConfig.get();
        return playsProgression(player) ? config.distortionStarWeights : config.standardDistortionStarWeights;
    }

    public static int hoopaPity(@Nullable ServerPlayer player) {
        return playsProgression(player) ? 0 : GameplayConfig.get().hoopaPity;
    }

    public static boolean hyperspaceLegendaryAvailable(@Nullable ServerPlayer player) {
        return !playsProgression(player) || Progression.hasBeatenHoopa(player);
    }

    public static void beatHoopa(ServerPlayer player) {
        Progression.hoopaDefeated(player);
    }

    public static void hyperspaceLegendaryHeld(ServerPlayer player) {
        Progression.sendMessage(player, "hyperspace_legendary_held", ChatFormatting.GRAY);
    }
}
