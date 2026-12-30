package dev.hyperspacewormholes.hyperspace;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

public class FloatingBallRenderer extends EntityRenderer<FloatingBall> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath("cobblemon", "textures/poke_balls/poke_ball.png");
    private static final ResourceLocation WHITE = ResourceLocation.fromNamespaceAndPath("cobblemon", "textures/white.png");
    private static final ResourceLocation GOLDEN_TEXTURE = Hyperspace.id("textures/entity/golden_poke_ball.png");

    private static final float LINE_GAP = 0.3f, LINE_WIDTH = 0.45f;
    private static final float SHELL_GAP = 0.46f;
    private static final float SEAM = 0.06f;

    private static final int GLOW_SIDES = 32;
    private static final float GLOW_INNER = 0.3f, GLOW_OUTER = 0.95f;
    private static final int GLOW_ALPHA = 110;
    private static final int TINT = 120 << 24;
    private static final float MODEL_SIZE = 0.5f;

    private final ModelPart ball;
    private final ModelPart outline;
    private final ModelPart button;
    private final ModelPart lidShell;
    private final ModelPart bottomShell;

    public FloatingBallRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 0.3f;
        ball = bake(64, 32, CubeListBuilder.create()
                .texOffs(32, 0).addBox(-4, -4, -4, 8, 4, 8)
                .texOffs(32, 20).addBox(-4, -4, -4, 8, 4, 8, new CubeDeformation(0.25f))
                .texOffs(0, 0).addBox(-4, -8, -4, 8, 4, 8).addBox(-1, -5, -4.34f, 2, 2, 0)
                .texOffs(0, 20).addBox(-4, -8, -4, 8, 4, 8, new CubeDeformation(0.26f)));
        outline = createOutline();
        button = bake(16, 16, CubeListBuilder.create()
                .addBox(-1.4f, -5.4f, -4.5f, 2.8f, 0.6f, 0.4f).addBox(-1.4f, -3.2f, -4.5f, 2.8f, 0.6f, 0.4f)
                .addBox(-1.4f, -5.4f, -4.5f, 0.6f, 2.8f, 0.4f).addBox(0.8f, -5.4f, -4.5f, 0.6f, 2.8f, 0.4f));
        lidShell = createShell(-8 - SHELL_GAP);
        bottomShell = createShell(-4 + SEAM);
    }

    private static ModelPart createOutline() {
        CubeListBuilder edges = CubeListBuilder.create();
        float low = -4 - LINE_GAP, high = 4 + LINE_GAP;
        float top = -8 - LINE_GAP;
        float length = 8 + 2 * LINE_GAP;
        for (float side : new float[]{low, high}) {
            for (float y : new float[]{top, LINE_GAP}) {
                edges.addBox(low, y - LINE_WIDTH / 2, side - LINE_WIDTH / 2, length, LINE_WIDTH, LINE_WIDTH);
                edges.addBox(side - LINE_WIDTH / 2, y - LINE_WIDTH / 2, low, LINE_WIDTH, LINE_WIDTH, length);
            }
            for (float z : new float[]{low, high}) {
                edges.addBox(side - LINE_WIDTH / 2, top, z - LINE_WIDTH / 2, LINE_WIDTH, LINE_GAP - top, LINE_WIDTH);
            }
        }
        return bake(16, 16, edges);
    }

    private static ModelPart createShell(float top) {
        float width = 8 + 2 * SHELL_GAP;
        float height = 4 + SHELL_GAP - SEAM;
        return bake(16, 16, CubeListBuilder.create().addBox(-4 - SHELL_GAP, top, -4 - SHELL_GAP, width, height, width));
    }

    private static ModelPart bake(int width, int height, CubeListBuilder cubes) {
        MeshDefinition mesh = new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("cubes", cubes, PartPose.ZERO);
        return LayerDefinition.create(mesh, width, height).bakeRoot();
    }

    @Override
    public void render(FloatingBall entity, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        float time = entity.tickCount + partialTick;
        float size = entity.getSize();
        float scale = size / FloatingBall.SIZE;

        pose.pushPose();
        pose.translate(0, size / 2 + Mth.sin(time * 0.08f) * 0.08f, 0);
        drawBall(entity, time, pose, buffers);

        pose.pushPose();
        pose.mulPose(entityRenderDispatcher.cameraOrientation());
        pose.scale(scale, scale, scale);
        drawGlow(pose.last().pose(), buffers.getBuffer(RenderType.debugQuads()), time, entity.isGolden());
        pose.popPose();

        if (QuickBattleTargeting.targetId == entity.getId()) {
            float distance = (float) Math.sqrt(entityRenderDispatcher.distanceToSqr(entity));
            TargetBrackets.draw(pose, buffers, entityRenderDispatcher.cameraOrientation(), distance, GLOW_OUTER * scale, time);
        }
        pose.popPose();
        super.render(entity, yaw, partialTick, pose, buffers, light);
    }

    private void drawBall(FloatingBall entity, float time, PoseStack pose, MultiBufferSource buffers) {
        float sway = time * 0.006f;
        int lidColour = Mth.hsvToRgb((0.93f + Mth.sin(sway) * 0.06f + 1f) % 1f, 0.35f, 1f);
        int bottomColour = Mth.hsvToRgb(0.5f + Mth.sin(sway * 1.3f) * 0.08f, 0.3f, 1f);
        int outlineColour = Mth.hsvToRgb((time * 0.01f) % 1f, 0.3f, 0.8f);
        if (entity.isGolden()) {
            lidColour = Mth.hsvToRgb(0.14f + Mth.sin(sway) * 0.02f, 0.35f, 1f);
            bottomColour = Mth.hsvToRgb(0.11f + Mth.sin(sway * 1.3f) * 0.02f, 0.4f, 1f);
            outlineColour = Mth.hsvToRgb(0.13f, 0.3f, 1f);
        }

        float size = entity.getSize();
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(entity.getYRot() + time * 1.5f));
        pose.mulPose(Axis.XP.rotationDegrees(-20));
        pose.translate(0, -size / 2, 0);
        float modelScale = size / MODEL_SIZE;
        pose.scale(modelScale, -modelScale, -modelScale);
        drawPart(ball, pose, buffers.getBuffer(RenderType.entityCutoutNoCull(getTextureLocation(entity))), -1);
        VertexConsumer tint = buffers.getBuffer(RenderType.entityTranslucent(WHITE));
        drawPart(lidShell, pose, tint, TINT | lidColour);
        drawPart(bottomShell, pose, tint, TINT | bottomColour);
        VertexConsumer glowing = buffers.getBuffer(RenderType.eyes(WHITE));
        drawPart(outline, pose, glowing, 0xFF000000 | outlineColour);
        drawPart(button, pose, glowing, -1);
        pose.popPose();
    }

    private static void drawPart(ModelPart part, PoseStack pose, VertexConsumer buffer, int colour) {
        part.render(pose, buffer, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, colour);
    }

    private static void drawGlow(Matrix4f matrix, VertexConsumer buffer, float time, boolean golden) {
        for (int i = 0; i < GLOW_SIDES; i++) {
            float from = i * Mth.TWO_PI / GLOW_SIDES;
            float to = (i + 1) * Mth.TWO_PI / GLOW_SIDES;
            int fromColour = getGlowColour(from, time, golden);
            int toColour = getGlowColour(to, time, golden);
            addGlowVertex(matrix, buffer, from, GLOW_INNER, fromColour, GLOW_ALPHA);
            addGlowVertex(matrix, buffer, from, GLOW_OUTER, fromColour, 0);
            addGlowVertex(matrix, buffer, to, GLOW_OUTER, toColour, 0);
            addGlowVertex(matrix, buffer, to, GLOW_INNER, toColour, GLOW_ALPHA);
        }
    }

    private static int getGlowColour(float angle, float time, boolean golden) {
        if (golden) return Mth.hsvToRgb(0.12f + Mth.sin(angle * 2 + time * 0.05f) * 0.03f, 0.55f, 1f);
        return Mth.hsvToRgb((angle / Mth.TWO_PI + time * 0.01f) % 1f, 0.35f, 1f);
    }

    private static void addGlowVertex(Matrix4f matrix, VertexConsumer buffer, float angle, float radius, int rgb, int alpha) {
        buffer.addVertex(matrix, Mth.cos(angle) * radius, Mth.sin(angle) * radius, -0.45f)
                .setColor(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, alpha);
    }

    @Override
    public boolean shouldRender(FloatingBall entity, Frustum frustum, double x, double y, double z) {
        return FloatingBall.canSeeBall.test(entity) && super.shouldRender(entity, frustum, x, y, z);
    }

    @Override
    public ResourceLocation getTextureLocation(FloatingBall entity) {
        if (entity.isGolden()) return GOLDEN_TEXTURE;
        return TEXTURE;
    }
}
