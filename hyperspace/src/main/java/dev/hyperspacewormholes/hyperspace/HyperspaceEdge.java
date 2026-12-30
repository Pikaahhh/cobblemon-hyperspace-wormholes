package dev.hyperspacewormholes.hyperspace;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.*;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;

public class HyperspaceEdge {
    private static final int CHECK_TICKS = 40;
    private static final float VIEW_RANGE = 160;
    private static final float CREEP_SECONDS = 7;

    private static final Map<Integer, IslandOutline> outlines = new HashMap<>();
    private static @Nullable IslandOutline current;
    private static long changeCount;
    private static long failedAtChange = -1;
    private static int failedSlot;
    private static float creepProgress;

    public static void register(IEventBus modBus) {
        EdgeCurtain.register(modBus);
        NeoForge.EVENT_BUS.addListener((ChunkEvent.Load event) -> {
            if (event.getLevel().isClientSide()) onBlocksChanged();
        });
    }

    public static void onBlocksChanged() {
        changeCount++;
    }

    public static void prepare(RenderLevelStageEvent event) {
        ClientLevel level = Minecraft.getInstance().level;
        IslandOutline previous = current;
        current = null;
        if (!level.dimension().equals(Hyperspace.HYPERSPACE)) {
            outlines.clear();
            failedAtChange = -1;
            return;
        }
        creepProgress = (float) Mth.frac(HyperspaceSky.getTicks() / 20.0 / CREEP_SECONDS);
        Vec3 cam = event.getCamera().getPosition();
        int slot = (int) Math.round(cam.x / Zones.SPACING);
        if (Math.abs(cam.z - Zones.ROW_Z) <= VIEW_RANGE && slot >= 0 && slot < Zones.SLOTS) current = updateOutline(level, slot);
        if (current != null && current != previous) EdgeMask.fill(current);
    }

    private static @Nullable IslandOutline updateOutline(ClientLevel level, int slot) {
        IslandOutline outline = outlines.get(slot);
        long now = level.getGameTime();
        if (outline == null && failedAtChange == changeCount && failedSlot == slot) return null;
        if (outline != null && Math.abs(now - outline.checkedAt) <= CHECK_TICKS) return outline;

        if (outline == null || outline.seenChanges != changeCount) {
            IslandOutline scanned = IslandOutline.scan(level, Zones.getCentre(slot));
            if (scanned == null) {
                failedAtChange = changeCount;
                failedSlot = slot;
                return outline;
            }
            if (outline == null || !scanned.isSameAs(outline)) {
                scanned.trace();
                outline = scanned;
                outlines.put(slot, outline);
            }
            outline.seenChanges = changeCount;
        }
        outline.checkedAt = now;
        return outline;
    }

    public static void setUniforms(EffectInstance effect, RenderLevelStageEvent event) {
        Uniform info = effect.getUniform("MaskInfo");
        if (info == null) return;
        if (current == null) {
            info.set(0f, EdgeMask.PIXELS_PER_BLOCK, 1f, 0f);
            return;
        }
        Vec3 cam = event.getCamera().getPosition();
        effect.getUniform("InverseView").set(new Matrix4f(event.getProjectionMatrix()).mul(event.getModelViewMatrix()).invert());
        effect.getUniform("MaskOrigin").set((float) (current.x0 - cam.x), (float) -cam.y, (float) (current.z0 - cam.z));
        effect.getUniform("SkyAngle").set(HyperspaceSky.getAngle(HyperspaceSky.getTicks()));
        info.set(1f, EdgeMask.PIXELS_PER_BLOCK, EdgeMask.PIXELS, creepProgress);
        effect.setSampler("MaskSampler", EdgeMask.getTexture()::getId);
        effect.setSampler("SkySampler", Minecraft.getInstance().getTextureManager().getTexture(HyperspaceSky.TEXTURE)::getId);
    }

    public static void render(RenderLevelStageEvent event) {
        if (current == null) return;
        Vec3 cam = event.getCamera().getPosition();
        double ticks = HyperspaceSky.getTicks();
        Matrix4fStack view = RenderSystem.getModelViewStack();
        view.pushMatrix();
        view.set(event.getModelViewMatrix());
        RenderSystem.applyModelViewMatrix();
        RenderSystem.enableBlend();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);

        EdgeCurtain.draw(current, cam, ticks);

        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        EdgeGlow glow = new EdgeGlow(buffer, cam, ticks / 20, creepProgress);
        for (EdgeLine line : current.lines) glow.addLine(line, event.getFrustum());
        MeshData glowMesh = buffer.build();
        if (glowMesh != null) {
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            BufferUploader.drawWithShader(glowMesh);
        }

        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        view.popMatrix();
        RenderSystem.applyModelViewMatrix();
    }
}
