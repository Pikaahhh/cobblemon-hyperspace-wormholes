package dev.hyperspacewormholes.wormholes.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.client.*;
import dev.hyperspacewormholes.wormholes.ride.*;
import java.util.*;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

// Without a shader pack renderSky draws the tunnel and renderWorld draws what's inside of it. With one those two do nothing.
// renderAfterWater draws the tunnel before the pack's own effects instead, and renderFinished draws all of it once the pack
// is done, or it would have changed the colours
public final class TunnelRenderer {
    private record Frame(float partialTick, float time, float heldBack, float offX, float offY, float arrival,
                         double progress) {
        static Frame at(float partialTick) {
            return new Frame(partialTick, RideClient.getTime(partialTick), WarpEntryCamera.getHeldBack(partialTick),
                    RideClient.getOffX(partialTick), RideClient.getOffY(partialTick), RideClient.getArrival(partialTick),
                    RideClient.getProgress(partialTick));
        }
    }

    // From and to are shares of the tunnel's length. Passing is how many blocks behind you it's gone
    private record Fade(float from, float to, float passing) {}

    private static final Fade WORMHOLE_FADE = new Fade(0.65f, 1f, 40f);
    private static final Fade RING_FADE = new Fade(0.55f, 0.9f, 20f);
    private static final Map<RideLegend, float[][]> TRAIL_COLOURS = new EnumMap<>(Map.of(
            RideLegend.NONE, new float[][]{{1f, 1f, 1f}, {0.5f, 0.9f, 1f}, {0.3f, 0.4f, 1f}},
            RideLegend.SOLGALEO, new float[][]{{1f, 0.9f, 0.4f}, {1f, 0.55f, 0.25f}, {1f, 0.35f, 0.5f}},
            RideLegend.LUNALA, new float[][]{{1f, 0.85f, 0.45f}, {1f, 0.45f, 0.65f}, {0.6f, 0.35f, 1f}},
            RideLegend.NECROZMA, new float[][]{{1f, 1f, 0.85f}, {1f, 0.8f, 0.3f}, {0.5f, 0.7f, 1f}}));
    private static final ResourceLocation[] DRAWN_FIRST = {
            WarpTextures.GLOW, WarpTextures.FUNNEL, WarpTextures.STAR, WarpTextures.RING, WarpTextures.RING_GLOW};
    // How far behind you they still get drawn. heldBack comes on top while the camera hangs back
    private static final float FURTHEST_BEHIND = 60;
    private static final float RINGS_BEHIND = 30;
    private static final float COLLECT_TICKS = 12;
    private static final float TRAIL_WIDTH = 1.3f;
    private static final int NAME_COLOUR = 0xFFE9A8;
    private static final float NAME_SCALE = 0.15f;
    private static final Vector3f ALONG = new Vector3f();
    private static final Vector3f VIEW = new Vector3f();
    private static final float[] TRAIL_COLOUR = new float[3];

    private static Frame frame;
    private static float length;

    private static Entity getRidden() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player.getVehicle() != null) return player.getVehicle();
        return player;
    }

    private static Vec3 rideCentre() {
        return getRidden().getPosition(frame.partialTick).add(0, getRidden().getBbHeight() * 0.5, 0);
    }

    private static boolean isRiding() {
        return Minecraft.getInstance().player.level().dimension() == Wormholes.ULTRA_WARP;
    }

    static BufferBuilder beginTextured(ResourceLocation texture, boolean additive) {
        Draw.setBlending(additive);
        RenderSystem.setShaderTexture(0, texture);
        return Draw.beginQuads();
    }

    public static void renderSky(WorldRenderContext context) {
        if (!ShaderPacks.isInUse()) drawSky(context);
    }

    public static void renderWorld(WorldRenderContext context) {
        if (!ShaderPacks.isInUse()) drawWorld(context);
    }

    public static void renderAfterWater(WorldRenderContext context) {
        if (ShaderPacks.isInUse() && isRiding()) AfterShaders.drawBehindWorld(() -> drawSky(context));
    }

    public static void renderFinished(WorldRenderContext context) {
        if (!isRiding()) return;
        AfterShaders.drawBehindWorld(() -> {
            drawBackdrop(context);
            drawSky(context);
        });
        drawWorld(context);
    }

    private static void drawBackdrop(WorldRenderContext context) {
        float[] fog = RenderSystem.getShaderFogColor();
        Matrix4f pose = context.positionMatrix();
        AfterShaders.setSkyDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.disableBlend();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder box = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        float half = 16;
        float[][] corners = {{-half, -half}, {half, -half}, {half, half}, {-half, half}};
        for (float side : new float[]{-half, half}) {
            for (float[] at : corners) box.addVertex(pose, side, at[0], at[1]).setColor(fog[0], fog[1], fog[2], 1f);
            for (float[] at : corners) box.addVertex(pose, at[0], side, at[1]).setColor(fog[0], fog[1], fog[2], 1f);
            for (float[] at : corners) box.addVertex(pose, at[0], at[1], side).setColor(fog[0], fog[1], fog[2], 1f);
        }
        Draw.endQuads(box);
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
    }

    private static void drawSky(WorldRenderContext context) {
        float partialTick = context.tickCounter().getGameTimeDeltaPartialTick(false);
        frame = Frame.at(partialTick);
        RenderSystem.disableCull();
        AfterShaders.setSkyDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderColor(1, 1, 1, 1);

        Vec3 cam = context.camera().getPosition();
        Vec3 centre = rideCentre();
        float x = (float) (centre.x - cam.x);
        float y = (float) (centre.y - cam.y);
        float z = (float) (centre.z - cam.z);
        float depthFar = Minecraft.getInstance().gameRenderer.getDepthFar();
        // Low render distances cut off the far end if the tunnel doesn't shrink towards the camera
        float shrink = Math.min(1f, depthFar * 0.8f / (UltraTunnel.LENGTH + (float) centre.distanceTo(cam)));
        boolean isOpening = RideOpening.isPlaying(partialTick);
        float openingFrame = RideOpening.getFrame(partialTick);
        if (!isOpening || openingFrame >= RideOpening.HOLE_OPENS) {
            Matrix4f atRide = new Matrix4f(context.positionMatrix()).scale(shrink).translate(x, y, z);
            UltraTunnel.draw(atRide, partialTick, frame.heldBack);
        }
        if (isOpening) {
            float unit = RideCamera.getBlocksPerGameUnit(getRidden());
            RideOpeningRenderer.render(context.positionMatrix(), -x, -y, -z, unit, depthFar, openingFrame);
        }

        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();
    }

    private static void drawWorld(WorldRenderContext context) {
        if (!RideClient.isActive() || !isRiding()) return;
        frame = Frame.at(context.tickCounter().getGameTimeDeltaPartialTick(false));
        length = Math.min(UltraTunnel.LENGTH, Minecraft.getInstance().gameRenderer.getDepthFar() * 0.8f);
        if (frame.arrival <= 0f) return;

        Vec3 toCamera = context.camera().getPosition().subtract(rideCentre());
        PoseStack pose = new PoseStack();
        pose.translate(-toCamera.x, -toCamera.y, -toCamera.z);
        MultiBufferSource.BufferSource buffers = AfterShaders.getBuffers();
        renderWormholes(buffers, pose, context.camera().rotation(), context.projectionMatrix().m11());
        renderGoldRings(buffers, pose);
        renderTrail(buffers, pose.last().pose(), toCamera.toVector3f());
        for (ResourceLocation texture : DRAWN_FIRST) {
            buffers.endBatch(WarpRenderTypes.additive(texture));
        }
        buffers.endBatch();
    }

    private static void renderWormholes(MultiBufferSource buffers, PoseStack pose, Quaternionf cameraRotation, float zoom) {
        TunnelLayout layout = RideClient.getLayout();
        Matrix4f closingPose = null;
        for (int i = layout.firstIndexAtOrAfter(frame.progress - FURTHEST_BEHIND); ; i++) {
            WarpTunnel.Wormhole wormhole = layout.getWormhole(i);
            float z = (float) (wormhole.distance() - frame.progress);
            if (z > length) break;
            boolean isClosing = WarpEntryClose.isFor(i);
            if (z < -FURTHEST_BEHIND - frame.heldBack) continue;
            if (!isClosing && RideClient.getTouchedAge(i) >= 0) continue;

            pose.pushPose();
            moveToTunnel(pose, wormhole.x(), wormhole.y(), z);
            if (isClosing) {
                drawClosingWormhole(buffers, pose, cameraRotation, i, z);
                closingPose = new Matrix4f(pose.last().pose());
            } else {
                float alpha = getAlpha(WORMHOLE_FADE, 1f, z, wormhole.distance());
                if (alpha > 0.01f) drawWormhole(buffers, pose, cameraRotation, i, z, wormhole.radius(), alpha, alpha);
            }
            pose.popPose();
        }

        if (closingPose != null) {
            VertexConsumer out = buffers.getBuffer(WarpRenderTypes.additive(WarpTextures.CLOSING));
            WarpCloseLook.draw(out, closingPose, cameraRotation, zoom, WarpEntryClose.getFrame(frame.partialTick),
                    WarpEntryClose.getStrength(frame.partialTick), WarpEntryClose.isSolgaleo());
        }
    }

    private static void drawClosingWormhole(MultiBufferSource buffers, PoseStack pose, Quaternionf cameraRotation, int index,
                                            float z) {
        WarpTunnel.Wormhole wormhole = RideClient.getLayout().getWormhole(index);
        float radius = wormhole.radius() * WarpEntryClose.getHoleScale(frame.partialTick);
        float light = WarpEntryClose.getHoleLight(frame.partialTick);
        float alpha = getAlpha(WORMHOLE_FADE, light, z, wormhole.distance());
        float nameAlpha = alpha * WarpEntryClose.getTrailAmount(frame.partialTick);
        drawWormhole(buffers, pose, cameraRotation, index, z, radius, alpha, nameAlpha);
    }

    private static void drawWormhole(MultiBufferSource buffers, PoseStack pose, Quaternionf cameraRotation, int index, float z,
                                     float radius, float alpha, float nameAlpha) {
        TunnelLayout layout = RideClient.getLayout();
        WarpTunnel.Wormhole wormhole = layout.getWormhole(index);
        if (alpha > 0.002f) {
            WormholeVisual.draw(buffers, pose.last().pose(), getFacing(z), cameraRotation, frame.time + index * 37f, radius,
                    wormhole.rings(), wormhole.type(), wormhole.rainbow(), alpha);
        }
        String name = layout.getName(index);
        if (name != null && nameAlpha > 0.04f) {
            drawName(buffers, pose, cameraRotation, name, wormhole.radius() * 2.4f, nameAlpha);
        }
    }

    private static float getAlpha(Fade fade, float alpha, float z, double distance) {
        float arriving = frame.arrival * (1 - Draw.smooth(fade.from, fade.to, z / length));
        float shown = alpha * arriving * Mth.clamp(1 + (z + frame.heldBack) / fade.passing, 0f, 1f);
        if (WarpEntryClose.isBeforeHole(distance)) return shown * WarpEntryClose.getTrailAmount(frame.partialTick);
        return shown;
    }

    private static void moveToTunnel(PoseStack pose, float x, float y, float z) {
        float bendX = WarpTunnel.getBendX(z, frame.time);
        float bendY = WarpTunnel.getBendY(z, frame.time);
        pose.translate(x - frame.offX + bendX, y - frame.offY + bendY, z);
    }

    private static Quaternionf getFacing(float z) {
        float bendX = (WarpTunnel.getBendX(z + 1, frame.time) - WarpTunnel.getBendX(z - 1, frame.time)) / 2;
        float bendY = (WarpTunnel.getBendY(z + 1, frame.time) - WarpTunnel.getBendY(z - 1, frame.time)) / 2;
        return new Quaternionf().rotationTo(0, 0, 1, -bendX, -bendY, -1);
    }

    private static void drawName(MultiBufferSource buffers, PoseStack pose, Quaternionf cameraRotation, String name, float above,
                                 float alpha) {
        Font font = Minecraft.getInstance().font;
        pose.pushPose();
        pose.translate(0, above, 0);
        pose.mulPose(cameraRotation);
        pose.scale(NAME_SCALE, -NAME_SCALE, NAME_SCALE);
        int colour = Mth.clamp((int) (alpha * 255), 8, 255) << 24 | NAME_COLOUR;
        font.drawInBatch(name, -font.width(name) / 2f, 0, colour, true, pose.last().pose(), buffers,
                Font.DisplayMode.SEE_THROUGH, 0, LightTexture.FULL_BRIGHT);
        pose.popPose();
    }

    private static void renderGoldRings(MultiBufferSource buffers, PoseStack pose) {
        long seed = RideClient.getSeed();
        for (int i = WarpTunnel.firstGoldSlotAtOrAfter(frame.progress - FURTHEST_BEHIND); ; i++) {
            double distance = WarpTunnel.goldRingPassedAt(seed, i);
            float z = (float) (distance - frame.progress);
            if (z > length) break;
            WarpTunnel.GoldRing ring = WarpTunnel.goldRing(seed, i);
            if (ring == null || z < -RINGS_BEHIND - frame.heldBack) continue;

            int age = RideClient.getCollectedAge(i);
            float gone = age < 0 ? 0 : (age + frame.partialTick) / COLLECT_TICKS;
            if (gone >= 1) continue;
            float alpha = getAlpha(RING_FADE, 1 - gone, z, distance);
            if (alpha <= 0.01f) continue;
            float pulse = 1f + 0.06f * Mth.sin(Mth.floor(frame.time / 3) * 0.6f + i);
            float radius = WarpTunnel.GoldRing.RADIUS * (1 + gone * 1.8f) * pulse;

            pose.pushPose();
            moveToTunnel(pose, ring.x(), ring.y(), z);
            pose.mulPose(getFacing(z));
            WormholeVisual.drawGoldRing(buffers, pose.last().pose(), radius, alpha);
            pose.popPose();
        }
    }

    private static void renderTrail(MultiBufferSource buffers, Matrix4f pose, Vector3f toCamera) {
        float drop = -getRidden().getBbHeight() * 0.2f;
        Vector3f[] points = new Vector3f[RideClient.TRAIL_LENGTH];
        points[0] = new Vector3f(0, drop, 0);
        for (int i = 1; i < points.length; i++) {
            float x = RideClient.getTrailX(i) - frame.offX;
            float y = RideClient.getTrailY(i) - frame.offY + drop;
            points[i] = new Vector3f(x, y, (float) (RideClient.getTrailProgress(i) - frame.progress));
        }
        VertexConsumer out = buffers.getBuffer(WarpRenderTypes.additive(WarpTextures.GLOW));
        for (int i = 0; i < points.length - 1; i++) {
            addTrailEdge(out, pose, points, i, toCamera, 1);
            addTrailEdge(out, pose, points, i + 1, toCamera, -1);
        }
    }

    private static void addTrailEdge(VertexConsumer out, Matrix4f pose, Vector3f[] points, int i, Vector3f toCamera, int side) {
        int last = points.length - 1;
        float back = (float) i / last;
        Vector3f pos = points[i];
        Vector3f across = ALONG.set(points[Math.min(last, i + 1)]).sub(points[Math.max(0, i - 1)]);
        if (across.lengthSquared() < 1e-6f) across.set(0, 0, -1);
        across.cross(VIEW.set(toCamera).sub(pos));
        if (across.lengthSquared() < 1e-6f) across.set(1, 0, 0);
        across.normalize().mul((1.4f - back) * TRAIL_WIDTH * side);

        setTrailColour(back);
        float alpha = 0.9f * (frame.arrival * WarpEntryClose.getTrailAmount(frame.partialTick)) * (1 - back);
        float u = side > 0 ? 0 : 1;
        Draw.addVertex(out, pose, pos.x - across.x, pos.y - across.y, pos.z - across.z, u, 0.5f, TRAIL_COLOUR, alpha);
        Draw.addVertex(out, pose, pos.x + across.x, pos.y + across.y, pos.z + across.z, 1 - u, 0.5f, TRAIL_COLOUR, alpha);
    }

    private static void setTrailColour(float back) {
        float[][] colours = TRAIL_COLOURS.get(RideClient.getMount());
        float t = back * (colours.length - 1);
        int from = Math.min((int) t, colours.length - 2);
        for (int c = 0; c < 3; c++) {
            TRAIL_COLOUR[c] = Mth.lerp(t - from, colours[from][c], colours[from + 1][c]);
        }
    }
}
