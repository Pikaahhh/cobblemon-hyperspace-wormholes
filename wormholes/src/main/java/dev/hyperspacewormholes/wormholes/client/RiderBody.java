package dev.hyperspacewormholes.wormholes.client;

import java.util.EnumMap;
import java.util.Map;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

public final class RiderBody {
    static final float PIXEL = 0.9375f / 16f;
    private static final float HIP_HEIGHT = 12;
    private static final float EYES_ABOVE_NECK = 3.65f;

    enum Part {
        HEAD(0, 24, -4, 0, -4, 4, 8, 4),
        BODY(0, 24, -4, -12, -2, 4, 0, 2),
        RIGHT_ARM(5, 22, -1, -10, -2, 3, 2, 2),
        LEFT_ARM(-5, 22, -3, -10, -2, 1, 2, 2),
        RIGHT_LEG(1.9f, 12, -2, -12, -2, 2, 0, 2),
        LEFT_LEG(-1.9f, 12, -2, -12, -2, 2, 0, 2);

        final Vector3f pivot;
        private final Vector3f min, max;

        Part(float x, float y, float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
            pivot = new Vector3f(x, y, 0);
            min = new Vector3f(minX, minY, minZ);
            max = new Vector3f(maxX, maxY, maxZ);
        }
    }

    final Matrix4f hips = new Matrix4f();
    private final Map<Part, Vector3f> angles = new EnumMap<>(Part.class);

    RiderBody() {
        for (Part part : Part.values()) angles.put(part, new Vector3f());
    }

    RiderBody set(Part part, float x, float y, float z) {
        angles.get(part).set(x, y, z);
        return this;
    }

    RiderBody setBoth(Part right, Part left, float x, float y, float z) {
        return set(right, x, y, z).set(left, x, -y, -z);
    }

    RiderBody setArms(float x, float y, float z) {
        return setBoth(Part.RIGHT_ARM, Part.LEFT_ARM, x, y, z);
    }

    RiderBody setLegs(float x, float y, float z) {
        return setBoth(Part.RIGHT_LEG, Part.LEFT_LEG, x, y, z);
    }

    Vector3f get(Part part) {
        return angles.get(part);
    }

    static Matrix4f turn(float x, float y, float z) {
        return new Matrix4f().rotationZYX(z * Mth.DEG_TO_RAD, y * Mth.DEG_TO_RAD, x * Mth.DEG_TO_RAD);
    }

    private Matrix4f getFeet() {
        return new Matrix4f(hips).scale(PIXEL).translate(0, -HIP_HEIGHT, 0);
    }

    private Matrix4f getPartMatrix(Part part) {
        Vector3f angle = angles.get(part);
        return getFeet().translate(part.pivot).mul(turn(angle.x, angle.y, angle.z));
    }

    Vector3f getSpot(float x, float y) {
        return hips.transformPosition(new Vector3f(x * PIXEL, y * PIXEL, 0));
    }

    Vector3f getEyes() {
        return getPartMatrix(Part.HEAD).transformPosition(new Vector3f(0, EYES_ABOVE_NECK, 0));
    }

    Vector3f getAnkle(Part leg) {
        return getPartMatrix(leg).transformPosition(new Vector3f(0, -9.5f, 0));
    }

    float getLowestPoint() {
        float lowest = Float.MAX_VALUE;
        for (Part part : Part.values()) {
            if (part == Part.RIGHT_ARM || part == Part.LEFT_ARM) continue;
            Matrix4f matrix = getPartMatrix(part);
            for (int i = 0; i < 8; i++) {
                float x = (i & 1) == 0 ? part.min.x : part.max.x;
                float y = (i & 2) == 0 ? part.min.y : part.max.y;
                float z = (i & 4) == 0 ? part.min.z : part.max.z;
                lowest = Math.min(lowest, matrix.transformPosition(new Vector3f(x, y, z)).y);
            }
        }
        return lowest;
    }

    private Vector3f getDirection(Part arm, Vector3f target) {
        return getFeet().invert().transformPosition(new Vector3f(target)).sub(arm.pivot).normalize();
    }

    void liftArm(Part arm, Vector3f target) {
        Vector3f direction = getDirection(arm, target);
        float lift = getLift(direction);
        set(arm, lift < -90 ? lift + 360 : lift, 0, 0);
    }

    // Lifts the arm then leans it in, otherwise the whole arm twists around
    void reachArm(Part arm, Vector3f target) {
        Vector3f direction = getDirection(arm, target);
        Vector3f angle = turn(getLift(direction), 0, 0).rotateZ((float) Math.asin(Mth.clamp(direction.x, -1, 1)))
                .getEulerAnglesZYX(new Vector3f()).mul(Mth.RAD_TO_DEG);
        set(arm, angle.x, angle.y, angle.z);
    }

    private static float getLift(Vector3f direction) {
        return (float) Mth.atan2(-direction.z, -direction.y) * Mth.RAD_TO_DEG;
    }

    // Minecraft draws players upside down, starting from the neck
    Matrix4f getModelMatrix() {
        return new Matrix4f(hips).scale(PIXEL).translate(0, HIP_HEIGHT, 0).rotateZ(Mth.PI).scale(16);
    }

    public void apply(PlayerModel<?> model) {
        pose(model.head, Part.HEAD);
        pose(model.body, Part.BODY);
        pose(model.rightArm, Part.RIGHT_ARM);
        pose(model.leftArm, Part.LEFT_ARM);
        pose(model.rightLeg, Part.RIGHT_LEG);
        pose(model.leftLeg, Part.LEFT_LEG);
        model.hat.copyFrom(model.head);
        model.jacket.copyFrom(model.body);
        model.rightSleeve.copyFrom(model.rightArm);
        model.leftSleeve.copyFrom(model.leftArm);
        model.rightPants.copyFrom(model.rightLeg);
        model.leftPants.copyFrom(model.leftLeg);
    }

    private void pose(ModelPart part, Part from) {
        Vector3f angle = angles.get(from);
        part.setPos(-from.pivot.x, 24 - from.pivot.y, 0);
        part.setRotation(-angle.x * Mth.DEG_TO_RAD, -angle.y * Mth.DEG_TO_RAD, angle.z * Mth.DEG_TO_RAD);
    }
}
