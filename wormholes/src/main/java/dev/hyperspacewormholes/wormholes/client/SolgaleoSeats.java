package dev.hyperspacewormholes.wormholes.client;

import com.cobblemon.mod.common.client.render.models.blockbench.*;
import com.cobblemon.mod.common.client.render.models.blockbench.pose.Bone;
import dev.hyperspacewormholes.wormholes.Wormholes;
import java.util.*;
import net.minecraft.client.model.geom.*;
import org.joml.Matrix4f;
import org.joml.Vector3f;

// Mega Showdown's Solgaleo only has a seat for the driver
public final class SolgaleoSeats {
    private record Seat(String name, boolean onHaunches, float up, float back) {}

    private static final String FRONT_SEAT = "seat_1";
    private static final String HAUNCHES_BONE = "waist";
    private static final List<Seat> SEATS = List.of(
            new Seat("seat_2", false, 0f, 8.5f),
            new Seat("seat_3", true, -3.25f, 18.5f),
            new Seat("seat_4", true, -3f, 26.5f));
    private static boolean warned;

    public static void addSeats(String name, PosableModel model) {
        if (!"cobblemon:solgaleo".equals(name)) return;
        try {
            Bone root = model.getLocatorAccess().getJoint();
            Map<Bone, Matrix4f> restPoses = new IdentityHashMap<>();
            Map<Bone, Bone> parents = new IdentityHashMap<>();
            Map<String, Bone> bones = new HashMap<>();
            collectBones(root, new Matrix4f(), restPoses, parents, bones);
            Bone front = bones.get(LocatorAccess.PREFIX + FRONT_SEAT);
            if (front == null) {
                warnOnce("has no " + FRONT_SEAT, null);
                return;
            }

            Map<Bone, Map<String, Bone>> extra = new IdentityHashMap<>();
            for (Seat seat : SEATS) {
                if (bones.containsKey(LocatorAccess.PREFIX + seat.name)) continue;
                // Down is up in a model
                Vector3f pos = restPoses.get(front).getTranslation(new Vector3f()).add(0f, -seat.up, seat.back);
                Bone joint = parents.get(front);
                if (seat.onHaunches) joint = bones.getOrDefault(HAUNCHES_BONE, joint);
                new Matrix4f(restPoses.get(joint)).invert().transformPosition(pos);
                ModelPart part = new ModelPart(List.of(), Map.of());
                part.setInitialPose(PartPose.offset(pos.x, pos.y, pos.z));
                part.resetPose();
                extra.computeIfAbsent(joint, j -> new LinkedHashMap<>()).put(seat.name, (Bone) (Object) part);
            }
            if (!extra.isEmpty()) model.setLocatorAccess(createLocators(root, extra));
        } catch (RuntimeException e) {
            warnOnce("couldn't be given its passenger seats", e);
        }
    }

    private static void collectBones(Bone bone, Matrix4f transform, Map<Bone, Matrix4f> restPoses, Map<Bone, Bone> parents,
                                     Map<String, Bone> bones) {
        restPoses.put(bone, transform);
        bone.getChildren().forEach((name, child) -> {
            PartPose pose = ((ModelPart) (Object) child).getInitialPose();
            bones.putIfAbsent(name, child);
            parents.put(child, bone);
            collectBones(child, new Matrix4f(transform).translate(pose.x, pose.y, pose.z)
                    .rotateZYX(pose.zRot, pose.yRot, pose.xRot), restPoses, parents, bones);
        });
    }

    private static LocatorAccess createLocators(Bone bone, Map<Bone, Map<String, Bone>> extra) {
        Map<String, Bone> locators = new LinkedHashMap<>();
        List<LocatorAccess> children = new ArrayList<>();
        bone.getChildren().forEach((name, child) -> {
            if (name.startsWith(LocatorAccess.PREFIX)) {
                locators.put(name.substring(LocatorAccess.PREFIX.length()), child);
                return;
            }
            LocatorAccess access = createLocators(child, extra);
            if (!access.getLocators().isEmpty() || !access.getChildren().isEmpty()) children.add(access);
        });
        locators.putAll(extra.getOrDefault(bone, Map.of()));
        return new LocatorAccess(bone, locators, children);
    }

    private static void warnOnce(String why, RuntimeException error) {
        if (!warned) Wormholes.LOGGER.warn("[solgaleo seats] the loaded Solgaleo model {}; it stays as it is", why, error);
        warned = true;
    }
}
