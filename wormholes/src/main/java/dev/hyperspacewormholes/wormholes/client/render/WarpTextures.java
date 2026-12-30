package dev.hyperspacewormholes.wormholes.client.render;

import dev.hyperspacewormholes.wormholes.Wormholes;
import net.minecraft.resources.ResourceLocation;

public final class WarpTextures {
    public static final ResourceLocation GLOW = getTexture("glow");
    public static final ResourceLocation CLOUD = getTexture("cloud");
    public static final ResourceLocation STARFIELD = getTexture("starfield");
    public static final ResourceLocation STAR = getTexture("star");
    public static final ResourceLocation PLAIN = getTexture("plain");
    public static final ResourceLocation FUNNEL = getTexture("funnel");
    public static final ResourceLocation RING = getTexture("ring");
    public static final ResourceLocation RING_GLOW = getTexture("ring_glow");
    public static final ResourceLocation THIN_RING = getTexture("thin_ring");
    public static final ResourceLocation THIN_RING_GLOW = getTexture("thin_ring_glow");
    public static final ResourceLocation WALL = getTexture("wall");
    public static final ResourceLocation RUSH_WALL = getTexture("rush_wall");
    public static final ResourceLocation BANDS = getTexture("bands");
    public static final ResourceLocation CURTAINS = getTexture("curtains");
    public static final ResourceLocation SPARKLES = getTexture("sparkles");
    public static final ResourceLocation SMOKE = getTexture("smoke");
    public static final ResourceLocation TUNNEL_SMOKE = getTexture("tunnel_smoke");
    public static final ResourceLocation TUNNEL_ARCS = getTexture("tunnel_arcs");
    public static final ResourceLocation CLOSING = getTexture("closing");
    // Has to match the funnel and ring textures
    public static final int FUNNEL_FRAMES = 12;
    public static final int FUNNEL_SEGMENTS = 32;
    public static final float FUNNEL_THROAT = 0.16f / 1.7f;
    public static final float RING_RADIUS = 0.9f;

    private static ResourceLocation getTexture(String name) {
        return Wormholes.id("textures/effect/warp/" + name + ".png");
    }
}
