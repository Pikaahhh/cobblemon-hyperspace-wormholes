package dev.hyperspacewormholes.wormholes.client;

import com.cobblemon.mod.common.client.render.MatrixWrapper;
import com.cobblemon.mod.common.client.render.models.blockbench.*;
import com.cobblemon.mod.common.client.render.models.blockbench.pose.Bone;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.*;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

public final class Bones {
    public static @Nullable Vec3 getWorldPos(Entity entity, PosableModel model, PosableState state, String name) {
        ModelPart part = model.getRelevantPartsByName().get(name);
        MatrixWrapper root = state.getLocatorStates().get("root");
        Deque<Bone> path = new ArrayDeque<>();
        if (part == null || root == null || !findPath(model.getRootPart(), part, path)) return null;
        PoseStack pose = new PoseStack();
        pose.last().pose().set(root.getMatrix()).rotateZ(-180f * Mth.DEG_TO_RAD);
        path.forEach(bone -> bone.transform(pose));
        return entity.getPosition(state.getPartialTicks()).add(new Vec3(pose.last().pose().getTranslation(new Vector3f())));
    }

    static Matrix4f getMatrix(PosableModel model, String name) {
        Deque<Bone> path = new ArrayDeque<>();
        findPath(model.getRootPart(), model.getRelevantPartsByName().get(name), path);
        PoseStack pose = new PoseStack();
        // Cobblemon's locators are the right way up but its bones are upside down, so this flips them to match
        pose.last().pose().rotateZ(Mth.PI);
        path.forEach(bone -> bone.transform(pose));
        return pose.last().pose();
    }

    private static boolean findPath(Bone from, Object target, Deque<Bone> path) {
        for (Bone child : from.getChildren().values()) {
            path.addLast(child);
            if (child == target || findPath(child, target, path)) return true;
            path.removeLast();
        }
        return false;
    }
}
