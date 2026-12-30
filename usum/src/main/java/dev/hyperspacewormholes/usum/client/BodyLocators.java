package dev.hyperspacewormholes.usum.client;

import com.cobblemon.mod.common.client.render.MatrixWrapper;
import com.cobblemon.mod.common.client.render.models.blockbench.PosableState;
import com.cobblemon.mod.common.entity.PosableEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.*;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

public final class BodyLocators {
    private record LocatorSpec(String name, float fallbackHeight, boolean isRing, String... bones) {}

    private record Points(List<ModelPart> path, List<Vector3f> positions) {}

    // The missing i in "rotaton" is how the model spells it
    private static final List<LocatorSpec> LOCATORS = List.of(
            new LocatorSpec("movefx_chest", 0.55f, false, "chest"),
            new LocatorSpec("movefx_centre", 0.5f, false, "chest", "torso_lower"),
            new LocatorSpec("movefx_head", 0.85f, false, "head"),
            new LocatorSpec("movefx_rim", 0.6f, true,
                    "finger_left4", "finger_left8", "outer_wing_arch_left_rotaton", "membrane_lower_left2",
                    "finger_right4", "finger_right8", "outer_wing_arch_right_rotation", "membrane_lower_right2"));
    private static final int[][] AXIS_PAIRS = {{0, 1}, {0, 2}, {1, 2}};
    private static final Set<MatrixWrapper> addedLocators = Collections.newSetFromMap(new WeakHashMap<>());
    private static final Map<ModelPart, List<List<Points>>> pointCache = Collections.synchronizedMap(new WeakHashMap<>());

    public static void addMissingLocators(@Nullable Entity entity) {
        if (!(entity instanceof PosableEntity posable) || !(posable.getDelegate() instanceof PosableState state)) return;
        Map<String, MatrixWrapper> locators = state.getLocatorStates();
        MatrixWrapper root = locators.get("root");
        MatrixWrapper head = locators.get("head");
        if (root == null) return;
        Vector3f pos = root.getMatrix().getTranslation(new Vector3f());
        pos.y += entity.getBbHeight() / 2f;
        if (head != null) {
            float headY = head.getMatrix().getTranslation(new Vector3f()).y;
            pos.y = Math.max(pos.y, headY - 0.35f * entity.getBbHeight());
        }
        for (String name : List.of("middle", "target")) {
            MatrixWrapper locator = locators.computeIfAbsent(name, n -> {
                MatrixWrapper added = new MatrixWrapper();
                addedLocators.add(added);
                return added;
            });
            if (!addedLocators.contains(locator)) continue;
            locator.updateMatrix(new Matrix4f(root.getMatrix()).setTranslation(pos));
            locator.updatePosition(root.getPosition());
        }
    }

    public static Map<String, Matrix4f> compute(ModelPart joint, Matrix4f rootLocator, Matrix4f motion, float height) {
        List<List<Points>> resolved = pointCache.computeIfAbsent(joint, BodyLocators::findPoints);
        Matrix4f base = new Matrix4f(rootLocator).rotateZ(Mth.PI);
        Matrix4f orientation = new Matrix4f(rootLocator).setTranslation(0, 0, 0);
        Map<String, Matrix4f> out = new LinkedHashMap<>();
        for (int i = 0; i < LOCATORS.size(); i++) {
            LocatorSpec spec = LOCATORS.get(i);
            List<Vector3f> points = getWorldPoints(base, resolved.get(i));
            if (points.isEmpty()) {
                points.add(rootLocator.getTranslation(new Vector3f()).add(0, spec.fallbackHeight * height, 0));
            }
            Matrix4f at;
            if (spec.isRing && points.size() >= 3) at = fitCircle(points, orientation);
            else at = new Matrix4f().translation(getAverage(points)).mul(orientation);
            out.put(spec.name, new Matrix4f(motion).mul(at));
        }
        return out;
    }

    private static List<Vector3f> getWorldPoints(Matrix4f base, List<Points> sets) {
        List<Vector3f> worldPoints = new ArrayList<>();
        for (Points set : sets) {
            PoseStack stack = new PoseStack();
            stack.last().pose().set(base);
            for (ModelPart part : set.path) part.translateAndRotate(stack);
            Matrix4f pose = stack.last().pose();
            for (Vector3f point : set.positions) worldPoints.add(pose.transformPosition(new Vector3f(point).div(16f)));
        }
        return worldPoints;
    }

    private static Vector3f getAverage(List<Vector3f> points) {
        Vector3f sum = new Vector3f();
        points.forEach(sum::add);
        return sum.div(points.size());
    }

    private static void addOuterProduct(Matrix3f sum, Vector3f v) {
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 3; column++) {
                sum.setRowColumn(row, column, sum.getRowColumn(row, column) + v.get(row) * v.get(column));
            }
        }
    }

    private static Matrix4f fitCircle(List<Vector3f> points, Matrix4f orientation) {
        Vector3f average = getAverage(points);
        Vector3f normal = getFlattestDirection(points, average);
        Vector3f front = orientation.transformDirection(new Vector3f(0, 0, -1)).normalize();
        if (normal.dot(front) < 0) normal.negate();

        Vector3f guide = Math.abs(normal.y) < 0.9f ? new Vector3f(0, 1, 0) : new Vector3f(1, 0, 0);
        Vector3f across = guide.cross(normal).normalize();
        Vector3f along = new Vector3f(normal).cross(across);
        Vector3f centre = findCentre(points, average, across, along);

        Vector3f x = new Vector3f(0, 1, 0).cross(normal);
        if (x.lengthSquared() < 1e-6f) x.set(across);
        x.normalize();
        float scale = orientation.getScale(new Vector3f()).x;
        return new Matrix4f(new Matrix3f(x, new Vector3f(normal).cross(x), normal)).scaleLocal(scale).setTranslation(centre);
    }

    private static Vector3f getFlattestDirection(List<Vector3f> points, Vector3f average) {
        Matrix3f spread = new Matrix3f().zero();
        for (Vector3f p : points) addOuterProduct(spread, new Vector3f(p).sub(average));
        return getSmallestEigenvector(spread);
    }

    // Least squares fit of a circle, the points are nearly flat along across and along
    private static Vector3f findCentre(List<Vector3f> points, Vector3f average, Vector3f across, Vector3f along) {
        Matrix3f squares = new Matrix3f().zero();
        Vector3f sums = new Vector3f();
        for (Vector3f p : points) {
            Vector3f d = new Vector3f(p).sub(average);
            float u = d.dot(across), v = d.dot(along);
            Vector3f row = new Vector3f(2 * u, 2 * v, 1);
            addOuterProduct(squares, row);
            sums.add(row.mul(u * u + v * v));
        }

        Vector3f centre = new Vector3f(average);
        if (Math.abs(squares.determinant()) > 1e-9f) {
            Vector3f middle = squares.invert().transform(sums);
            centre.add(new Vector3f(across).mul(middle.x)).add(new Vector3f(along).mul(middle.y));
        }
        return centre;
    }

    // The Jacobi method by hand because JOML can't do eigenvectors
    private static Vector3f getSmallestEigenvector(Matrix3f m) {
        double[][] a = new double[3][3];
        double[][] v = {{1, 0, 0}, {0, 1, 0}, {0, 0, 1}};
        for (int i = 0; i < 9; i++) a[i / 3][i % 3] = m.getRowColumn(i / 3, i % 3);
        for (int sweep = 0; sweep < 32; sweep++) {
            double left = Math.abs(a[0][1]) + Math.abs(a[0][2]) + Math.abs(a[1][2]);
            if (left < 1e-12) break;
            for (int[] pair : AXIS_PAIRS) {
                int p = pair[0], q = pair[1];
                if (Math.abs(a[p][q]) < 1e-15) continue;
                double theta = (a[q][q] - a[p][p]) / (2 * a[p][q]);
                double t = Math.signum(theta == 0 ? 1 : theta) / (Math.abs(theta) + Math.sqrt(theta * theta + 1));
                double cos = 1 / Math.sqrt(t * t + 1), sin = t * cos;
                for (int k = 0; k < 3; k++) {
                    rotate(a, k, p, k, q, cos, sin);
                    rotate(v, k, p, k, q, cos, sin);
                }
                for (int k = 0; k < 3; k++) rotate(a, p, k, q, k, cos, sin);
            }
        }
        int best = a[1][1] < a[0][0] ? 1 : 0;
        if (a[2][2] < a[best][best]) best = 2;
        return new Vector3f((float) v[0][best], (float) v[1][best], (float) v[2][best]).normalize();
    }

    private static void rotate(double[][] m, int row0, int column0, int row1, int column1, double cos, double sin) {
        double a = m[row0][column0], b = m[row1][column1];
        m[row0][column0] = cos * a - sin * b;
        m[row1][column1] = sin * a + cos * b;
    }

    private static List<List<Points>> findPoints(ModelPart joint) {
        Map<String, List<ModelPart>> paths = new HashMap<>();
        collectPaths(joint, List.of(), paths);
        List<List<Points>> result = new ArrayList<>();
        for (LocatorSpec spec : LOCATORS) {
            List<Points> sets = new ArrayList<>();
            for (String bone : spec.bones) {
                List<ModelPart> path = paths.get(bone);
                if (path == null) continue;
                sets.add(new Points(path, spec.isRing ? List.of(new Vector3f()) : getCubeCentres(path.getLast())));
            }
            result.add(sets);
        }
        return result;
    }

    private static List<Vector3f> getCubeCentres(ModelPart part) {
        return part.cubes.stream().map(cube -> new Vector3f(
                (cube.minX + cube.maxX) / 2,
                (cube.minY + cube.maxY) / 2,
                (cube.minZ + cube.maxZ) / 2)).toList();
    }

    private static void collectPaths(ModelPart part, List<ModelPart> path, Map<String, List<ModelPart>> paths) {
        part.children.forEach((name, child) -> {
            List<ModelPart> childPath = new ArrayList<>(path);
            childPath.add(child);
            paths.putIfAbsent(name, childPath);
            collectPaths(child, childPath, paths);
        });
    }
}
