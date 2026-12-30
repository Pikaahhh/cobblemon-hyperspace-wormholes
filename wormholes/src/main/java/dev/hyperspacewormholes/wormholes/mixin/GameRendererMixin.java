package dev.hyperspacewormholes.wormholes.mixin;

import com.cobblemon.mod.common.client.gui.battle.BattleGUI;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.hyperspacewormholes.wormholes.client.*;
import dev.hyperspacewormholes.wormholes.client.battlecamera.BattleCamera;
import dev.hyperspacewormholes.wormholes.client.cinematic.Cinematics;
import dev.hyperspacewormholes.wormholes.client.render.WarpWhite;
import net.minecraft.client.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Unique private static final float hyperspace_wormholes$OVER_HUD = 3000;

    @Inject(method = "getFov", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$fov(Camera camera, float partialTick, boolean world,
                                          CallbackInfoReturnable<Double> cir) {
        if (!world) return;
        double[] view = Cinematics.camera(partialTick);
        BattleCamera.Shot shot = BattleCamera.lastShot();
        if (RideClient.isActive()) cir.setReturnValue((double) RideCamera.getFov(partialTick));
        else if (view != null) cir.setReturnValue(view[6]);
        else if (shot != null) cir.setReturnValue((double) shot.fov());
    }

    @Inject(method = {"bobHurt", "bobView"}, at = @At("HEAD"), cancellable = true, require = 2)
    private void hyperspace_wormholes$noWobble(CallbackInfo ci) {
        if (Cinematics.isPlaying() || BattleCamera.lastShot() != null) ci.cancel();
    }

    @Inject(method = "renderItemInHand", at = @At("HEAD"), cancellable = true, require = 0)
    private void hyperspace_wormholes$noHand(CallbackInfo ci) {
        if (BattleCamera.isActive()) ci.cancel();
    }

    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void hyperspace_wormholes$cinematicNoWarp(CallbackInfo ci) {
        if (!Cinematics.isPlaying()) return;
        LocalPlayer player = Minecraft.getInstance().player;
        player.spinningEffectIntensity = 0;
        player.oSpinningEffectIntensity = 0;
    }

    @WrapOperation(method = "render",
            at = @At(value = "INVOKE",
            target = "Lnet/neoforged/neoforge/client/ClientHooks;drawScreen(Lnet/minecraft/client/gui/screens/Screen;Lnet/minecraft/client/gui/GuiGraphics;IIF)V"))
    private void hyperspace_wormholes$hideBattleScreen(Screen screen, GuiGraphics graphics, int mouseX, int mouseY,
                                                       float delta, Operation<Void> original) {
        if (!(screen instanceof BattleGUI) || !BossTransition.hidesUi()) original.call(screen, graphics, mouseX, mouseY, delta);
    }

    @Inject(method = "render",
            at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/Gui;render(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/DeltaTracker;)V",
            shift = At.Shift.AFTER))
    private void hyperspace_wormholes$flashUnderScreens(CallbackInfo ci, @Local(argsOnly = true) DeltaTracker delta,
                                                        @Local GuiGraphics graphics) {
        if (hyperspace_wormholes$screenOpen()) hyperspace_wormholes$flash(graphics, delta, 0);
    }

    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;flush()V"))
    private void hyperspace_wormholes$drawOver(CallbackInfo ci, @Local(argsOnly = true) DeltaTracker delta,
                                               @Local GuiGraphics graphics) {
        if (!hyperspace_wormholes$screenOpen()) hyperspace_wormholes$flash(graphics, delta, hyperspace_wormholes$OVER_HUD);
        BossTransition.draw(graphics, delta);
    }

    @Unique
    private static boolean hyperspace_wormholes$screenOpen() {
        Screen screen = Minecraft.getInstance().screen;
        return screen != null && !(screen instanceof ReceivingLevelScreen);
    }

    @Unique
    private static void hyperspace_wormholes$flash(GuiGraphics graphics, DeltaTracker delta, float z) {
        float partialTick = delta.getGameTimeDeltaPartialTick(false);
        PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.translate(0, 0, z);
        if (RideClient.isActive() && WarpWhite.swelling(partialTick)) hyperspace_wormholes$drawWhite(graphics, partialTick);
        float flash = RideClient.getFlash(partialTick);
        if (flash > 0.001f) {
            int alpha = (int) (Mth.clamp(flash, 0f, 1f) * 255);
            graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), alpha << 24 | 0xFFFFFF);
        }
        pose.popPose();
    }

    @Unique
    private static void hyperspace_wormholes$drawWhite(GuiGraphics graphics, float partialTick) {
        float scale = 1f / (float) Minecraft.getInstance().getWindow().getGuiScale();
        int x = WarpWhite.middleX();
        int y = WarpWhite.middleY();
        int cell = WarpWhite.cellPixels();
        PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.scale(scale, scale, 1f);
        WarpWhite.draw((x0, y0, x1, y1, part) -> graphics.fill(x + x0 * cell, y - y1 * cell, x + x1 * cell, y - y0 * cell,
                WarpWhite.colour(part)), partialTick);
        pose.popPose();
    }
}
