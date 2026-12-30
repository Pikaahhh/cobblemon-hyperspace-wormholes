package dev.hyperspacewormholes.wormholes.client;

import com.mojang.blaze3d.vertex.*;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.ride.*;
import dev.hyperspacewormholes.wormholes.world.Zone;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

public final class LandingShadow {
    private static final RenderType SHADOW =
            RenderType.entityShadow(ResourceLocation.withDefaultNamespace("textures/misc/shadow.png"));

    public static void render(WorldRenderContext context) {
        if (context.world().dimension() != Wormholes.WILDS_CLIFF) return;
        for (Entity entity : context.world().entitiesForRendering()) {
            if (!WildsShadows.isFlyingShadow(entity)) continue;
            draw(context, entity);
            return;
        }
    }

    private static void draw(WorldRenderContext context, Entity pokemon) {
        Zone zone = UltraZones.getZone(context.world());
        if (zone.spot() == null) return;
        Vec3 spot = zone.getStandingPos(zone.spot());
        Vec3 cam = context.camera().getPosition();
        float partialTick = context.tickCounter().getGameTimeDeltaPartialTick(false);

        double height = Math.max(0, Mth.lerp(partialTick, pokemon.yOld, pokemon.getY()) - spot.y);
        float closeness = (float) Mth.clamp(1 - height / 48, 0, 1);
        float alpha = 0.3f + 0.45f * closeness;
        float radius = Math.max(0.9f, pokemon.getBbWidth() * 0.9f) * (1.4f - 0.4f * closeness);
        float x = (float) (spot.x - cam.x);
        float y = (float) (spot.y - cam.y + 0.01);
        float z = (float) (spot.z - cam.z);
        MultiBufferSource.BufferSource buffers = AfterShaders.getBuffers();
        VertexConsumer buffer = buffers.getBuffer(SHADOW);
        addCorner(buffer, x - radius, y, z - radius, 0, 0, alpha);
        addCorner(buffer, x - radius, y, z + radius, 0, 1, alpha);
        addCorner(buffer, x + radius, y, z + radius, 1, 1, alpha);
        addCorner(buffer, x + radius, y, z - radius, 1, 0, alpha);
        buffers.endBatch(SHADOW);
    }

    private static void addCorner(VertexConsumer buffer, float x, float y, float z, float u, float v, float alpha) {
        buffer.addVertex(x, y, z).setColor(1f, 1f, 1f, alpha).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
    }
}
