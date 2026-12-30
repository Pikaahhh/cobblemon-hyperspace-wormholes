package dev.hyperspacewormholes.hyperspace;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.*;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.*;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterDimensionSpecialEffectsEvent;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;

public class HyperspaceSky {
    public static final ResourceLocation TEXTURE = Hyperspace.id("textures/environment/hyperspace_sky.png");
    private static final int COLUMNS = 48;
    private static final int ROWS = 24;
    private static final float RADIUS = 100;
    private static VertexBuffer mesh;

    public static float getAngle(double ticks) {
        return (float) Math.toRadians(ticks * 0.004 % 360);
    }

    static double getTicks() {
        Minecraft client = Minecraft.getInstance();
        return client.level.getGameTime() + (double) client.getTimer().getGameTimeDeltaPartialTick(false);
    }

    public static void register(IEventBus modBus) {
        modBus.addListener((RegisterDimensionSpecialEffectsEvent event) -> event.register(Hyperspace.HYPERSPACE.location(),
                new DimensionSpecialEffects.EndEffects() {
                    @Override
                    public boolean renderSky(ClientLevel level, int ticks, float partialTick, Matrix4f modelView, Camera camera,
                                             Matrix4f projection, boolean foggy, Runnable setupFog) {
                        setupFog.run();
                        render(modelView);
                        return true;
                    }
                }));
    }

    private static void render(Matrix4f modelView) {
        Matrix4fStack view = RenderSystem.getModelViewStack();
        view.pushMatrix();
        view.set(new Matrix4f(modelView).rotateY(getAngle(getTicks())));
        RenderSystem.applyModelViewMatrix();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, TEXTURE);
        if (mesh == null) mesh = buildMesh();
        mesh.bind();
        mesh.drawWithShader(RenderSystem.getModelViewMatrix(), RenderSystem.getProjectionMatrix(), RenderSystem.getShader());
        VertexBuffer.unbind();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        view.popMatrix();
        RenderSystem.applyModelViewMatrix();
    }

    private static VertexBuffer buildMesh() {
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        for (int column = 0; column < COLUMNS; column++) {
            for (int row = 0; row < ROWS; row++) {
                addVertex(buffer, column, row);
                addVertex(buffer, column, row + 1);
                addVertex(buffer, column + 1, row + 1);
                addVertex(buffer, column + 1, row);
            }
        }
        VertexBuffer sky = new VertexBuffer(VertexBuffer.Usage.STATIC);
        sky.bind();
        sky.upload(buffer.buildOrThrow());
        return sky;
    }

    private static void addVertex(BufferBuilder buffer, int column, int row) {
        float u = column / (float) COLUMNS, v = row / (float) ROWS;
        double around = u * Math.PI * 2;
        double up = Math.PI / 2 - v * Math.PI;
        buffer.addVertex((float) (Math.cos(up) * Math.cos(around)) * RADIUS, (float) Math.sin(up) * RADIUS,
                (float) (Math.cos(up) * Math.sin(around)) * RADIUS).setUv(u, v);
    }
}
