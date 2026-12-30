package dev.hyperspacewormholes.wormholes.world;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

record ZoneLayout(BlockPos arrival, double arrivalOffset, float yaw, @Nullable BlockPos spot, double spotOffset,
                  @Nullable Zone.Exit exit, @Nullable List<Wall> walls, boolean closed) {
    static ZoneLayout create(Vec3 arrival, float yaw, @Nullable Vec3 spot, Zone.Exit exit, List<Wall> walls) {
        // Only whole blocks fit in the positions. The offsets keep what's left for slabs and stairs
        BlockPos spotPos = spot == null ? null : BlockPos.containing(spot);
        double spotOffset = spot == null ? 0 : Mth.frac(spot.y);
        return new ZoneLayout(BlockPos.containing(arrival), Mth.frac(arrival.y), yaw, spotPos, spotOffset, exit, List.copyOf(walls),
                Wall.isClosed(walls));
    }

    // The walls stay where they are. Zone.getWallOffset has the difference
    ZoneLayout moveBy(int dx, int dy, int dz) {
        BlockPos movedSpot = spot == null ? null : spot.offset(dx, dy, dz);
        Zone.Exit movedExit = exit == null ? null : new Zone.Exit(exit.centre().add(dx, dy, dz), exit.yaw(), exit.pitch(), exit.radius());
        return new ZoneLayout(arrival.offset(dx, dy, dz), arrivalOffset, yaw, movedSpot, spotOffset, movedExit, walls, closed);
    }

    double getOffset(BlockPos pos) {
        if (pos.equals(arrival)) return arrivalOffset;
        if (pos.equals(spot)) return spotOffset;
        return 0;
    }
}
