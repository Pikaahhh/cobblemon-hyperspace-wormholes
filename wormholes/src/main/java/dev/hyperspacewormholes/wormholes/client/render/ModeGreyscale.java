package dev.hyperspacewormholes.wormholes.client.render;

import com.mojang.blaze3d.pipeline.*;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import dev.hyperspacewormholes.wormholes.Wormholes;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.opengl.*;

public final class ModeGreyscale {
    private static ShaderInstance shader;
    private static @Nullable TextureTarget screenCopy;

    public static void registerShader() {
        CoreShaderRegistrationCallback.EVENT.register(context -> context.register(Wormholes.id("mode_grey"),
                DefaultVertexFormat.POSITION_TEX_COLOR, loaded -> shader = loaded));
    }

    static void draw(ModeSide... sides) {
        boolean anyGrey = false;
        for (ModeSide side : sides) anyGrey |= side.isGrey();
        if (!anyGrey) return;
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        copyScreen(main);

        RenderSystem.setShader(() -> shader);
        RenderSystem.setShaderTexture(0, screenCopy.getColorTextureId());
        RenderSystem.disableBlend();
        double guiScale = Minecraft.getInstance().getWindow().getGuiScale();
        BufferBuilder out = Draw.beginQuads();
        for (ModeSide side : sides) {
            if (side.isGrey()) side.addGreyRows(out, (float) (guiScale / main.width), (float) (guiScale / main.height));
        }
        Draw.endQuads(out);
    }

    // The shader reads the screen as it was, and it can't do that while drawing to the same one
    private static void copyScreen(RenderTarget main) {
        screenCopy = Draw.matchSize(screenCopy, main, false);
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        Draw.copyColour(main, screenCopy);
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        main.bindWrite(true);
    }
}
