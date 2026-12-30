package dev.hyperspacewormholes.wormholes.compat;

import dev.hyperspacewormholes.wormholes.Wormholes;
import java.util.*;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.apache.commons.lang3.reflect.MethodUtils;
import org.jetbrains.annotations.Nullable;

public final class WaystoneLinks {
    private static final String API = "net.blay09.mods.waystones.api.WaystonesAPI";
    private static final boolean INSTALLED = FabricLoader.getInstance().isModLoaded("waystones");

    public record Target(@Nullable UUID id, String name, ResourceKey<Level> dimension, BlockPos pos) {}
    public record Landing(ServerLevel level, Vec3 pos, float yaw) {}

    @SuppressWarnings("unchecked")
    public static List<Target> getActivatedWaystones(ServerPlayer player) {
        if (!INSTALLED) return List.of();
        try {
            List<Target> targets = new ArrayList<>();
            Class<?> apiClass = Class.forName(API);
            for (Object waystone : (Collection<?>) MethodUtils.invokeStaticMethod(apiClass, "getActivatedWaystones", player)) {
                if (!(boolean) invoke(waystone, "isValid")) continue;
                UUID id = (UUID) invoke(waystone, "getWaystoneUid");
                Component name = (Component) invoke(waystone, "getEffectiveName");
                ResourceKey<Level> dimension = (ResourceKey<Level>) invoke(waystone, "getDimension");
                targets.add(new Target(id, name.getString(), dimension, (BlockPos) invoke(waystone, "getPos")));
            }
            return targets;
        } catch (ReflectiveOperationException | RuntimeException e) {
            Wormholes.LOGGER.warn("Couldn't read waystones for {}", player.getName().getString(), e);
            return List.of();
        }
    }

    public static Optional<Landing> findLanding(MinecraftServer server, Target target) {
        ServerLevel level = server.getLevel(target.dimension());
        if (!INSTALLED || level == null) return Optional.empty();
        try {
            Optional<?> waystone = (Optional<?>) MethodUtils.invokeStaticMethod(Class.forName(API), "getWaystone", server, target.id());
            if (waystone.isEmpty()) return Optional.empty();
            Optional<?> destination = (Optional<?>) MethodUtils.invokeMethod(waystone.get(), "resolveDestination", level);
            if (destination.isEmpty()) return Optional.empty();
            Vec3 pos = (Vec3) invoke(destination.get(), "location");
            Direction direction = (Direction) invoke(destination.get(), "direction");
            return Optional.of(new Landing(level, pos, direction.toYRot()));
        } catch (ReflectiveOperationException | RuntimeException e) {
            Wormholes.LOGGER.warn("Couldn't resolve waystone {}", target.name(), e);
            return Optional.empty();
        }
    }

    private static Object invoke(Object target, String methodName) throws ReflectiveOperationException {
        return MethodUtils.invokeMethod(target, methodName);
    }
}
