package dev.hyperspacewormholes.wormholes.client.render;

import com.cobblemon.mod.common.client.render.models.blockbench.*;
import com.cobblemon.mod.common.client.render.models.blockbench.pose.ModelPartTransformation;
import java.util.*;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;

// Bends are degrees on top of how the model rests, and wiggles go there and back that many times every loop
public final class ModePoses {
    private record Bend(String bone, float x, float y, float z) {}
    private record Wiggle(String bone, float x, float y, float z, int cycles, float phase) {}
    private record Pose(Bend[] bends, Wiggle[] wiggles) {}

    private static final Bend[] LATIOS = {
            bend("body", -15, 0, 8),
            bend("arm_left_2", 0, -92.5f, 0),
            bend("arm_left_3", 0, 92.5f, 0),
            bend("arm_right_2", 0, 92.5f, 0),
            bend("arm_right_3", 0, -92.5f, 0),
            bend("wing_left", 0, 0, 55),
            bend("wing_right", 0, 0, -55),
            bend("tail_left", 0, 25, 0),
            bend("tail_right", 0, -25, 0),
            bend("neck", -5, 0, 0),
            bend("head", 5, 0, 0),
            bend("ear_left", -15, 0, 2),
            bend("ear_right", -15, 0, -2)};
    private static final Bend[] LATIAS = {
            bend("body", -28, 0, -12),
            bend("arm_left_1", -7.5f, 20, -5),
            bend("arm_left_2", 6, -35, 0),
            bend("arm_left_3", 47.5f, 15, -45),
            bend("arm_right_1", -7.5f, -20, 5),
            bend("arm_right_2", 6, 35, 0),
            bend("arm_right_3", 47.5f, -15, 45),
            bend("wing_left", 0, 0, 50),
            bend("wing_right", 0, 0, -50),
            bend("tail_left", -5, -40, 0),
            bend("tail_right", -5, 40, 0),
            bend("neck", 10, 0, 0),
            bend("head", 5, 0, 0),
            bend("ear_left", -25, 7, 13),
            bend("ear_right", -25, -7, -13)};
    private static final Bend[] LATIOS_COBBLEMON = {
            bend("body", -25, 0, 8),
            bend("chest", 2.5f, 0, 0),
            bend("arm_left", 29, -7.4f, 13),
            bend("arm_left2", 0, -10, -25),
            bend("arm_right", 29, 7.4f, -13),
            bend("arm_right2", 0, 10, 25),
            bend("neck", 5, 0, 0),
            bend("head", 5, 0, 0),
            bend("wing_left", 0, 0, -15),
            bend("wing_right", 0, 0, 15)};
    private static final Bend[] LATIAS_COBBLEMON = {
            bend("body", -32, 0, -8),
            bend("chest", 2.5f, 0, 0),
            bend("arm_left", 10, -20, 30),
            bend("arm_left2", 0, -10, -25),
            bend("arm_right", 10, 20, -30),
            bend("arm_right2", 0, 10, 25),
            bend("neck", 10, 0, 0),
            bend("head", 10, 0, 0),
            bend("wing_base_left", 0, 0, -10),
            bend("wing_base_right", 0, 0, 10)};
    private static final Bend[] ULTRA_NECROZMA = {
            bend("body", -8.9f, 36.4f, 10.7f),
            bend("torso", -0.4f, 2, 1.8f),
            bend("torso_upper", -1.2f, -10.5f, -0.9f),
            bend("neck", -22.5f, 10.8f, -15.2f),
            bend("head", -48.1f, 7.2f, 25.5f),
            bend("jaw", 57.6f, -25.7f, -39),
            bend("bone113", 36.5f, -8.5f, -8.1f),
            bend("bone118", 36.4f, 28.9f, -9.7f),
            bend("bone122", -73.1f, -7.7f, 42.7f),
            bend("claw", 0, -2.9f, 0),
            bend("claw2", 0, -3.8f, -0.1f),
            bend("claw3", 0.2f, -4.3f, 0.1f),
            bend("bone185", 21.4f, 3.9f, -10),
            bend("bone186", -0.7f, -5.3f, 9.1f),
            bend("bone187", -43.2f, -10.3f, -14.2f),
            bend("claw4", -0.1f, 15.7f, 0.1f),
            bend("claw5", -0.1f, 14.9f, 0.4f),
            bend("claw6", 0.6f, 16.4f, -0.2f),
            bend("leg_left", 9.2f, -14.6f, -10.5f),
            bend("bone195", -19.2f, 9, 1.2f),
            bend("leg_right", 9.5f, 8.8f, 0.2f),
            bend("bone194", -27.4f, -4.8f, 0.4f),
            bend("wing_lower_left", -18.4f, 4.8f, 4.7f),
            bend("wing_lower_left2", 3.9f, -4.6f, -14.3f),
            bend("wing_arm_lower_left", -7.8f, -7.3f, -0.1f),
            bend("wing_lower_left3", -10.7f, -12.5f, -8.3f),
            bend("wing_lower_right", -16.4f, -22.7f, -17),
            bend("wing_lower_right2", 0.7f, 1.4f, 14.2f),
            bend("wing_arm_lower_right", -6.5f, 7.3f, 2.9f),
            bend("wing_lower_right3", -9.2f, 10, 11.3f),
            bend("bone14", -25.7f, 15, -1.5f),
            bend("bone15", 9.9f, 1.1f, 9.6f),
            bend("bone16", 7.4f, -2.1f, 11.8f),
            bend("bone17", 9.2f, -4.7f, 13.7f),
            bend("bone18", 14.3f, 4.3f, 8.2f),
            bend("bone19", 14.4f, 0.1f, -1.9f),
            bend("bone2", 10.5f, 0, 0),
            bend("bone4", -24.7f, 0, 0),
            bend("bone9", -8.2f, 0, 0),
            bend("bone119", 0, 0, 2.9f),
            bend("bone120", 0, 0, 12.9f),
            bend("bone121", 0, -2.7f, 0),
            bend("bone123", 0, -2.7f, 0),
            bend("bone124", 0, -2.7f, 0),
            bend("bone188", 0, 2.7f, 0),
            bend("bone189", 0, 2.7f, 0),
            bend("bone190", 0, 2.7f, 0),
            bend("bone191", 0, 0, -2.9f),
            bend("bone192", 0, 0, -12.9f),
            bend("bone155", 3, 0, 0),
            bend("bone156", -2.2f, 0, 0),
            bend("wing_membrane_hidden_left", 0, 0, 60),
            bend("wing_membrane_hidden_right", 0, 0, -62.5f)};

    private static final Wiggle[] LATIOS_MOTION = {
            wiggle("body", 0, 0, 3, 1, 0),
            wiggle("body", 1.5f, 0, 0, 2, 0.5f),
            wiggle("wing_left", 0, 0, 4, 2, 0),
            wiggle("wing_right", 0, 0, -4, 2, 0),
            wiggle("tail_left", 0, 4, 0, 2, 0.8f),
            wiggle("tail_right", 0, -4, 0, 2, 0.8f),
            wiggle("head", 2, 0, 0, 1, 1.2f)};
    private static final Wiggle[] LATIAS_MOTION = {
            wiggle("body", 0, 0, -3, 1, 1.4f),
            wiggle("body", 1.5f, 0, 0, 2, 1.9f),
            wiggle("wing_left", 0, 0, 4, 2, 1.4f),
            wiggle("wing_right", 0, 0, -4, 2, 1.4f),
            wiggle("tail_left", 0, 4, 0, 2, 2.2f),
            wiggle("tail_right", 0, -4, 0, 2, 2.2f),
            wiggle("arm_left_2", 0, 4, 0, 1, 0.6f),
            wiggle("arm_right_2", 0, -4, 0, 1, 0.6f),
            wiggle("head", 2, 0, 0, 1, 2.6f),
            wiggle("wing_base_left", 0, 0, -4, 2, 1.4f),
            wiggle("wing_base_right", 0, 0, 4, 2, 1.4f)};
    private static final Wiggle[] ULTRA_NECROZMA_MOTION = {
            wiggle("wing_lower_left", 0, -5, 0, 2, 0),
            wiggle("wing_lower_right", 0, 5, 0, 2, 0),
            wiggle("bone113", 0, -4, 0, 2, 0.4f),
            wiggle("bone185", 0, 4, 0, 2, 0.4f),
            wiggle("torso", 1.5f, 0, 0, 2, 0.5f),
            wiggle("head", 2, 0, 0, 1, 0),
            wiggle("jaw", 4, 0, 0, 2, 1.2f),
            wiggle("bone14", 0, 3, 0, 1, 0.9f)};

    private static final Map<PosableState, ModelBounds> BOUNDS = new WeakHashMap<>();
    private static final Quaternionf VIEW = new Quaternionf();
    private static @Nullable PosableState posedState;
    private static String species;
    private static float time;

    private static Bend bend(String bone, float x, float y, float z) {
        return new Bend(bone, x, y, z);
    }

    private static Wiggle wiggle(String bone, float x, float y, float z, int cycles, float phase) {
        return new Wiggle(bone, x, y, z, cycles, phase);
    }

    static void startPosing(PosableState state, String name, float seconds, Quaternionf rotation) {
        posedState = state;
        species = name;
        VIEW.set(rotation);
        time = seconds;
    }

    static void stopPosing() {
        posedState = null;
    }

    static @Nullable ModelBounds getBounds(PosableState state) {
        return BOUNDS.get(state);
    }

    // Cobblemon's own Latios and Latias have different bones to the ones in other packs
    private static Pose getPose(Map<String, ModelPart> parts) {
        boolean isCobblemons = !parts.containsKey("arm_left_2");
        return switch (species) {
            case "latios" -> new Pose(isCobblemons ? LATIOS_COBBLEMON : LATIOS, LATIOS_MOTION);
            case "latias" -> new Pose(isCobblemons ? LATIAS_COBBLEMON : LATIAS, LATIAS_MOTION);
            default -> new Pose(ULTRA_NECROZMA, ULTRA_NECROZMA_MOTION);
        };
    }

    public static void applyPose(PosableModel model, PosableState state) {
        if (state != posedState) return;
        Map<String, ModelPart> parts = model.getRelevantPartsByName();
        Pose pose = getPose(parts);
        for (ModelPartTransformation rest : model.getDefaultPositions()) {
            float[] rotation = rest.getRotation();
            rest.getModelPart().setRotation(rotation[0], rotation[1], rotation[2]);
        }
        for (Bend bend : pose.bends) {
            rotate(parts.get(bend.bone), bend.x, bend.y, bend.z, 1);
        }
        ModelBounds measured = ModelBounds.measure(model, VIEW);
        if (measured != null) BOUNDS.put(state, measured);
        for (Wiggle wiggle : pose.wiggles) {
            float share = ModeStage.getWave(time, wiggle.cycles, wiggle.phase);
            rotate(parts.get(wiggle.bone), wiggle.x, wiggle.y, wiggle.z, share);
        }
    }

    private static void rotate(@Nullable ModelPart part, float x, float y, float z, float share) {
        if (part == null) return;
        part.xRot += x * Mth.DEG_TO_RAD * share;
        part.yRot += y * Mth.DEG_TO_RAD * share;
        part.zRot += z * Mth.DEG_TO_RAD * share;
    }
}
