package dev.hyperspacewormholes.hyperspace;

import java.util.*;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

class EdgeLine {
    static final int CULL_GROUP = 32;

    private static final float NORMAL_TEST_DISTANCE = 0.6f;
    private static final int DIRECTION_REACH = 4;
    private static final float SAME_SPOT = 1.0E-3f;

    final List<EdgePoint> points;
    final boolean isClosed;
    final AABB[] groupBounds;

    private EdgeLine(List<EdgePoint> points, boolean isClosed) {
        this.points = points;
        this.isClosed = isClosed;
        groupBounds = new AABB[Mth.positiveCeilDiv(getSegmentCount(), CULL_GROUP)];
        for (int i = 0; i < getSegmentCount(); i++) {
            AABB box = getBounds(i);
            groupBounds[i / CULL_GROUP] = i % CULL_GROUP == 0 ? box : groupBounds[i / CULL_GROUP].minmax(box);
        }
    }

    private record Normal(float x, float z) {
        Normal flip() {
            return new Normal(-x, -z);
        }
    }

    static EdgeLine create(IslandOutline outline, List<EdgePoint> corners, boolean isClosed) {
        List<EdgePoint> points = roundCorners(roundCorners(corners, isClosed), isClosed);
        List<EdgePoint> result = new ArrayList<>();
        float along = 0;
        Normal normal = new Normal(0, 0);
        for (int i = 0; i < points.size(); i++) {
            EdgePoint p = points.get(i);
            if (i > 0) along += points.get(i - 1).getDistance(p);
            EdgePoint before = findDifferentPoint(points, i, -1, isClosed);
            EdgePoint after = findDifferentPoint(points, i, 1, isClosed);
            if (before.getDistance(after) != 0) normal = findNormal(outline, p, before, after);
            result.add(new EdgePoint(p.x(), p.y(), p.z(), normal.x, normal.z, along, getPhase(outline, p)));
        }
        return new EdgeLine(result, isClosed);
    }

    private static Normal findNormal(IslandOutline outline, EdgePoint p, EdgePoint before, EdgePoint after) {
        float length = before.getDistance(after);
        Normal normal = new Normal((after.z() - before.z()) / length, -(after.x() - before.x()) / length);
        boolean pointsOut = outline.isOpen(Mth.floor(p.x() + normal.x * NORMAL_TEST_DISTANCE) - outline.x0,
                Mth.floor(p.z() + normal.z * NORMAL_TEST_DISTANCE) - outline.z0, p.y());
        return pointsOut ? normal : normal.flip();
    }

    // The greyscale shader works out the same phase. Change it there too or the grey won't line up with the glow
    private static float getPhase(IslandOutline outline, EdgePoint p) {
        float angle = (float) Math.atan2(p.z() - outline.getCentreZ(), p.x() - outline.getCentreX());
        return 7 * angle / Mth.TWO_PI + 0.25f * Mth.sin(12 * angle) + 0.15f * Mth.sin(30 * angle + 1.3f);
    }

    // Cuts off every corner a quarter of the way along both sides (Chaikin's algorithm)
    private static List<EdgePoint> roundCorners(List<EdgePoint> points, boolean isClosed) {
        List<EdgePoint> rounded = new ArrayList<>();
        int segments = isClosed ? points.size() : points.size() - 1;
        if (!isClosed) rounded.add(points.getFirst());
        for (int i = 0; i < segments; i++) {
            EdgePoint p = points.get(i), q = points.get((i + 1) % points.size());
            rounded.add(new EdgePoint(p.x() * 0.75f + q.x() * 0.25f, p.y(), p.z() * 0.75f + q.z() * 0.25f));
            rounded.add(new EdgePoint(p.x() * 0.25f + q.x() * 0.75f, q.y(), p.z() * 0.25f + q.z() * 0.75f));
        }
        if (!isClosed) rounded.add(points.getLast());
        return rounded;
    }

    // Steps have two points with the same x and z, which don't give a direction
    private static EdgePoint findDifferentPoint(List<EdgePoint> points, int i, int step, boolean isClosed) {
        EdgePoint p = points.get(i);
        for (int k = 1; k <= DIRECTION_REACH; k++) {
            int j = isClosed ? Math.floorMod(i + step * k, points.size()) : i + step * k;
            if (j < 0 || j >= points.size()) break;
            EdgePoint other = points.get(j);
            if (Math.abs(other.x() - p.x()) + Math.abs(other.z() - p.z()) > SAME_SPOT) return other;
        }
        return p;
    }

    int getSegmentCount() {
        if (isClosed) return points.size();
        return points.size() - 1;
    }

    EdgePoint getNext(int i) {
        return points.get((i + 1) % points.size());
    }

    float getAlongAfter(int i) {
        if (i + 1 == points.size()) return points.get(i).along() + points.get(i).getDistance(getNext(i));
        return getNext(i).along();
    }

    AABB getBounds(int i) {
        EdgePoint p = points.get(i), q = getNext(i);
        return new AABB(Math.min(p.x(), q.x()) - 0.5, Math.min(p.y(), q.y()), Math.min(p.z(), q.z()) - 0.5,
                Math.max(p.x(), q.x()) + 0.5, Math.max(p.y(), q.y()) + 0.2, Math.max(p.z(), q.z()) + 0.5);
    }
}
