package dev.hyperspacewormholes.wormholes.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.hyperspacewormholes.wormholes.network.RoarRequestPayload;
import dev.hyperspacewormholes.wormholes.ride.*;
import java.util.*;
import net.minecraft.client.*;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

public final class RoarClient {
    private static final Map<Integer, Long> ROARING_SINCE = new HashMap<>();
    private static KeyMapping roarKey;
    private static KeyMapping waystoneKey;

    static void registerKeys(IEventBus modBus) {
        roarKey = createKey(modBus, "roar", GLFW.GLFW_KEY_V);
        waystoneKey = createKey(modBus, "waystone_roar", GLFW.GLFW_KEY_COMMA);
    }

    private static KeyMapping createKey(IEventBus modBus, String name, int code) {
        KeyMapping key = new KeyMapping("key.hyperspace_wormholes." + name, InputConstants.Type.KEYSYM, code,
                "key.categories.hyperspace_wormholes");
        modBus.addListener(RegisterKeyMappingsEvent.class, event -> event.register(key));
        return key;
    }

    static void tick(Minecraft mc) {
        while (roarKey.consumeClick()) sendRequest(mc, false);
        while (waystoneKey.consumeClick()) sendRequest(mc, true);
        if (mc.level == null) ROARING_SINCE.clear();
        else ROARING_SINCE.values().removeIf(since -> mc.level.getGameTime() - since > LegendRoar.ROAR_TICKS);
    }

    private static void sendRequest(Minecraft mc, boolean waystones) {
        if (mc.player != null && mc.player.getVehicle() != null && !UltraWarpRules.inWarp(mc.player)) {
            PacketDistributor.sendToServer(new RoarRequestPayload(waystones));
        }
    }

    static void startRoar(int entityId) {
        ROARING_SINCE.put(entityId, Minecraft.getInstance().level.getGameTime());
    }

    public static boolean isAnyRoaring() {
        return !ROARING_SINCE.isEmpty();
    }

    public static float getRoarAmount(Entity entity, float partialTick) {
        Long since = ROARING_SINCE.get(entity.getId());
        if (since == null) return 0f;
        float t = entity.level().getGameTime() - since + partialTick;
        return SmoothCurve.ease(Math.min(t / 6f, (LegendRoar.ROAR_TICKS - t) / 8f));
    }
}
