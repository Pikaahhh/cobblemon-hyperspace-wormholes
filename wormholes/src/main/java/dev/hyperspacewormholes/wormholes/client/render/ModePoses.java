package dev.hyperspacewormholes.wormholes.client.render;

import com.cobblemon.mod.common.client.render.models.blockbench.PosableModel;
import com.cobblemon.mod.common.client.render.models.blockbench.PosableState;
import com.cobblemon.mod.common.client.render.models.blockbench.pose.ModelPartTransformation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * The held poses of the Pokemon on the mode screen (ModeStage) and the size each is drawn at. While one is held,
 * PosableModelModePoseMixin calls apply: every part goes back to its rest rotation, then each bone is turned by its
 * BENDS (degrees, as in Cobblemon's .animation.json files) and WIGGLES (small loops for breathing and wing beats).
 * Each held pose is measured so ModeStage can fit the whole Pokemon on screen. Latios, Latias and Ultra Necrozma (Light
 * That Burns the Sky at NECROZMA_MOMENT) face the bolt.
 */
public final class ModePoses {
    private record Bend(String bone, float x, float y, float z) {}

    private record Wiggle(String bone, int axis, float degrees, int cycles, float phase) {}

    /** A pose for the models that have the bone marker (any model when it is null). */
    private record Held(@Nullable String marker, Bend[] bends, Wiggle[] wiggles) {}

    private static final int X = 0, Y = 1, Z = 2;
    private static final Map<PosableState, float[]> BOUNDS = new WeakHashMap<>();
    private static final Quaternionf VIEW = new Quaternionf();
    private static @Nullable PosableState holding;
    private static Held @Nullable [] held;
    private static float time;

    private ModePoses() {}

    private static Bend bend(String bone, float x, float y, float z) {
        return new Bend(bone, x, y, z);
    }

    private static Wiggle wiggle(String bone, int axis, float degrees, int cycles, float phase) {
        return new Wiggle(bone, axis, degrees, cycles, phase);
    }

    private static final Bend[] LATIOS = {
            bend("body", -15.0f, 0.0f, 8.0f), bend("arm_left_2", 0.0f, -92.5f, 0.0f),
            bend("arm_left_3", 0.0f, 92.5f, 0.0f), bend("arm_right_2", 0.0f, 92.5f, 0.0f),
            bend("arm_right_3", 0.0f, -92.5f, 0.0f), bend("wing_left", 0.0f, 0.0f, 55.0f),
            bend("wing_right", 0.0f, 0.0f, -55.0f), bend("tail_left", 0.0f, 25.0f, 0.0f),
            bend("tail_right", 0.0f, -25.0f, 0.0f), bend("neck", -5.0f, 0.0f, 0.0f), bend("head", 5.0f, 0.0f, 0.0f),
            bend("ear_left", -15.0f, 0.0f, 2.0f), bend("ear_right", -15.0f, 0.0f, -2.0f),
    };
    private static final Bend[] LATIAS = {
            bend("body", -28.0f, 0.0f, -12.0f), bend("arm_left_1", -7.5f, 20.0f, -5.0f),
            bend("arm_left_2", 6.0f, -35.0f, 0.0f), bend("arm_left_3", 47.5f, 15.0f, -45.0f),
            bend("arm_right_1", -7.5f, -20.0f, 5.0f), bend("arm_right_2", 6.0f, 35.0f, 0.0f),
            bend("arm_right_3", 47.5f, -15.0f, 45.0f), bend("wing_left", 0.0f, 0.0f, 50.0f),
            bend("wing_right", 0.0f, 0.0f, -50.0f), bend("tail_left", -5.0f, -40.0f, 0.0f),
            bend("tail_right", -5.0f, 40.0f, 0.0f), bend("neck", 10.0f, 0.0f, 0.0f), bend("head", 5.0f, 0.0f, 0.0f),
            bend("ear_left", -25.0f, 7.0f, 13.0f), bend("ear_right", -25.0f, -7.0f, -13.0f),
    };
    private static final Bend[] LATIOS_COBBLEMON = {
            bend("body", -25.0f, 0.0f, 8.0f), bend("chest", 2.5f, 0.0f, 0.0f), bend("arm_left", 29.0f, -7.4f, 13.0f),
            bend("arm_left2", 0.0f, -10.0f, -25.0f), bend("arm_right", 29.0f, 7.4f, -13.0f),
            bend("arm_right2", 0.0f, 10.0f, 25.0f), bend("neck", 5.0f, 0.0f, 0.0f), bend("head", 5.0f, 0.0f, 0.0f),
            bend("wing_left", 0.0f, 0.0f, -15.0f), bend("wing_right", 0.0f, 0.0f, 15.0f),
    };
    private static final Bend[] LATIAS_COBBLEMON = {
            bend("body", -32.0f, 0.0f, -8.0f), bend("chest", 2.5f, 0.0f, 0.0f), bend("arm_left", 10.0f, -20.0f, 30.0f),
            bend("arm_left2", 0.0f, -10.0f, -25.0f), bend("arm_right", 10.0f, 20.0f, -30.0f),
            bend("arm_right2", 0.0f, 10.0f, 25.0f), bend("neck", 10.0f, 0.0f, 0.0f), bend("head", 10.0f, 0.0f, 0.0f),
            bend("wing_base_left", 0.0f, 0.0f, -10.0f), bend("wing_base_right", 0.0f, 0.0f, 10.0f),
    };
    private static final Bend[] ULTRA_NECROZMA = {
            bend("body", -8.9f, 36.4f, 10.7f), bend("torso", -0.4f, 2.0f, 1.8f),
            bend("torso_upper", -1.2f, -10.5f, -0.9f), bend("neck", -22.5f, 10.8f, -15.2f),
            bend("head", -48.1f, 7.2f, 25.5f), bend("jaw", 57.6f, -25.7f, -39.0f), bend("bone113", 36.5f, -8.5f, -8.1f),
            bend("bone118", 36.4f, 28.9f, -9.7f), bend("bone122", -73.1f, -7.7f, 42.7f),
            bend("claw", 0.0f, -2.9f, 0.0f), bend("claw2", 0.0f, -3.8f, -0.1f), bend("claw3", 0.2f, -4.3f, 0.1f),
            bend("bone185", 21.4f, 3.9f, -10.0f), bend("bone186", -0.7f, -5.3f, 9.1f),
            bend("bone187", -43.2f, -10.3f, -14.2f), bend("claw4", -0.1f, 15.7f, 0.1f),
            bend("claw5", -0.1f, 14.9f, 0.4f), bend("claw6", 0.6f, 16.4f, -0.2f), bend("leg_left", 9.2f, -14.6f, -10.5f),
            bend("bone195", -19.2f, 9.0f, 1.2f), bend("leg_right", 9.5f, 8.8f, 0.2f),
            bend("bone194", -27.4f, -4.8f, 0.4f), bend("wing_lower_left", -18.4f, 4.8f, 4.7f),
            bend("wing_lower_left2", 3.9f, -4.6f, -14.3f), bend("wing_arm_lower_left", -7.8f, -7.3f, -0.1f),
            bend("wing_lower_left3", -10.7f, -12.5f, -8.3f), bend("wing_lower_right", -16.4f, -22.7f, -17.0f),
            bend("wing_lower_right2", 0.7f, 1.4f, 14.2f), bend("wing_arm_lower_right", -6.5f, 7.3f, 2.9f),
            bend("wing_lower_right3", -9.2f, 10.0f, 11.3f), bend("bone14", -25.7f, 15.0f, -1.5f),
            bend("bone15", 9.9f, 1.1f, 9.6f), bend("bone16", 7.4f, -2.1f, 11.8f), bend("bone17", 9.2f, -4.7f, 13.7f),
            bend("bone18", 14.3f, 4.3f, 8.2f), bend("bone19", 14.4f, 0.1f, -1.9f), bend("bone2", 10.5f, 0.0f, 0.0f),
            bend("bone4", -24.7f, 0.0f, 0.0f), bend("bone9", -8.2f, 0.0f, 0.0f), bend("bone119", 0.0f, 0.0f, 2.9f),
            bend("bone120", 0.0f, 0.0f, 12.9f), bend("bone121", 0.0f, -2.7f, 0.0f), bend("bone123", 0.0f, -2.7f, 0.0f),
            bend("bone124", 0.0f, -2.7f, 0.0f), bend("bone188", 0.0f, 2.7f, 0.0f), bend("bone189", 0.0f, 2.7f, 0.0f),
            bend("bone190", 0.0f, 2.7f, 0.0f), bend("bone191", 0.0f, 0.0f, -2.9f), bend("bone192", 0.0f, 0.0f, -12.9f),
            bend("bone155", 3.0f, 0.0f, 0.0f), bend("bone156", -2.2f, 0.0f, 0.0f),
            bend("wing_membrane_hidden_left", 0.0f, 0.0f, 60.0f), bend("wing_membrane_hidden_right", 0.0f, 0.0f, -62.5f),
    };
    /** The moment of Light That Burns the Sky that ULTRA_NECROZMA is (seconds, and ticks of BurnsSkyTimeline). */
    public static final float NECROZMA_MOMENT = 12f;

    private static final Wiggle[] LATIOS_MOTION = {
            wiggle("body", Z, 3, 1, 0), wiggle("body", X, 1.5f, 2, 0.5f), wiggle("wing_left", Z, 4, 2, 0),
            wiggle("wing_right", Z, -4, 2, 0), wiggle("tail_left", Y, 4, 2, 0.8f), wiggle("tail_right", Y, -4, 2, 0.8f),
            wiggle("head", X, 2, 1, 1.2f),
    };
    private static final Wiggle[] LATIAS_MOTION = {
            wiggle("body", Z, -3, 1, 1.4f), wiggle("body", X, 1.5f, 2, 1.9f), wiggle("wing_left", Z, 4, 2, 1.4f),
            wiggle("wing_right", Z, -4, 2, 1.4f), wiggle("tail_left", Y, 4, 2, 2.2f), wiggle("tail_right", Y, -4, 2, 2.2f),
            wiggle("arm_left_2", Y, 4, 1, 0.6f), wiggle("arm_right_2", Y, -4, 1, 0.6f), wiggle("head", X, 2, 1, 2.6f),
            wiggle("wing_base_left", Z, -4, 2, 1.4f), wiggle("wing_base_right", Z, 4, 2, 1.4f),
    };
    private static final Wiggle[] ULTRA_NECROZMA_MOTION = {
            wiggle("wing_lower_left", Y, -5, 2, 0), wiggle("wing_lower_right", Y, 5, 2, 0), wiggle("bone113", Y, -4, 2, 0.4f),
            wiggle("bone185", Y, 4, 2, 0.4f), wiggle("torso", X, 1.5f, 2, 0.5f), wiggle("head", X, 2, 1, 0),
            wiggle("jaw", X, 4, 2, 1.2f), wiggle("bone14", Y, 3, 1, 0.9f),
    };
    /** Each species' poses, the first whose marker bone the model has. Latios and Latias cover Mega Showdown's models too. */
    private static final Map<String, Held[]> SPECIES = Map.of(
            "latios", new Held[] {new Held("arm_left_2", LATIOS, LATIOS_MOTION), new Held(null, LATIOS_COBBLEMON, LATIOS_MOTION)},
            "latias", new Held[] {new Held("arm_left_2", LATIAS, LATIAS_MOTION), new Held(null, LATIAS_COBBLEMON, LATIAS_MOTION)},
            "necrozma", new Held[] {new Held(null, ULTRA_NECROZMA, ULTRA_NECROZMA_MOTION)});

    /** Holds the next drawings of state in the species' pose, t seconds into the loop, seen through view. */
    public static void hold(PosableState state, String species, float t, Quaternionf view) {
        holding = state;
        held = SPECIES.get(species);
        VIEW.set(view);
        time = t;
    }

    public static void release() {
        holding = null;
        held = null;
    }

    /**
     * The measured box of state's Pokemon, {left, top, right, bottom, profile scale, head x, head y, jaw x, jaw y, facing x,
     * facing y, up x, up y}, in drawProfilePokemon's units (NaN for a missing head or jaw bone), or null until it has been
     * drawn once.
     */
    public static float @Nullable [] bounds(PosableState state) {
        return BOUNDS.get(state);
    }

    public static void apply(PosableModel model, PosableState state) {
        if (state != holding) return;
        Map<String, ModelPart> parts = model.getRelevantPartsByName();
        Held pose = null;
        if (held != null) {
            for (Held option : held) {
                if (option.marker() == null || parts.containsKey(option.marker())) {
                    pose = option;
                    break;
                }
            }
        }
        if (pose != null) {
            for (ModelPartTransformation rest : model.getDefaultPositions()) {
                ModelPart part = rest.getModelPart();
                float[] rotation = rest.getRotation();
                part.xRot = rotation[0];
                part.yRot = rotation[1];
                part.zRot = rotation[2];
            }
            for (Bend bend : pose.bends()) {
                ModelPart part = parts.get(bend.bone());
                if (part == null) continue;
                part.xRot += bend.x() * Mth.DEG_TO_RAD;
                part.yRot += bend.y() * Mth.DEG_TO_RAD;
                part.zRot += bend.z() * Mth.DEG_TO_RAD;
            }
        }
        measure(model, state);
        if (pose == null) return;
        for (Wiggle wiggle : pose.wiggles()) {
            ModelPart part = parts.get(wiggle.bone());
            if (part == null) continue;
            float turn = wiggle.degrees() * Mth.DEG_TO_RAD
                    * Mth.sin(time * Mth.TWO_PI * wiggle.cycles() / ModeStage.LOOP + wiggle.phase());
            switch (wiggle.axis()) {
                case X -> part.xRot += turn;
                case Y -> part.yRot += turn;
                default -> part.zRot += turn;
            }
        }
    }

    /** Places the model as drawProfilePokemon does for ProfileTransformType.SUMMARY (after its scale(20)) and boxes it. */
    private static void measure(PosableModel model, PosableState state) {
        if (!((Object) model.getRootPart() instanceof ModelPart root)) return;
        Float summaryScale = model.getProfileSummaryScale();
        float scale = summaryScale != null ? summaryScale : model.getProfileScale();
        Vec3 shift = model.getProfileSummaryTranslation();
        if (shift == null) shift = model.getProfileTranslation();
        PoseStack stack = new PoseStack();
        stack.translate(shift.x, shift.y + 1.5 * scale, shift.z - 4);
        stack.scale(scale, scale, 1 / scale);
        stack.mulPose(VIEW);
        float[] box = {Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE, scale, Float.NaN, Float.NaN,
                Float.NaN, Float.NaN, 0, 0, 0, -1};
        Map<String, ModelPart> parts = model.getRelevantPartsByName();
        walk(root, stack, box, new Vector3f(), parts.get("head"), parts.get("jaw"));
        Vector3f facing = VIEW.transform(new Vector3f(0, 0, -1)), up = VIEW.transform(new Vector3f(0, -1, 0));
        box[9] = facing.x;
        box[10] = facing.y;
        box[11] = up.x;
        box[12] = up.y;
        if (box[0] < box[2] && box[1] < box[3]) BOUNDS.put(state, box);
    }

    /** Every cube counts, visible or not, so the box is never smaller than what is drawn. */
    private static void walk(ModelPart part, PoseStack stack, float[] box, Vector3f corner, @Nullable ModelPart head,
                             @Nullable ModelPart jaw) {
        stack.pushPose();
        part.translateAndRotate(stack);
        {
            Matrix4f matrix = stack.last().pose();
            if (part == head) {
                box[5] = matrix.m30();
                box[6] = matrix.m31();
            }
            if (part == jaw) {
                box[7] = matrix.m30();
                box[8] = matrix.m31();
            }
            for (ModelPart.Cube cube : part.cubes) {
                for (int i = 0; i < 8; i++) {
                    matrix.transformPosition((i & 1) == 0 ? cube.minX / 16 : cube.maxX / 16,
                            (i & 2) == 0 ? cube.minY / 16 : cube.maxY / 16, (i & 4) == 0 ? cube.minZ / 16 : cube.maxZ / 16, corner);
                    box[0] = Math.min(box[0], corner.x);
                    box[1] = Math.min(box[1], corner.y);
                    box[2] = Math.max(box[2], corner.x);
                    box[3] = Math.max(box[3], corner.y);
                }
            }
        }
        for (ModelPart child : part.children.values()) walk(child, stack, box, corner, head, jaw);
        stack.popPose();
    }
}
