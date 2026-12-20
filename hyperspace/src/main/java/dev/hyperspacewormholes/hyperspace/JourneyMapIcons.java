package dev.hyperspacewormholes.hyperspace;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Puts the map icons (MapIcons) on JourneyMap's minimap and fullscreen map as marker overlays: a distortion icon at
 * each spatial distortion in the Overworld. Hovering one on the fullscreen map shows its card (HyperspaceCard), or just its
 * stars and types as the marker's title if JourneyMap's fullscreen class can't be found. Display only; the markers are put
 * up again when the list changes, on a new world and whenever JourneyMap has dropped them (checked every second).
 * It all goes through JourneyMap's client API by reflection (journeymap.api.client.impl.ClientAPI.INSTANCE, which takes
 * overlays from any mod id), so JourneyMap isn't needed to build or run.
 */
public final class JourneyMapIcons {
    private static final String IMPL = "journeymap.api.client.impl.ClientAPI";
    private static final String API = "journeymap.api.v2.client.";
    private static final String FULLSCREEN = "journeymap.client.ui.fullscreen.Fullscreen";
    private static final int CHECK_EVERY = 20;
    private static boolean failed;
    private static Object api;
    private static Method show, removeAll, exists, setDimension, setTitle, setOrder, setListener, centre;
    private static Constructor<?> marker, image;
    private static Class<?> listenerType, fullscreen;
    private static MapDistortions.Mark hovered;
    private static Object shownFor, probe;
    private static int ticks;

    private JourneyMapIcons() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> tick(Minecraft.getInstance()));
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Init.Post event) -> {
            if (fullscreen != null && fullscreen.isInstance(event.getScreen())) hovered = null;
        });
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Render.Post event) -> {
            if (hovered != null && fullscreen.isInstance(event.getScreen())) {
                HyperspaceCard.show(event.getGuiGraphics(), hovered, event.getMouseX(), event.getMouseY());
            }
        });
    }

    private static void tick(Minecraft minecraft) {
        if (failed) return;
        try {
            if (minecraft.level == null) {
                if (shownFor != null && api != null) removeAll.invoke(api, Hyperspace.MOD_ID);
                shownFor = probe = null;
                return;
            }
            List<Object> now = List.of(MapIcons.marks(Level.OVERWORLD), minecraft.level);
            boolean dropped = probe != null && ++ticks % CHECK_EVERY == 0 && !(Boolean) exists.invoke(api, probe);
            if (now.equals(shownFor) && !dropped) return;
            if (api == null) lookUp();
            shownFor = now;
            put();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            failed = true;
            Hyperspace.LOGGER.warn("Couldn't put map icons on JourneyMap; leaving them off", e);
        }
    }

    private static void put() throws ReflectiveOperationException {
        removeAll.invoke(api, Hyperspace.MOD_ID);
        probe = null;
        hovered = null;
        for (MapDistortions.Mark mark : MapIcons.marks(Level.OVERWORLD)) show(mark);
    }

    private static void show(MapDistortions.Mark mark) throws ReflectiveOperationException {
        Object icon = image.newInstance(MapIcons.DISTORTION, 16, 16);
        centre.invoke(icon);
        Object overlay = marker.newInstance(Hyperspace.MOD_ID, mark.pos(), icon);
        setDimension.invoke(overlay, Level.OVERWORLD);
        if (fullscreen == null) {
            setTitle.invoke(overlay, MapIcons.tooltip(mark).stream().map(Component::getString).collect(Collectors.joining("\n")));
        } else {
            setListener.invoke(overlay, Proxy.newProxyInstance(listenerType.getClassLoader(), new Class<?>[]{listenerType},
                    (proxy, method, args) -> listen(mark, proxy, method, args)));
        }
        setOrder.invoke(overlay, 100);
        show.invoke(api, overlay);
        if (probe == null) probe = overlay;
    }

    /** A marker's overlay listener. It only follows the mouse; clicks are left to the map. */
    private static Object listen(MapDistortions.Mark mark, Object proxy, Method method, Object[] args) throws Throwable {
        switch (method.getName()) {
            case "onMouseMove" -> hovered = mark;
            case "onMouseOut", "onDeactivate" -> {
                if (hovered == mark) hovered = null;
            }
            case "equals" -> {
                return proxy == args[0];
            }
            case "hashCode" -> {
                return System.identityHashCode(proxy);
            }
            case "toString" -> {
                return "hyperspace_wormholes distortion listener";
            }
            default -> {
                return method.isDefault() ? InvocationHandler.invokeDefault(proxy, method, args) : null;
            }
        }
        return null;
    }

    private static void lookUp() throws ReflectiveOperationException {
        api = Class.forName(IMPL).getField("INSTANCE").get(null);
        Class<?> clientApi = Class.forName(API + "IClientAPI");
        Class<?> displayable = Class.forName(API + "display.Displayable");
        Class<?> overlay = Class.forName(API + "display.Overlay");
        Class<?> markerType = Class.forName(API + "display.MarkerOverlay");
        Class<?> imageType = Class.forName(API + "model.MapImage");
        show = clientApi.getMethod("show", displayable);
        removeAll = clientApi.getMethod("removeAll", String.class);
        exists = clientApi.getMethod("exists", displayable);
        setDimension = overlay.getMethod("setDimension", ResourceKey.class);
        setTitle = overlay.getMethod("setTitle", String.class);
        setOrder = overlay.getMethod("setDisplayOrder", int.class);
        centre = imageType.getMethod("centerAnchors");
        listenerType = Class.forName(API + "display.IOverlayListener");
        setListener = overlay.getMethod("setOverlayListener", listenerType);
        try {
            fullscreen = Class.forName(FULLSCREEN);
        } catch (ClassNotFoundException e) {
            fullscreen = null;
        }
        marker = markerType.getConstructor(String.class, BlockPos.class, imageType);
        image = imageType.getConstructor(ResourceLocation.class, int.class, int.class);
    }
}
