package dev.hyperspacewormholes.wormholes.client.burnssky;

import com.cobblemon.mod.common.client.render.models.blockbench.*;
import dev.hyperspacewormholes.wormholes.client.Bones;
import dev.hyperspacewormholes.wormholes.client.SmoothCurve;
import dev.hyperspacewormholes.wormholes.network.BurnsSkyPayload;
import dev.hyperspacewormholes.wormholes.zmove.*;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

// The ball starts on Necrozma's mouth and only the drawn model knows where that is
public final class BurnsSkyRun {
    static final double RANGE = 160;
    private static final float HEAD_RISE_TICKS = 6f;
    private static final float TRACKING = 0.6f;
    private static final double MOUTH_TIP = 1.8;
    private static final double TIP_SWITCH = 0.15;
    private static final double BODY_MARGIN = 0.3;
    private static final double PUSH_STEP = 0.25, MAX_PUSH = 12, PUSH_EASE = 0.08;

    public final BurnsSkyPayload payload;
    public final long start;
    private final boolean animated;
    private @Nullable Vec3 mouthOffset, releasePos;
    private Vec3 bodyPos = Vec3.ZERO;
    private List<BodyBox> boxes = List.of();
    private int tipBox = -1;
    private double push;

    public BurnsSkyRun(BurnsSkyPayload payload, long start, boolean animated) {
        this.payload = payload;
        this.start = start;
        this.animated = animated;
    }

    public double getAge(float partialTick) {
        return Minecraft.getInstance().level.getGameTime() - start + partialTick;
    }

    public Vec3 getBattleCentre() {
        return payload.mouth().add(payload.targetCentre()).scale(0.5);
    }

    public boolean isInRange(Vec3 camera) {
        return camera.distanceTo(getBattleCentre()) <= RANGE;
    }

    public Vec3 getBallPos(Minecraft mc, double age, float partialTick) {
        if (age < BurnsSkyTimeline.THROW) return getHeldPos(mc, age, partialTick);
        Vec3 from = releasePos != null ? releasePos : getHeldPos(mc, BurnsSkyTimeline.THROW, partialTick);
        return BurnsSkyTimeline.getThrownPos(age, from, payload.targetFeet());
    }

    public void rememberRelease(Minecraft mc, float partialTick) {
        if (releasePos != null || getAge(partialTick) < BurnsSkyTimeline.THROW) return;
        releasePos = getHeldPos(mc, BurnsSkyTimeline.THROW, partialTick);
    }

    private Vec3 getHeldPos(Minecraft mc, double age, float partialTick) {
        Vec3 held = BurnsSkyTimeline.getHeldPos(age, getMouthPos(mc, partialTick), payload.dir());
        Vec3 out = BurnsSkyTimeline.getHoldDirection(payload.dir());
        return held.add(out.scale(push * BurnsSkyTimeline.getMouthDistance(age)));
    }

    Vec3 getMouthPos(Minecraft mc, float partialTick) {
        if (mouthOffset != null) return getUserPos(mc, partialTick).add(mouthOffset);
        Entity user = mc.level.getEntity(payload.userId());
        if (user != null) return LightThatBurnsTheSky.mouth(user, payload.dir());
        return payload.mouth();
    }

    Vec3 getUserPos(Minecraft mc, float partialTick) {
        Entity user = mc.level.getEntity(payload.userId());
        if (user != null) return user.getPosition(partialTick);
        return bodyPos;
    }

    public float getHeadLift(float partialTick) {
        if (animated) return 0f;
        double age = getAge(partialTick);
        float rise = (float) Math.min(1, age / HEAD_RISE_TICKS);
        float settle = (float) Math.min(1, 1 - (age - BurnsSkyTimeline.THROW) / HEAD_RISE_TICKS);
        return SmoothCurve.ease(Math.min(rise, settle));
    }

    public void trackMouth(Entity entity, PosableModel model, PosableState state) {
        Vec3 head = Bones.getWorldPos(entity, model, state, "head");
        Vec3 jaw = Bones.getWorldPos(entity, model, state, "jaw");
        if (head == null || jaw == null) return;
        Vec3 along = jaw.subtract(head);
        Vec3 ahead = along.normalize();
        if (along.lengthSqr() < 1e-6) return;

        bodyPos = entity.getPosition(state.getPartialTicks());
        boxes = BodyBox.findAll(entity, model, state);
        tipBox = findTipBox(head, ahead);
        Vec3 tip = jaw.add(along.scale(MOUTH_TIP));
        if (tipBox >= 0) tip = boxes.get(tipBox).getFrontPoint(ahead);
        Vec3 offset = tip.subtract(bodyPos);
        mouthOffset = mouthOffset == null ? offset : mouthOffset.lerp(offset, TRACKING);
        pushOutOfBody(getAge(state.getPartialTicks()));
    }

    // The ball shakes if this swaps to a cube that barely sticks out further
    private int findTipBox(Vec3 head, Vec3 ahead) {
        int best = -1;
        double furthest = Double.NEGATIVE_INFINITY;
        boolean hasOld = tipBox >= 0 && tipBox < boxes.size() && boxes.get(tipBox).jaw();
        if (hasOld) {
            best = tipBox;
            furthest = boxes.get(best).getReach(head, ahead) + TIP_SWITCH;
        }
        for (int i = 0; i < boxes.size(); i++) {
            BodyBox box = boxes.get(i);
            if (!box.jaw()) continue;
            double reach = box.getReach(head, ahead);
            if (reach <= furthest) continue;
            furthest = reach;
            best = i;
        }
        return best;
    }

    private void pushOutOfBody(double age) {
        if (age >= BurnsSkyTimeline.THROW || BurnsSkyTimeline.getMouthDistance(age) <= 0) return;
        double half = BurnsSkyTimeline.getBallRadius(age) * BurnsSkyTimeline.BALL_OUTER;
        Vec3 out = BurnsSkyTimeline.getHoldDirection(payload.dir());
        Vec3 from = BurnsSkyTimeline.getHeldPos(age, bodyPos.add(mouthOffset), payload.dir());
        double needed = 0;
        while (needed < MAX_PUSH && touchesBody(from.add(out.scale(needed)), half, bodyPos)) needed += PUSH_STEP;
        push = needed >= push ? needed : Mth.lerp(PUSH_EASE, push, needed);
    }

    boolean touchesBody(Vec3 centre, double half, Vec3 userPos) {
        Vec3 point = centre.subtract(userPos).add(bodyPos);
        double radius = half * Math.sqrt(2);
        for (BodyBox box : boxes) {
            double sideways = radius + BODY_MARGIN;
            boolean near = box.bounds().inflate(sideways, half + BODY_MARGIN, sideways).contains(point);
            if (near && box.getDistance(point, radius, half) <= BODY_MARGIN) return true;
        }
        return false;
    }
}
