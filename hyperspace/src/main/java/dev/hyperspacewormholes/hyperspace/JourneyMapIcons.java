package dev.hyperspacewormholes.hyperspace;

import java.lang.reflect.*;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.common.NeoForge;
import org.apache.commons.lang3.reflect.*;

public class JourneyMapIcons {
    private static final String API = "journeymap.api.v2.client.";
    private static final int CHECK_TICKS = 20;

    private static boolean failed;
    private static Object api;
    private static Object lastShown;
    private static Object firstOverlay;
    private static Class<?> fullscreenClass;
    private static MapDistortions.Mark hovered;
    private static int ticks;

    static void register() {
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> tick(Minecraft.getInstance()));
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Init.Post event) -> {
            if (fullscreenClass != null && fullscreenClass.isInstance(event.getScreen())) hovered = null;
        });
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Render.Post event) -> {
            if (hovered == null || !fullscreenClass.isInstance(event.getScreen())) return;
            HyperspaceCard.show(event.getGuiGraphics(), hovered, event.getMouseX(), event.getMouseY());
        });
    }

    private static void tick(Minecraft minecraft) {
        if (failed) return;
        try {
            if (minecraft.level == null) {
                if (lastShown != null) MethodUtils.invokeMethod(api, "removeAll", Hyperspace.MOD_ID);
                firstOverlay = null;
                lastShown = null;
                return;
            }
            List<Object> current = List.of(MapIcons.marks(Level.OVERWORLD), minecraft.level);
            boolean dropped = hasDroppedIcons();
            if (current.equals(lastShown) && !dropped) return;
            if (api == null) findJourneyMap();
            lastShown = current;
            MethodUtils.invokeMethod(api, "removeAll", Hyperspace.MOD_ID);
            firstOverlay = null;
            hovered = null;
            for (MapDistortions.Mark mark : MapIcons.marks(Level.OVERWORLD)) showIcon(mark);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            failed = true;
            Hyperspace.LOGGER.warn("Couldn't put map icons on JourneyMap, leaving them off", e);
        }
    }

    // JourneyMap can drop our icons. If the first one is gone, put them all back
    private static boolean hasDroppedIcons() throws ReflectiveOperationException {
        if (firstOverlay == null) return false;
        ticks++;
        return ticks % CHECK_TICKS == 0 && !(boolean) MethodUtils.invokeMethod(api, "exists", firstOverlay);
    }

    private static void findJourneyMap() throws ReflectiveOperationException {
        api = Class.forName("journeymap.api.client.impl.ClientAPI").getField("INSTANCE").get(null);
        try {
            fullscreenClass = Class.forName("journeymap.client.ui.fullscreen.Fullscreen");
        } catch (ClassNotFoundException e) {
            fullscreenClass = null;
        }
    }

    private static void showIcon(MapDistortions.Mark mark) throws ReflectiveOperationException {
        Object icon = ConstructorUtils.invokeConstructor(Class.forName(API + "model.MapImage"), MapIcons.DISTORTION, 16, 16);
        MethodUtils.invokeMethod(icon, "centerAnchors");
        Object overlay = ConstructorUtils.invokeConstructor(Class.forName(API + "display.MarkerOverlay"),
                Hyperspace.MOD_ID, mark.pos(), icon);
        MethodUtils.invokeMethod(overlay, "setDimension", Level.OVERWORLD);
        if (fullscreenClass == null) {
            MethodUtils.invokeMethod(overlay, "setTitle", Component.translatable("distortion.hyperspace_wormholes.label",
                    Distortions.formatStars(mark.stars())).getString() + "\n" + Distortions.formatTypes(mark.types()).getString());
        } else {
            Class<?> listener = Class.forName(API + "display.IOverlayListener");
            Object hover = Proxy.newProxyInstance(listener.getClassLoader(), new Class<?>[]{listener},
                    (proxy, method, args) -> onOverlayEvent(mark, proxy, method, args));
            MethodUtils.invokeMethod(overlay, "setOverlayListener", hover);
        }
        MethodUtils.invokeMethod(overlay, "setDisplayOrder", 100);
        MethodUtils.invokeMethod(api, "show", overlay);
        if (firstOverlay == null) firstOverlay = overlay;
    }

    private static Object onOverlayEvent(MapDistortions.Mark mark, Object proxy, Method method, Object[] arguments) throws Throwable {
        switch (method.getName()) {
            case "onMouseMove" -> hovered = mark;
            case "onMouseOut", "onDeactivate" -> {
                if (hovered == mark) hovered = null;
            }
            case "equals" -> {
                return proxy == arguments[0];
            }
            case "hashCode" -> {
                return System.identityHashCode(proxy);
            }
            case "toString" -> {
                return "hyperspace_wormholes distortion listener";
            }
            default -> {
                if (method.isDefault()) return InvocationHandler.invokeDefault(proxy, method, arguments);
            }
        }
        return null;
    }
}
