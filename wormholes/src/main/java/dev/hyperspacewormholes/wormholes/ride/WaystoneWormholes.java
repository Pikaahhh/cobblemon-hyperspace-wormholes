package dev.hyperspacewormholes.wormholes.ride;

import dev.hyperspacewormholes.wormholes.compat.WaystoneLinks;
import dev.hyperspacewormholes.wormholes.lodestone.Lodestones;
import java.util.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class WaystoneWormholes {
    private static final double FIRST_DISTANCE = 150;
    private static final double MIN_GAP = 60;

    public static List<WaystoneLinks.Target> getDestinations(ServerPlayer player) {
        List<WaystoneLinks.Target> targets = new ArrayList<>(WaystoneLinks.getActivatedWaystones(player));
        targets.addAll(Lodestones.getDestinations(player));
        return targets;
    }

    // No id means it's a lodestone
    public static Optional<WaystoneLinks.Landing> findLanding(MinecraftServer server, WaystoneLinks.Target target) {
        if (target.id() == null) return Lodestones.findLanding(server, target);
        return WaystoneLinks.findLanding(server, target);
    }

    private static double getDistance(WaystoneLinks.Target target, Vec3 from) {
        return Vec3.atBottomCenterOf(target.pos()).subtract(from).horizontalDistance();
    }

    public static List<WaystoneLinks.Target> sortByDistance(List<WaystoneLinks.Target> targets, Vec3 from) {
        return targets.stream().sorted(Comparator.comparingDouble(target -> getDistance(target, from))).toList();
    }

    public static List<WarpTunnel.Wormhole> createWormholes(long seed, List<WaystoneLinks.Target> targets, Vec3 from) {
        List<WarpTunnel.Wormhole> wormholes = new ArrayList<>();
        double at = 0;
        for (int i = 0; i < targets.size(); i++) {
            WaystoneLinks.Target target = targets.get(i);
            at = Math.max(Math.max(FIRST_DISTANCE, getDistance(target, from)), at + MIN_GAP);

            Random random = new Random(seed ^ (i * 0x9E3779B97F4A7C15L));
            double angle = random.nextDouble() * Math.PI * 2;
            double radius = Math.sqrt(random.nextDouble()) * WarpTunnel.LATERAL_SPREAD;
            float x = (float) (Math.cos(angle) * radius);
            float y = (float) (Math.sin(angle) * radius);

            WormholeType type = WormholeType.BLUE;
            if (target.dimension() == Level.NETHER) type = WormholeType.RED;
            else if (target.dimension() == Level.END) type = WormholeType.WHITE;
            wormholes.add(new WarpTunnel.Wormhole(i, at, x, y, 0, type));
        }
        return wormholes;
    }
}
