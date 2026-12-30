package dev.hyperspacewormholes.hyperspace;

import com.cobblemon.mod.common.client.settings.ServerSettings;
import com.cobblemon.mod.common.client.tooltips.*;
import java.util.List;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.networking.v1.*;
import net.fabricmc.fabric.api.client.rendering.v1.*;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FastColor;
import net.minecraft.world.item.ItemStack;

public class HyperspaceClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        HyperspaceMusic.register();
        HyperspaceSky.register();
        HyperspaceGrey.register();
        HyperspaceEdge.register();
        IrisOff.register();
        QuickBattleTargeting.register();
        TasksHud.register();
        HoopaFeedClient.register();
        HoopaClip.register();
        HoopaTracks.register();
        HoopaGlitch.register();
        MapIcons.register();
        registerEntities();
        registerHiddenBosses();
        registerTooltips();
        registerDonutModel();
        ClientPlayConnectionEvents.INIT.register((handler, client) -> {
            LevelScaling.raiseLevelCap();
            int maxLevel = Math.max(ServerSettings.INSTANCE.getMaxPokemonLevel(), LevelScaling.MAX_LEVEL);
            ServerSettings.INSTANCE.setMaxPokemonLevel(maxLevel);
        });
    }

    private static void registerEntities() {
        EntityRendererRegistry.register(FloatingBalls.TYPE, FloatingBallRenderer::new);
        EntityRendererRegistry.register(FloatingBalls.GOLDEN, FloatingBallRenderer::new);
        EntityRendererRegistry.register(Rift.TYPE, RiftRenderer::new);
        RiftRenderer.register();
        FloatingBall.clientDelegate = BallPose::new;
        FloatingBall.canSeeBall = ball -> ball.belongsTo(Minecraft.getInstance().player);
    }

    private static void registerHiddenBosses() {
        ClientPlayNetworking.registerGlobalReceiver(OtherPlayersLegendaries.HiddenBossesPacket.TYPE, (payload, context) -> {
            OtherPlayersLegendaries.hiddenIds.clear();
            OtherPlayersLegendaries.hiddenIds.addAll(payload.ids());
        });
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> OtherPlayersLegendaries.hiddenIds.clear());
    }

    private static void registerTooltips() {
        TooltipManager.INSTANCE.registerTooltipGenerator(new TooltipGenerator() {
            @Override
            public List<Component> generateAdditionalTooltip(ItemStack stack, List<Component> lines) {
                return DonutTooltips.getBerryTooltip(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
            }
        });
        ItemTooltipCallback.EVENT.register((stack, context, type, lines) -> {
            if (!ModItems.HYPERSPACE_BERRIES.containsValue(stack.getItem())) return;
            String berry = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().replaceFirst("hyperspace_", "");
            lines.add(Math.min(1, lines.size()),
                    Component.translatable("item.cobblemon." + berry + ".tooltip").withStyle(ChatFormatting.GRAY));
        });
    }

    private static void registerDonutModel() {
        ItemProperties.register(ModItems.DONUT, Hyperspace.id("icing"),
                (stack, level, entity, seed) -> DonutItem.getIcing(stack) / 100f);
        ItemProperties.register(ModItems.DONUT, Hyperspace.id("sprinkles"),
                (stack, level, entity, seed) -> DonutItem.getSprinkleColour(stack) >= 0 ? 1 : 0);
        // Plain donuts have no icing layer, which moves their sprinkles down one
        ColorProviderRegistry.ITEM.register((stack, layer) -> {
            int sprinkles = DonutItem.getSprinkleColour(stack);
            int sprinkleLayer = DonutItem.getIcing(stack) == 0 ? 1 : 2;
            if (sprinkles >= 0 && layer == sprinkleLayer) return FastColor.ARGB32.opaque(sprinkles);
            return -1;
        }, ModItems.DONUT);
    }
}
