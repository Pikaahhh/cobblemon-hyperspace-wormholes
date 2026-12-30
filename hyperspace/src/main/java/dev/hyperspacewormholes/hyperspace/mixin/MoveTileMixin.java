package dev.hyperspacewormholes.hyperspace.mixin;

import com.cobblemon.mod.common.battles.InBattleMove;
import com.cobblemon.mod.common.client.CobblemonResources;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import dev.hyperspacewormholes.hyperspace.MoveNames;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.*;
import net.minecraft.network.chat.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "com.cobblemon.mod.common.client.gui.battle.subscreen.BattleMoveSelection$MoveTile")
public class MoveTileMixin {
    @Shadow(remap = false) @Final private InBattleMove move;

    @WrapOperation(method = "render", require = 0, at = @At(value = "INVOKE", ordinal = 0,
            target = "Lcom/cobblemon/mod/common/client/render/RenderHelperKt;drawScaledText$default(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/resources/ResourceLocation;Lnet/minecraft/network/chat/MutableComponent;Ljava/lang/Number;Ljava/lang/Number;FLjava/lang/Number;IIZZLjava/lang/Integer;Ljava/lang/Integer;ILjava/lang/Object;)V"))
    private void hyperspace_wormholes$fitName(GuiGraphics graphics, ResourceLocation font, MutableComponent text, Number x,
                                              Number y, float scale, Number opacity, int maxWidth, int colour, boolean centred,
                                              boolean shadow, Integer mouseX, Integer mouseY, int defaults, Object marker,
                                              Operation<Void> original) {
        Font renderer = Minecraft.getInstance().font;
        MutableComponent pp = Component.literal(move.getPp() + "/" + move.getMaxpp())
                .withStyle(style -> style.withBold(true).withFont(CobblemonResources.INSTANCE.getDEFAULT_LARGE()));
        // Keep the second line away from the PP and inside the coloured part
        int secondWidth = Math.min(72 - renderer.width(pp) / 2, 44) - 14;
        int alpha = Mth.clamp((int) (opacity.floatValue() * 255), 5, 255);
        MoveNames.draw(graphics, renderer, text.withStyle(style -> style.withFont(font)), x.floatValue() - 3, y.floatValue(),
                74, secondWidth, alpha << 24 | 0xFFFFFF);
    }
}
