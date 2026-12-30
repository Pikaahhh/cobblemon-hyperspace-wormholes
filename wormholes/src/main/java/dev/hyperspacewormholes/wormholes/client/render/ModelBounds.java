package dev.hyperspacewormholes.wormholes.client.render;

import com.cobblemon.mod.common.client.render.models.blockbench.PosableModel;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.Map;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

final class ModelBounds {
    final float scale;
    float left = Float.MAX_VALUE;
    float top = Float.MAX_VALUE;
    float right = -Float.MAX_VALUE;
    float bottom = -Float.MAX_VALUE;
    // headX and jawX stay NaN for models that don't have the bone
    float headX = Float.NaN;
    float headY;
    float jawX = Float.NaN;
    float jawY;
    final Vector3f facing;
    final Vector3f up;
    private final Vector3f corner = new Vector3f();
    private final @Nullable ModelPart head;
    private final @Nullable ModelPart jaw;

    private ModelBounds(PosableModel model, Quaternionf view) {
        Map<String, ModelPart> parts = model.getRelevantPartsByName();
        head = parts.get("head");
        jaw = parts.get("jaw");
        Float summaryScale = model.getProfileSummaryScale();
        if (summaryScale != null) scale = summaryScale;
        else scale = model.getProfileScale();
        facing = view.transform(new Vector3f(0, 0, -1));
        up = view.transform(new Vector3f(0, -1, 0));
    }

    static @Nullable ModelBounds measure(PosableModel model, Quaternionf view) {
        if (!((Object) model.getRootPart() instanceof ModelPart root)) return null;
        ModelBounds bounds = new ModelBounds(model, view);
        Vec3 shift = model.getProfileSummaryTranslation();
        if (shift == null) shift = model.getProfileTranslation();

        // Where Cobblemon's drawProfilePokemon would put it
        PoseStack stack = new PoseStack();
        stack.translate(shift.x, shift.y + 1.5 * bounds.scale, shift.z - 4);
        stack.scale(bounds.scale, bounds.scale, 1 / bounds.scale);
        stack.mulPose(view);
        bounds.addPart(root, stack);
        if (bounds.left < bounds.right && bounds.top < bounds.bottom) return bounds;
        return null;
    }

    private void addPart(ModelPart part, PoseStack stack) {
        stack.pushPose();
        part.translateAndRotate(stack);
        Matrix4f matrix = stack.last().pose();
        if (part == head) {
            headX = matrix.m30();
            headY = matrix.m31();
        }
        if (part == jaw) {
            jawX = matrix.m30();
            jawY = matrix.m31();
        }
        for (ModelPart.Cube cube : part.cubes) {
            for (int i = 0; i < 8; i++) {
                float x = (i & 1) == 0 ? cube.minX : cube.maxX;
                float y = (i & 2) == 0 ? cube.minY : cube.maxY;
                float z = (i & 4) == 0 ? cube.minZ : cube.maxZ;
                matrix.transformPosition(x / 16, y / 16, z / 16, corner);
                left = Math.min(left, corner.x);
                top = Math.min(top, corner.y);
                right = Math.max(right, corner.x);
                bottom = Math.max(bottom, corner.y);
            }
        }
        for (ModelPart child : part.children.values()) {
            addPart(child, stack);
        }
        stack.popPose();
    }

    float getWidth() {
        return right - left;
    }

    float getHeight() {
        return bottom - top;
    }

    float getMiddleX() {
        return (left + right) / 2;
    }

    float getMiddleY() {
        return (top + bottom) / 2;
    }
}
