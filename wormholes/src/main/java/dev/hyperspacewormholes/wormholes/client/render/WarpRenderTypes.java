package dev.hyperspacewormholes.wormholes.client.render;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import dev.hyperspacewormholes.wormholes.Wormholes;
import java.util.Locale;
import java.util.function.Function;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.RenderStateShard.*;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.opengl.*;
import static net.minecraft.client.renderer.RenderStateShard.COLOR_DEPTH_WRITE;
import static net.minecraft.client.renderer.RenderStateShard.COLOR_WRITE;
import static net.minecraft.client.renderer.RenderStateShard.LEQUAL_DEPTH_TEST;
import static net.minecraft.client.renderer.RenderStateShard.LIGHTNING_TRANSPARENCY;
import static net.minecraft.client.renderer.RenderStateShard.NO_CULL;
import static net.minecraft.client.renderer.RenderStateShard.NO_DEPTH_TEST;
import static net.minecraft.client.renderer.RenderStateShard.POSITION_COLOR_SHADER;
import static net.minecraft.client.renderer.RenderStateShard.TRANSLUCENT_TRANSPARENCY;

public final class WarpRenderTypes {
    private static ShaderInstance burnsSkyShader;
    private static final ShaderStateShard TEXTURED = new ShaderStateShard(GameRenderer::getPositionTexColorShader);
    private static final ShaderStateShard BURNS_SKY_SHADER = new ShaderStateShard(() -> burnsSkyShader);
    // The burns_sky shader has already multiplied the colours by their alpha
    private static final TransparencyStateShard PREMULTIPLIED =
            new TransparencyStateShard("hyperspace_wormholes_premultiplied", () -> {
                RenderSystem.enableBlend();
                RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
            }, WarpRenderTypes::stopBlending);
    private static final TransparencyStateShard SUBTRACT = new TransparencyStateShard("hyperspace_wormholes_take_away", () -> {
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE);
        GL20.glBlendEquationSeparate(GL14.GL_FUNC_REVERSE_SUBTRACT, GL14.GL_FUNC_ADD);
    }, () -> {
        RenderSystem.blendEquation(GL14.GL_FUNC_ADD);
        stopBlending();
    });

    private static final Function<ResourceLocation, RenderType> ADDITIVE = Util.memoize(WarpRenderTypes::createAdditive);
    public static final RenderType SHADE = createColoured("shade", LEQUAL_DEPTH_TEST, COLOR_DEPTH_WRITE);
    public static final RenderType SCREEN = createColoured("screen", NO_DEPTH_TEST, COLOR_WRITE);

    public static void register() {
        CoreShaderRegistrationCallback.EVENT.register(context -> context.register(
                Wormholes.id("burns_sky"), DefaultVertexFormat.POSITION_TEX_COLOR, shader -> burnsSkyShader = shader));
    }

    public static RenderType additive(ResourceLocation texture) {
        return ADDITIVE.apply(texture);
    }

    private static RenderType createAdditive(ResourceLocation texture) {
        return create("additive", DefaultVertexFormat.POSITION_TEX_COLOR, true, RenderType.CompositeState.builder()
                .setShaderState(TEXTURED)
                .setTextureState(new TextureStateShard(texture, false, false))
                .setTransparencyState(LIGHTNING_TRANSPARENCY)
                .setWriteMaskState(COLOR_WRITE));
    }

    private static RenderType createColoured(String name, DepthTestStateShard depth, WriteMaskStateShard writes) {
        return create(name, DefaultVertexFormat.POSITION_COLOR, false, RenderType.CompositeState.builder()
                .setShaderState(POSITION_COLOR_SHADER)
                .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                .setDepthTestState(depth)
                .setWriteMaskState(writes));
    }

    private static RenderType create(String name, VertexFormat format, boolean isSorted,
                                     RenderType.CompositeState.CompositeStateBuilder state) {
        return RenderType.create("hyperspace_wormholes_" + name, format, VertexFormat.Mode.QUADS, 1536, false, isSorted,
                state.setCullState(NO_CULL).createCompositeState(false));
    }

    private static void stopBlending() {
        RenderSystem.disableBlend();
        RenderSystem.defaultBlendFunc();
    }

    private static EmptyTextureStateShard withWrapMode(ResourceLocation id, int wrap) {
        return new EmptyTextureStateShard(() -> {
            AbstractTexture texture = Minecraft.getInstance().getTextureManager().getTexture(id);
            texture.setFilter(false, false);
            texture.bind();
            RenderSystem.texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, wrap);
            RenderSystem.texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, wrap);
            RenderSystem.setShaderTexture(0, id);
        }, () -> {});
    }

    public enum BurnsSky {
        LIGHT(PREMULTIPLIED, LEQUAL_DEPTH_TEST, COLOR_WRITE),
        SOLID(PREMULTIPLIED, LEQUAL_DEPTH_TEST, COLOR_DEPTH_WRITE),
        SCREEN_LIGHT(PREMULTIPLIED, NO_DEPTH_TEST, COLOR_WRITE),
        SCREEN_TAKE_AWAY(SUBTRACT, NO_DEPTH_TEST, COLOR_WRITE);

        private final TransparencyStateShard blending;
        private final DepthTestStateShard depth;
        private final WriteMaskStateShard writes;
        private final Function<ResourceLocation, RenderType> repeating;
        private final Function<ResourceLocation, RenderType> clamped;

        BurnsSky(TransparencyStateShard blending, DepthTestStateShard depth, WriteMaskStateShard writes) {
            this.blending = blending;
            this.depth = depth;
            this.writes = writes;
            repeating = Util.memoize(texture -> createType(texture, GL11.GL_REPEAT));
            clamped = Util.memoize(texture -> createType(texture, GL12.GL_CLAMP_TO_EDGE));
        }

        private RenderType createType(ResourceLocation texture, int wrap) {
            String name = "burns_sky_" + name().toLowerCase(Locale.ROOT);
            return create(name, DefaultVertexFormat.POSITION_TEX_COLOR, false, RenderType.CompositeState.builder()
                    .setShaderState(BURNS_SKY_SHADER)
                    .setTextureState(withWrapMode(texture, wrap))
                    .setTransparencyState(blending)
                    .setDepthTestState(depth)
                    .setWriteMaskState(writes));
        }

        public RenderType getType(ResourceLocation texture, boolean repeat) {
            if (repeat) return repeating.apply(texture);
            return clamped.apply(texture);
        }
    }
}
