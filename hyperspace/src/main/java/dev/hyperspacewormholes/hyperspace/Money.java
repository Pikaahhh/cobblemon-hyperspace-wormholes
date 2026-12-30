package dev.hyperspacewormholes.hyperspace;

import java.math.BigInteger;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

public class Money {
    private static final String EXTENSIONS = "fr.harmex.cobbledollars.common.utils.extensions.";

    public static void give(ServerPlayer player, long amount) {
        if (!FabricLoader.getInstance().isModLoaded("cobbledollars")) return;
        BigInteger added = BigInteger.valueOf(amount);
        try {
            Class<?> extensions = Class.forName(EXTENSIONS + "PlayerExtensionKt");
            BigInteger balance = (BigInteger) extensions.getMethod("getCobbleDollars", Player.class).invoke(null, player);
            extensions.getMethod("setCobbleDollars", Player.class, BigInteger.class).invoke(null, player, balance.add(added));
        } catch (ReflectiveOperationException e) {
            Hyperspace.LOGGER.error("Couldn't reach CobbleDollars to give {} {}", player.getName().getString(), amount, e);
            return;
        }
        player.displayClientMessage(Component.literal("+" + formatAmount(added)).withStyle(ChatFormatting.GOLD), true);
    }

    private static String formatAmount(BigInteger amount) {
        try {
            Object text = Class.forName(EXTENSIONS + "BigIntegerExtensionsKt").getMethod("formatFull", BigInteger.class, boolean.class)
                    .invoke(null, amount, true);
            return ((Component) text).getString().replaceAll("\\s", "");
        } catch (ReflectiveOperationException | ClassCastException e) {
            return String.format("$%,d", amount);
        }
    }
}
