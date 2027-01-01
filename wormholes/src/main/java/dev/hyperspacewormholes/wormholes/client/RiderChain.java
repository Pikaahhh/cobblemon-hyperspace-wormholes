package dev.hyperspacewormholes.wormholes.client;

import dev.hyperspacewormholes.wormholes.client.RiderBody.Part;
import java.util.*;
import java.util.function.Function;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector2f;
import org.joml.Vector3f;

// Who holds onto what on each Pokemon. The angles are how far back they swing, then how far to the side
final class RiderChain {
    private static final float PIXEL = RiderBody.PIXEL;
    private static final float REACH = 18.5f, LOW_REACH = 19.5f;
    private static final float SHOULDER_HEIGHT = 10;
    private static final float ARM_LENGTH = 9, STRETCHED_ARM_SQUARED = 85;
    private static final float LEG_LENGTH = 12;
    private static final float SITTING_HIP_HEIGHT = 2.2f;
    private static final float HIGHEST_STANDING_REACH = 33;
    private static final float FOOT_THICKNESS = 2.7f;
    private static final float LEAST_LEG_BEND = 66, MOST_LEG_BEND = 86;
    private static final Part[] LEGS = {Part.RIGHT_LEG, Part.LEFT_LEG};

    private final List<RiderBody> riders = new ArrayList<>();
    private final Function<String, Matrix4f> bones;
    private final RiderSwing swing;
    private final int count;
    private final float seconds;
    private final float floor;
    private float swayBack, swaySide;

    private RiderChain(Function<String, Matrix4f> bones, RiderSwing swing, int count, float seconds, float floor) {
        this.bones = bones;
        this.swing = swing;
        this.count = count;
        this.seconds = seconds;
        this.floor = floor;
    }

    // A null rider sits like Cobblemon wants them to
    static List<RiderBody> create(ChainedMount mount, Function<String, Matrix4f> bones, RiderSwing swing, int count, float seconds,
                                  float floor) {
        // Passengers are still riding for a moment after their seats get emptied
        if (count == 0) return List.of();
        RiderChain chain = new RiderChain(bones, swing, count, seconds, floor);
        switch (mount) {
            case LUNALA -> chain.addLunalaRiders();
            case DAWN_WINGS -> chain.addDawnWingsRiders();
            case NECROZMA -> chain.addNecrozmaRiders();
            case ULTRA_NECROZMA -> chain.addUltraNecrozmaRiders();
        }
        return chain.riders;
    }

    private void addLunalaRiders() {
        RiderBody driver = createHanging(mixStillAndMoving(4, 50), 0);
        startSwaying(driver, 0.15f, 0.2f);
        hang(driver, getSpot("head", -0.025f, -16.024f, 11.634f), mixStillAndMoving(3, 82), 0, SHOULDER_HEIGHT);
        reachBothArms(driver, getSpot("head", -2.292f, -17.113f, 2.365f), getSpot("head", 2.242f, -17.113f, 2.365f));
        riders.add(driver);
        if (hasMore()) holdAnkles(createHanging(18, 0), mixStillAndMoving(1, 78), 0, -11, LOW_REACH);
        if (hasMore()) holdAnkles(createHanging(14, 18), mixStillAndMoving(0, 84), mixStillAndMoving(0, 5), -11, LOW_REACH);
        if (hasMore()) holdAnkles(createHanging(16, -14), mixStillAndMoving(0, 86), mixStillAndMoving(0, -5), -11.5f, REACH);
    }

    private void addDawnWingsRiders() {
        float moving = getMoving();
        RiderBody driver = createHanging(mixStillAndMoving(4, 50), 0);
        driver.setLegs(0, 0, mixStillAndMoving(12, 1));
        startSwaying(driver, 0.15f * moving, 0.2f * moving);
        Vector3f shoulders = getSpot("head", -0.025f, mixStillAndMoving(-16.458f, -20.785f), mixStillAndMoving(12.518f, 12.704f));
        Vector3f toCrystal = getSpot("bone197", 7.59f, -30.224f, 3.202f).sub(shoulders);
        float back = (float) Mth.atan2(toCrystal.z, -toCrystal.y) * Mth.RAD_TO_DEG;
        float side = (float) Mth.atan2(toCrystal.x, Math.hypot(toCrystal.y, toCrystal.z)) * Mth.RAD_TO_DEG;
        hang(driver, shoulders, Mth.lerp(moving, back, 103), Mth.lerp(moving, side, 0), SHOULDER_HEIGHT);
        reachBothArms(driver, getSpot("head", -2.745f, -17.923f, 1.413f), getSpot("head", 2.695f, -17.923f, 1.413f));
        riders.add(driver);

        if (hasMore()) hangOffCrystal(driver);
        if (hasMore()) holdAnkles(createHanging(14, 18), mixStillAndMoving(0, 80), mixStillAndMoving(0, 5), -11, LOW_REACH);
        if (hasMore()) holdAnkles(createHanging(16, -14), mixStillAndMoving(0, 84), mixStillAndMoving(0, -5), -11, REACH);
    }

    // The driver's ankles are too far forward to grab while they're standing up there
    private void hangOffCrystal(RiderBody driver) {
        float moving = getMoving();
        RiderBody rider = createHanging(mixStillAndMoving(4, 45), 0);
        startSwaying(rider, 0.3f, 0.4f);
        Vector3f rightAnkle = driver.getAnkle(Part.RIGHT_LEG);
        Vector3f leftAnkle = driver.getAnkle(Part.LEFT_LEG);
        Vector3f behindAnkles = new Vector3f(rightAnkle).lerp(leftAnkle, 0.5f)
                .add(RiderBody.turn(-88, 0, 0).transformPosition(new Vector3f(0, -ARM_LENGTH * PIXEL, 0)));
        Vector3f shoulders = getSpot("bone197", 11.873f, -28.167f, 21.189f).lerp(behindAnkles, moving);
        hang(rider, shoulders, mixStillAndMoving(0, 88), 0, SHOULDER_HEIGHT);
        rider.liftArm(Part.RIGHT_ARM, getSpot("bone197", 2.301f, -32.645f, 16.739f).lerp(rightAnkle, moving));
        rider.liftArm(Part.LEFT_ARM, getSpot("bone197", 6.81f, -37.153f, 16.181f).lerp(leftAnkle, moving));
        riders.add(rider);
    }

    private void addNecrozmaRiders() {
        RiderBody driver = new RiderBody().setArms(-8, 0, 16).set(Part.RIGHT_LEG, 88, -9, 0).set(Part.LEFT_LEG, 86, 9, 0)
                .set(Part.HEAD, -4, 0, 0);
        moveHead(driver);
        Vector3f palms = getSpot("bone52", 22.137f, 6.008f, 7.926f).lerp(getSpot("bone100", -20.989f, 5.871f, 7.772f), 0.5f);
        driver.hips.translation(palms).translate(0, 2.8f * PIXEL, 0).mul(RiderBody.turn(-6, 0, 0));
        riders.add(driver);
        if (hasMore()) hugLeg(getSpot("bone121", 2.28f, 9.347f, 0.129f), mixStillAndMoving(0, -5));
        if (hasMore()) hugLeg(getSpot("bone139", -1.926f, 8.761f, -0.067f), mixStillAndMoving(0, 5));
        if (hasMore()) holdAnkleEach(riders.get(1), riders.get(2));
    }

    private void hugLeg(Vector3f leg, float side) {
        float armLift = mixStillAndMoving(104, 150);
        RiderBody rider = new RiderBody().setArms(armLift, 0, mixStillAndMoving(12, 14)).setLegs(0, 0, 1).set(Part.HEAD, 10, 0, 0);
        startSwaying(rider, 0.5f, 0.5f);
        hang(rider, leg, mixStillAndMoving(0, 74), side, SHOULDER_HEIGHT - ARM_LENGTH * cos(armLift));
        rider.hips.translate(0, 0, (ARM_LENGTH * Mth.sin(armLift * Mth.DEG_TO_RAD) + 1.5f) * PIXEL);
        riders.add(rider);
    }

    private void holdAnkleEach(RiderBody first, RiderBody second) {
        RiderBody rider = new RiderBody().setLegs(mixStillAndMoving(-30, 0), 0, mixStillAndMoving(5, 8)).set(Part.HEAD, 26, 0, 0);
        startSwaying(rider, 0.5f, 0.4f);
        Vector3f firstAnkle = first.getSpot(-1.9f, -9.5f);
        Vector3f secondAnkle = second.getSpot(1.9f, -9.5f);
        Vector3f middle = new Vector3f(firstAnkle).lerp(secondAnkle, 0.5f);
        middle.y = Math.max(middle.y, floor + 0.16f);
        hang(rider, middle, mixStillAndMoving(90, 80), 0, 17.3f);

        Matrix4f toRider = new Matrix4f(rider.hips).invert();
        float firstSide = toRider.transformPosition(new Vector3f(firstAnkle)).x;
        boolean firstIsLeft = firstSide < toRider.transformPosition(new Vector3f(secondAnkle)).x;
        reachBothArms(rider, firstIsLeft ? secondAnkle : firstAnkle, firstIsLeft ? firstAnkle : secondAnkle);
        riders.add(rider);
    }

    private void addUltraNecrozmaRiders() {
        riders.add(null);
        if (hasMore()) {
            RiderBody rider = createHanging(22, 0).setArms(164, 0, -6);
            startSwaying(rider, 1, 1);
            hang(rider, getSpot("bone19", 1.769f, 1.603f, 24.978f), mixStillAndMoving(3, 52), 0, LOW_REACH);
            rider.hips.translate(0, 0, 3 * PIXEL);
            riders.add(rider);
        }
        if (hasMore()) holdAnkles(createHanging(18, 0), mixStillAndMoving(0, 62), mixStillAndMoving(0, 4), -10, REACH);
        if (hasMore()) holdAnkles(createHanging(14, -14), mixStillAndMoving(0, 72), mixStillAndMoving(0, -4), -10, REACH);
    }

    private boolean hasMore() {
        return riders.size() < count;
    }

    private float mixStillAndMoving(float still, float moving) {
        return Mth.lerp(swing.get(riders.size()), still, moving);
    }

    private float getMoving() {
        return Mth.clamp(swing.get(riders.size()), 0, 1);
    }

    private Vector3f getSpot(String bone, float x, float y, float z) {
        return bones.apply(bone).transformPosition(new Vector3f(x, y, z).div(16));
    }

    private static float cos(float degrees) {
        return Mth.cos(degrees * Mth.DEG_TO_RAD);
    }

    private static RiderBody createHanging(float headPitch, float headYaw) {
        return new RiderBody().setArms(180, 0, 0).setLegs(0, 0, 1).set(Part.HEAD, headPitch, headYaw, 0);
    }

    private void moveHead(RiderBody rider) {
        int place = riders.size();
        float time = seconds * Mth.PI;
        rider.get(Part.HEAD).add(Mth.sin(time - place * 2) * 3, Mth.sin(time / 2 - place * 2) * 10, 0);
    }

    private void startSwaying(RiderBody rider, float backAmount, float sideAmount) {
        moveHead(rider);
        int place = riders.size();
        float moving = getMoving();
        float time = seconds * Mth.PI;
        float looseness = 0.5f + place * 0.4f;
        Vector2f trail = swing.getTrail(place);
        float movingBack = getFlutter(1.6f) * (1.5f + 1.7f * place) + trail.y;
        float movingSide = getFlutter(0.95f) * (2 + 2.4f * place) + trail.x;
        swayBack = Mth.lerp(moving, Mth.sin(time - place * 0.9f) * 0.6f * looseness, movingBack) * backAmount;
        swaySide = Mth.lerp(moving, Mth.sin(time / 2 - place * 0.8f) * looseness, movingSide) * sideAmount;
    }

    private float getFlutter(float rate) {
        int place = riders.size();
        float time = seconds * Mth.PI * rate;
        return Mth.sin(time - place * 0.9f) + 0.4f * Mth.sin(time * 1.7f - place * 1.5f);
    }

    private void hang(RiderBody rider, Vector3f grip, float back, float side, float hipsBelowGrip) {
        float angle = back + swayBack;
        // Leaning only moves them sideways while they're hanging, once they're flat they have to turn
        float flat = Mth.clamp(Mth.sin(angle * Mth.DEG_TO_RAD), 0, 1);
        rider.hips.translation(grip).mul(RiderBody.turn(0, 0, side))
                .mul(RiderBody.turn(-angle, swaySide * flat, swaySide * (1 - flat)))
                .translate(0, -hipsBelowGrip * PIXEL, 0);
    }

    private static void reachBothArms(RiderBody rider, Vector3f rightHand, Vector3f leftHand) {
        rider.reachArm(Part.RIGHT_ARM, rightHand);
        rider.reachArm(Part.LEFT_ARM, leftHand);
    }

    private void holdAnkles(RiderBody rider, float back, float side, float anklesFromHips, float reach) {
        RiderBody ahead = riders.getLast();
        boolean isLast = riders.size() == count - 1;
        Vector3f ankles = ahead.getSpot(0, anklesFromHips);
        float ankleHeight = (ankles.y - floor) / PIXEL;
        startSwaying(rider, 1, 1);
        if (back + swayBack < 80) back = dragFeet(rider, back, ankleHeight, reach, isLast);
        hang(rider, ankles, back, side, reach);
        if (isLast) standOnFloor(rider, ahead, ankles, anklesFromHips, ankleHeight);
        riders.add(rider);
    }

    private float dragFeet(RiderBody rider, float back, float ankleHeight, float reach, boolean isLast) {
        float room = ankleHeight - FOOT_THICKNESS;
        float angle = back + swayBack;
        if (getHangingLength(reach, angle, angle) <= room) return back;

        float roomForLegs = room - reach * cos(angle);
        if (isLast && roomForLegs > LEG_LENGTH * cos(LEAST_LEG_BEND)) {
            float legAngle = (float) Math.acos(Math.min(roomForLegs / LEG_LENGTH, 1)) * Mth.RAD_TO_DEG;
            bendLegs(rider, legAngle - back);
            return back;
        }
        float raised = findAngleAboveFloor(angle, room, reach, isLast);
        bendLegs(rider, getDraggedLegAngle(raised, isLast) - raised);
        return back + Math.max(raised - angle, 0);
    }

    private static float findAngleAboveFloor(float angle, float room, float reach, boolean isLast) {
        float tooLow = Math.max(angle, 0), highEnough = 88;
        for (int i = 0; i < 20; i++) {
            float middle = (tooLow + highEnough) / 2;
            if (getHangingLength(reach, middle, getDraggedLegAngle(middle, isLast)) > room) tooLow = middle;
            else highEnough = middle;
        }
        return highEnough;
    }

    private static float getHangingLength(float reach, float bodyAngle, float legAngle) {
        return reach * cos(bodyAngle) + LEG_LENGTH * cos(legAngle);
    }

    private static float getDraggedLegAngle(float bodyAngle, boolean isLast) {
        return isLast ? Math.min(MOST_LEG_BEND, LEAST_LEG_BEND + bodyAngle * 0.25f) : bodyAngle;
    }

    private static void bendLegs(RiderBody rider, float degrees) {
        for (Part leg : LEGS) rider.get(leg).x -= Math.max(degrees, 0);
    }

    // Stands there holding on while it's still, then sinks down to sitting as the ankles get lower
    private void standOnFloor(RiderBody rider, RiderBody ahead, Vector3f ankles, float anklesFromHips, float ankleHeight) {
        float still = 1 - SmoothCurve.ease(swing.get(riders.size()) / 0.35f);
        float amount = still * (1 - SmoothCurve.ease((ankleHeight - HIGHEST_STANDING_REACH) / 5));
        if (amount <= 0) return;

        float hipHeight = Mth.clamp(ankleHeight - 4, SITTING_HIP_HEIGHT, LEG_LENGTH);
        float shouldersAboveHands = hipHeight + SHOULDER_HEIGHT - ankleHeight;
        float legBend = getFloorLegBend(hipHeight);
        float sitting = Mth.sin(legBend);
        Matrix4f standing = new Matrix4f()
                .translation(ankles.x, floor + hipHeight * PIXEL, ankles.z + getDistanceBehind(shouldersAboveHands) * PIXEL)
                .mul(RiderBody.turn((sitting > 0.5f ? -4 : 0) + swayBack * 0.3f, 0, swaySide * 0.3f));
        blend(rider.hips, standing, amount);
        rider.get(Part.RIGHT_LEG).lerp(new Vector3f(legBend * Mth.RAD_TO_DEG, -36 * sitting, 0), amount);
        rider.get(Part.LEFT_LEG).lerp(new Vector3f(legBend * Mth.RAD_TO_DEG, 36 * sitting, 0), amount);
        touchFloor(rider, amount);

        Vector3f head = rider.get(Part.HEAD);
        head.lerp(new Vector3f(Mth.clamp(-shouldersAboveHands * 2.2f, -14, 24), head.y * 0.5f, 0), amount);
        rider.liftArm(Part.RIGHT_ARM, ahead.getSpot(2.6f, anklesFromHips));
        rider.liftArm(Part.LEFT_ARM, ahead.getSpot(-2.6f, anklesFromHips));
    }

    private static float getFloorLegBend(float hipHeight) {
        float standing = (hipHeight - SITTING_HIP_HEIGHT) / (LEG_LENGTH - SITTING_HIP_HEIGHT);
        return (float) Math.acos(Math.min(standing * 0.9f + 0.1f, 1));
    }

    private static float getDistanceBehind(float shouldersAboveHands) {
        return Math.max(6.5f, Mth.sqrt(Math.max(STRETCHED_ARM_SQUARED - shouldersAboveHands * shouldersAboveHands, 0)));
    }

    private void touchFloor(RiderBody rider, float standing) {
        float up = floor + 0.01f - rider.getLowestPoint();
        if (up < 0) up *= SmoothCurve.ease((standing - 0.6f) / 0.4f);
        rider.hips.translateLocal(0, up, 0);
    }

    private static void blend(Matrix4f from, Matrix4f to, float amount) {
        Vector3f pos = from.getTranslation(new Vector3f()).lerp(to.getTranslation(new Vector3f()), amount);
        Quaternionf rotation = from.getNormalizedRotation(new Quaternionf()).slerp(to.getNormalizedRotation(new Quaternionf()), amount);
        from.translationRotate(pos, rotation);
    }
}
