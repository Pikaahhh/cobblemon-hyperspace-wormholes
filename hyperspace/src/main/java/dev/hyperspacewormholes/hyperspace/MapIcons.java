package dev.hyperspacewormholes.hyperspace;

import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import java.lang.reflect.Method;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import net.fabricmc.fabric.api.client.networking.v1.*;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.*;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.apache.commons.lang3.reflect.FieldUtils;
import org.jetbrains.annotations.Nullable;

public class MapIcons {
    public static final ResourceLocation DISTORTION = Hyperspace.id("textures/map/distortion.png");
    private static final float ICON_SIZE = 1.125f;
    private static final float HOVERED_SIZE = ICON_SIZE * 1.25f;

    private static final Set<String> loggedHooks = ConcurrentHashMap.newKeySet();
    private static volatile List<MapDistortions.Mark> marks = List.of();
    private static boolean minimapFailed;
    private static Class<?> overMap;
    private static Method translate;

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(MapDistortions.Marks.TYPE, (payload, context) -> marks = List.copyOf(payload.marks()));
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> marks = List.of());
        if (FabricLoader.getInstance().isModLoaded("journeymap")) JourneyMapIcons.register();
    }

    public static void logHook(String hook) {
        if (loggedHooks.add(hook)) Hyperspace.LOGGER.debug("Map icons: {} hook is running", hook);
    }

    public static List<MapDistortions.Mark> marks(ResourceKey<Level> shown) {
        return Level.OVERWORLD.equals(shown) ? marks : List.of();
    }

    public static @Nullable MapDistortions.Mark under(double mouseX, double mouseY, double reach, ResourceKey<Level> shown,
                                            Function<BlockPos, double[]> screen) {
        MapDistortions.Mark closest = null;
        double closestDistance = reach * reach;
        for (MapDistortions.Mark mark : marks(shown)) {
            double[] screenPos = screen.apply(mark.pos());
            double distance = Mth.lengthSquared(screenPos[0] - mouseX, screenPos[1] - mouseY);
            if (distance > closestDistance) continue;
            closestDistance = distance;
            closest = mark;
        }
        return closest;
    }

    public static void drawWorldMap(GuiGraphics graphics, int mouseX, int mouseY, double cameraX, double cameraZ, double scale,
                                double screenScale, ResourceKey<Level> shown) {
        if (marks(shown).isEmpty()) return;
        Window window = Minecraft.getInstance().getWindow();
        double guiScale = screenScale > 0 ? screenScale : window.getGuiScale();
        Function<BlockPos, double[]> screen = pos -> new double[]{(window.getWidth() / 2 + (pos.getX() + 0.5 - cameraX) * scale) / guiScale,
                (window.getHeight() / 2 + (pos.getZ() + 0.5 - cameraZ) * scale) / guiScale};
        MapDistortions.Mark hovered = under(mouseX, mouseY, 10, shown, screen);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        for (MapDistortions.Mark mark : marks(shown)) {
            double[] screenPos = screen.apply(mark.pos());
            graphics.pose().pushPose();
            graphics.pose().translate((float) screenPos[0], (float) screenPos[1], 0);
            drawIcon(graphics, mark == hovered ? HOVERED_SIZE : ICON_SIZE);
            graphics.pose().popPose();
        }
        RenderSystem.disableBlend();
        if (hovered != null) HyperspaceCard.show(graphics, hovered, mouseX, mouseY);
    }

    private static void drawIcon(GuiGraphics graphics, float size) {
        graphics.pose().scale(size, size, 1);
        graphics.blit(DISTORTION, -8, -8, 0, 0, 16, 16, 16, 16);
    }

    // Xaero's Minimap has no way to add icons and this has to go through its private fields
    public static void drawMinimap(Object handler, GuiGraphics graphics, Vec3 renderPos, ResourceKey<Level> shown) {
        if (minimapFailed || marks(shown).isEmpty()) return;
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || !level.dimension().equals(shown)) return;
        try {
            if (overMap == null) lookUpMinimap();
            if (!overMap.isInstance(handler)) return;
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            PoseStack pose = graphics.pose();
            float size = (float) read(handler, "optionalScale") * 0.6f;
            double[] partial = (double[]) read(handler, "partialTranslate");
            Object[] args = {pose, read(handler, "specW"), read(handler, "specH"), read(handler, "halfViewW"), read(handler, "halfViewH"),
                    read(handler, "ps"), read(handler, "pc"), 0.0, 0.0, read(handler, "zoom"), read(handler, "circle"), partial};
            for (MapDistortions.Mark mark : marks(shown)) {
                args[7] = mark.pos().getX() + 0.5 - renderPos.x;
                args[8] = mark.pos().getZ() + 0.5 - renderPos.z;
                pose.pushPose();
                try {
                    if ((boolean) translate.invoke(null, args)) continue;
                    pose.translate(partial[0], partial[1], 0);
                    drawIcon(graphics, size);
                } finally {
                    pose.popPose();
                }
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            minimapFailed = true;
            Hyperspace.LOGGER.warn("Couldn't draw map icons on Xaero's Minimap, leaving them off", e);
        }
    }

    private static void lookUpMinimap() throws ReflectiveOperationException {
        overMap = Class.forName("xaero.hud.minimap.element.render.over.MinimapElementOverMapRendererHandler");
        translate = overMap.getMethod("translatePosition", PoseStack.class, int.class, int.class, int.class, int.class,
                double.class, double.class, double.class, double.class, double.class, boolean.class, double[].class);
    }

    private static Object read(Object handler, String field) throws IllegalAccessException {
        return FieldUtils.readField(handler, field, true);
    }
}
