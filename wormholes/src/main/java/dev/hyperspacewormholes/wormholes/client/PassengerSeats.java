package dev.hyperspacewormholes.wormholes.client;

import com.cobblemon.mod.common.client.render.models.blockbench.*;
import com.cobblemon.mod.common.client.render.models.blockbench.pose.Bone;
import dev.hyperspacewormholes.wormholes.Wormholes;
import java.util.*;
import net.minecraft.client.model.geom.*;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

// Mega Showdown's legendaries only have a seat for the driver
public final class PassengerSeats {
    private record Seat(String name, @Nullable String bone, float up, float back) {
        Seat(String name, float up, float back) {
            this(name, null, up, back);
        }
    }

    private static final String FRONT_SEAT = "seat_1";
    private static final String HAUNCHES_BONE = "waist";
    private static final List<Seat> SOLGALEO = List.of(
            new Seat("seat_2", 0f, 8.5f),
            new Seat("seat_3", HAUNCHES_BONE, -3.25f, 18.5f),
            new Seat("seat_4", HAUNCHES_BONE, -3f, 26.5f));
    private static final List<Seat> DUSK_MANE = List.of(
            new Seat("seat_2", "torso", 0.56f, 9.92f),
            new Seat("seat_3", HAUNCHES_BONE, 13.26f, 19.2f),
            new Seat("seat_4", HAUNCHES_BONE, 13.42f, 27.52f));
    // Only for when a resource pack swaps the model, RiderPoses moves everyone on the normal ones
    private static final List<Seat> IN_A_ROW = List.of(
            new Seat("seat_2", 0f, 8.5f),
            new Seat("seat_3", 0f, 17f),
            new Seat("seat_4", 0f, 25.5f));
    private static final Set<String> SPECIES = Set.of("cobblemon:solgaleo", "cobblemon:lunala", "cobblemon:necrozma");
    private static boolean warned;

    public static void addSeats(String name, PosableModel model) {
        if (!SPECIES.contains(name)) return;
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
            for (Seat seat : getSeats(name, bones.containsKey(HAUNCHES_BONE))) {
                if (bones.containsKey(LocatorAccess.PREFIX + seat.name)) continue;
                // Down is up in a model
                Vector3f pos = restPoses.get(front).getTranslation(new Vector3f()).add(0f, -seat.up, seat.back);
                Bone joint = parents.get(front);
                if (seat.bone != null) joint = bones.getOrDefault(seat.bone, joint);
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

    private static List<Seat> getSeats(String name, boolean hasHaunches) {
        if (name.equals("cobblemon:solgaleo")) return SOLGALEO;
        return name.equals("cobblemon:necrozma") && hasHaunches ? DUSK_MANE : IN_A_ROW;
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
        if (!warned) Wormholes.LOGGER.warn("[passenger seats] a legendary's model {} so it stays as it is", why, error);
        warned = true;
    }
}
