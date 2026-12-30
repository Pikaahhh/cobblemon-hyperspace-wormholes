package dev.hyperspacewormholes.hyperspace;

import dev.diorama.Projection;
import dev.diorama.api.*;
import dev.diorama.render.MapViewport;
import dev.hyperspacewormholes.wormholes.ride.UltraZones;
import java.util.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

public final class DioramaIcons implements DioramaAddon {
    private static final ResourceId ICON = ResourceId.of(Hyperspace.MOD_ID, "distortion");
    private static final int HOVER_DISTANCE = 10;
    private static @Nullable MapViewport.View drawnMap;
    private MapLayer layer;
    private List<Object> lastShown = List.of();
    private @Nullable Handle hiddenMinimap;

    @Override
    public void onReady(DioramaApi api) {
        layer = api.openLayer("distortions");
        ClientTickEvents.END_CLIENT_TICK.register(minecraft -> {
            updateMinimap(api);
            updateIcons(api);
        });
        ScreenEvents.AFTER_INIT.register((minecraft, screen, width, height) -> ScreenEvents.afterRender(screen).register(
                (shown, graphics, mouseX, mouseY, partialTick) -> drawCard(graphics, mouseX, mouseY)));
    }

    private void updateMinimap(DioramaApi api) {
        Level level = Minecraft.getInstance().level;
        boolean inUltraSpace = level != null && UltraZones.isUltraSpace(level);
        if (inUltraSpace && hiddenMinimap == null) {
            hiddenMinimap = api.hud().hide(Set.of(Hud.Part.MINIMAP));
        } else if (!inUltraSpace && hiddenMinimap != null) {
            hiddenMinimap.close();
            hiddenMinimap = null;
        }
    }

    // Diorama clears our icons when you change worlds
    private void updateIcons(DioramaApi api) {
        List<Object> shown = List.of(MapIcons.marks(Level.OVERWORLD), api.world());
        if (shown.equals(lastShown)) return;
        lastShown = shown;
        LayerContent.Builder icons = LayerContent.builder();
        for (MapDistortions.Mark mark : MapIcons.marks(Level.OVERWORLD)) {
            BlockPos pos = mark.pos();
            icons.add(Marker.builder(DimensionId.OVERWORLD, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5)
                    .icon(ICON).build());
        }
        layer.replace(icons.build());
    }

    public static void onMapDrawn(MapViewport.View map) {
        drawnMap = map;
    }

    // Has to wait for Diorama's buttons or they end up on top of the card
    private static void drawCard(GuiGraphics graphics, int mouseX, int mouseY) {
        if (drawnMap == null) return;
        MapViewport.View map = drawnMap;
        drawnMap = null;
        MapDistortions.Mark hovered = MapIcons.under(mouseX, mouseY, HOVER_DISTANCE, Level.OVERWORLD, pos -> {
            double u = Projection.u(pos.getX() + 0.5, pos.getZ() + 0.5);
            double v = Projection.v(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
            return new double[]{map.screenX(u, v), map.screenY(u, v)};
        });
        if (hovered != null) HyperspaceCard.show(graphics, hovered, mouseX, mouseY);
    }
}
