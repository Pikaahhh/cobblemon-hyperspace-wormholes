package dev.hyperspacewormholes.wormholes.client;

import com.mojang.blaze3d.pipeline.*;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import dev.hyperspacewormholes.wormholes.client.render.Draw;
import dev.hyperspacewormholes.wormholes.ride.*;
import java.util.*;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.opengl.GL11;

// Water covers whatever is behind it, which hid the shapes in the Wilds completely
public final class ShadowThroughWater {
    private static final double TEST_REACH = 0.35;
    private static final MultiBufferSource.BufferSource BUFFERS = MultiBufferSource.immediate(new ByteBufferBuilder(1 << 18));
    private static final Map<RenderType, RenderType> DEPTH = new HashMap<>();
    private static final Map<RenderType, RenderType> COLOUR = new HashMap<>();
    private static @Nullable TextureTarget terrainDepth, frameDepth;
    private static boolean saved;

    public static void keepDrawn(WorldRenderContext context) {
        findShadows(context.world()).forEach(entity -> entity.noCulling = true);
    }

    public static void saveTerrainDepth(WorldRenderContext context) {
        saved = !findShadows(context.world()).isEmpty();
        if (!saved) return;
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        terrainDepth = copyDepth(terrainDepth, main);
        main.bindWrite(false);
    }

    public static void drawLast(WorldRenderContext context) {
        if (!ShaderPacks.isInUse()) drawFinished(context);
    }

    public static void drawFinished(WorldRenderContext context) {
        if (saved) AfterShaders.drawInCameraView(context, () -> drawBehind(context));
        saved = false;
    }

    private static void drawBehind(WorldRenderContext context) {
        Vec3 cam = context.camera().getPosition();
        List<Entity> visible = findShadows(context.world());
        visible.removeIf(entity -> !isBehindWater(context.world(), cam, entity));
        if (visible.isEmpty()) return;
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        frameDepth = copyDepth(frameDepth, main);
        main.copyDepthFrom(terrainDepth);
        main.bindWrite(false);
        float partialTick = context.tickCounter().getGameTimeDeltaPartialTick(false);
        for (Entity entity : visible) {
            // Depth first or parts of the model show through each other
            render(entity, cam, partialTick, DEPTH);
            render(entity, cam, partialTick, COLOUR);
        }
        main.copyDepthFrom(frameDepth);
        main.bindWrite(false);
    }

    private static List<Entity> findShadows(ClientLevel level) {
        List<Entity> found = new ArrayList<>();
        if (!UltraZones.WILDS.contains(level.dimension())) return found;
        for (Entity entity : level.entitiesForRendering()) {
            if (WildsShadows.isShadow(entity)) found.add(entity);
        }
        return found;
    }

    private static TextureTarget copyDepth(@Nullable TextureTarget target, RenderTarget main) {
        target = Draw.matchSize(target, main, true);
        target.copyDepthFrom(main);
        return target;
    }

    private static boolean isBehindWater(ClientLevel level, Vec3 cam, Entity entity) {
        AABB box = entity.getBoundingBox();
        Vec3 centre = box.getCenter();
        double dx = box.getXsize() * TEST_REACH;
        double dy = box.getYsize() * TEST_REACH;
        double dz = box.getZsize() * TEST_REACH;
        return Stream.of(centre, centre.add(0, dy, 0), centre.add(dx, 0, 0), centre.add(-dx, 0, 0),
                        centre.add(0, 0, dz), centre.add(0, 0, -dz))
                .anyMatch(point -> level.clip(new ClipContext(cam, point, ClipContext.Block.VISUAL, ClipContext.Fluid.WATER,
                        CollisionContext.empty())).getType() != HitResult.Type.MISS);
    }

    private static void render(Entity entity, Vec3 cam, float partialTick, Map<RenderType, RenderType> pass) {
        Minecraft mc = Minecraft.getInstance();
        EntityRenderDispatcher dispatcher = mc.getEntityRenderDispatcher();
        double x = Mth.lerp(partialTick, entity.xOld, entity.getX()) - cam.x;
        double y = Mth.lerp(partialTick, entity.yOld, entity.getY()) - cam.y;
        double z = Mth.lerp(partialTick, entity.zOld, entity.getZ()) - cam.z;
        float yaw = Mth.lerp(partialTick, entity.yRotO, entity.getYRot());
        MultiBufferSource buffers = type ->
                BUFFERS.getBuffer(pass.computeIfAbsent(type, inner -> wrap(inner, pass == DEPTH)));
        dispatcher.setRenderShadow(false);
        dispatcher.render(entity, x, y, z, yaw, partialTick, new PoseStack(), buffers,
                dispatcher.getPackedLightCoords(entity, partialTick));
        dispatcher.setRenderShadow(mc.options.entityShadows().get());
        BUFFERS.endBatch();
    }

    private static RenderType wrap(RenderType inner, boolean depth) {
        String name = inner + (depth ? " shadow depth" : " shadow colour");
        return new RenderType(name, inner.format(), inner.mode(), inner.bufferSize(), false, false, () -> {
            inner.setupRenderState();
            if (depth) startDepth();
            else startColour();
        }, () -> {
            finish();
            inner.clearRenderState();
        }) {};
    }

    private static void startDepth() {
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(true);
        RenderSystem.colorMask(false, false, false, false);
    }

    private static void startColour() {
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_EQUAL);
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1, 1, 1, 0.3f);
    }

    private static void finish() {
        RenderSystem.colorMask(true, true, true, true);
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
    }
}
