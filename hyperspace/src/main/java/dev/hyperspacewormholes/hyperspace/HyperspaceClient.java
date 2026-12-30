package dev.hyperspacewormholes.hyperspace;

import com.cobblemon.mod.common.client.tooltips.*;
import dev.hyperspacewormholes.Packets;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FastColor;
import net.minecraft.world.item.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

public class HyperspaceClient {
    public static void init(IEventBus modBus) {
        HyperspaceMusic.register();
        HyperspaceSky.register(modBus);
        HyperspaceGrey.register(modBus);
        HyperspaceEdge.register(modBus);
        IrisOff.register();
        QuickBattleTargeting.register(modBus);
        TasksHud.register();
        HoopaFeedClient.register();
        HoopaClip.register();
        HoopaTracks.register();
        HoopaGlitch.register();
        MapIcons.register();
        registerEntities(modBus);
        registerHiddenBosses();
        registerTooltips();
        registerDonutModel(modBus);
    }

    private static void registerEntities(IEventBus modBus) {
        modBus.addListener((EntityRenderersEvent.RegisterRenderers event) -> {
            event.registerEntityRenderer(FloatingBalls.TYPE.get(), FloatingBallRenderer::new);
            event.registerEntityRenderer(FloatingBalls.GOLDEN.get(), FloatingBallRenderer::new);
            event.registerEntityRenderer(Rift.TYPE.get(), RiftRenderer::new);
        });
        RiftRenderer.register();
        FloatingBall.clientDelegate = BallPose::new;
        FloatingBall.canSeeBall = ball -> ball.belongsTo(Minecraft.getInstance().player);
    }

    private static void registerHiddenBosses() {
        Packets.onClient(OtherPlayersLegendaries.HiddenBossesPacket.TYPE, payload -> {
            OtherPlayersLegendaries.hiddenIds.clear();
            OtherPlayersLegendaries.hiddenIds.addAll(payload.ids());
        });
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingIn event) -> OtherPlayersLegendaries.hiddenIds.clear());
    }

    private static void registerTooltips() {
        TooltipManager.INSTANCE.registerTooltipGenerator(new TooltipGenerator() {
            @Override
            public List<Component> generateAdditionalTooltip(ItemStack stack, List<Component> lines) {
                return DonutTooltips.getBerryTooltip(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
            }
        });
        NeoForge.EVENT_BUS.addListener((ItemTooltipEvent event) -> {
            Item item = event.getItemStack().getItem();
            if (!ModItems.HYPERSPACE_BERRIES.containsValue(item)) return;
            String berry = BuiltInRegistries.ITEM.getKey(item).getPath().replaceFirst("hyperspace_", "");
            event.getToolTip().add(Math.min(1, event.getToolTip().size()),
                    Component.translatable("item.cobblemon." + berry + ".tooltip").withStyle(ChatFormatting.GRAY));
        });
    }

    private static void registerDonutModel(IEventBus modBus) {
        modBus.addListener((FMLClientSetupEvent event) -> event.enqueueWork(() -> {
            ItemProperties.register(ModItems.DONUT.get(), Hyperspace.id("icing"),
                    (stack, level, entity, seed) -> DonutItem.getIcing(stack) / 100f);
            ItemProperties.register(ModItems.DONUT.get(), Hyperspace.id("sprinkles"),
                    (stack, level, entity, seed) -> DonutItem.getSprinkleColour(stack) >= 0 ? 1 : 0);
        }));
        // Plain donuts have no icing layer, which moves their sprinkles down one
        modBus.addListener((RegisterColorHandlersEvent.Item event) -> event.register((stack, layer) -> {
            int sprinkles = DonutItem.getSprinkleColour(stack);
            int sprinkleLayer = DonutItem.getIcing(stack) == 0 ? 1 : 2;
            if (sprinkles >= 0 && layer == sprinkleLayer) return FastColor.ARGB32.opaque(sprinkles);
            return -1;
        }, ModItems.DONUT.get()));
    }
}
