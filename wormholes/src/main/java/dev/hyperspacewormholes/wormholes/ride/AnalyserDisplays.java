package dev.hyperspacewormholes.wormholes.ride;

import com.mojang.math.*;
import java.util.List;
import net.minecraft.core.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Brightness;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.*;
import org.joml.Quaternionf;
import org.joml.Vector3f;

final class AnalyserDisplays {
    private static final String CONTENTS_TAG = "hyperspace_wormholes_cloning";
    private static final String COOLDOWN_TAG = "hyperspace_wormholes_cooldown";
    private static final float ITEM_SCALE = 0.875f;
    private static final double ITEM_SPACING = 0.035;
    private static final double TRAY_HEIGHT = 6 / 16.0 + 0.02;
    // Puts the timer in the middle of the monitor's screen, which is a bit further in than the edge of the block.
    // Minecraft draws text at 0.025 blocks per pixel
    private static final float TIMER_SCALE = 0.6f;
    private static final double TIMER_OFFSET = 0.5 - 1.6 / 16;
    private static final double TIMER_CENTRE_Y = 11.5 * 0.025;
    private static final double SCREEN_CENTRE_Y = 10 / 16.0;

    static void showContents(ServerLevel level, BlockPos pos, AnalyserData.MachineContents contents) {
        removeContents(level, pos);
        float yaw = level.getBlockState(pos).getValue(BlockStateProperties.HORIZONTAL_FACING).getOpposite().toYRot();
        Vec3 itemPos = Vec3.atBottomCenterOf(pos).add(0, TRAY_HEIGHT, 0);
        for (ItemStack item : List.of(contents.core, contents.partner)) {
            if (item.isEmpty()) continue;
            Display.ItemDisplay display = new Display.ItemDisplay(EntityType.ITEM_DISPLAY, level);
            display.setItemStack(item.copy());
            spawnDisplay(level, display, itemPos, yaw, Axis.XP.rotationDegrees(-90), ITEM_SCALE, CONTENTS_TAG);
            itemPos = itemPos.add(0, ITEM_SPACING, 0);
        }
    }

    static void removeContents(ServerLevel level, BlockPos pos) {
        findDisplays(level, pos, CONTENTS_TAG).forEach(Entity::discard);
    }

    static void showError(ServerLevel level, BlockPos monitorPos, Direction screenSide, long ticksLeft) {
        long seconds = (ticksLeft + 19) / 20;
        Component text = Component.literal("Error\n" + seconds / 60 + ":" + String.format("%02d", seconds % 60));
        List<Display> displays = findDisplays(level, monitorPos, COOLDOWN_TAG);
        if (displays.size() == 2 && displays.stream().anyMatch(display -> display instanceof Display.TextDisplay)) {
            for (Display display : displays) {
                if (display instanceof Display.TextDisplay timer) timer.setText(text);
            }
            return;
        }
        displays.forEach(Entity::discard);
        spawnErrorScreen(level, monitorPos, screenSide, text);
    }

    static void removeError(ServerLevel level, BlockPos monitorPos) {
        findDisplays(level, monitorPos, COOLDOWN_TAG).forEach(Entity::discard);
    }

    private static List<Display> findDisplays(ServerLevel level, BlockPos pos, String tag) {
        return level.getEntitiesOfClass(Display.class, new AABB(pos), display -> display.getTags().contains(tag));
    }

    private static void spawnErrorScreen(ServerLevel level, BlockPos monitorPos, Direction screenSide, Component text) {
        Vec3 centre = Vec3.atCenterOf(monitorPos);
        Display.ItemDisplay errorScreen = new Display.ItemDisplay(EntityType.ITEM_DISPLAY, level);
        errorScreen.setItemStack(new ItemStack(ItemAnalyser.ERROR_SCREEN.get()));
        errorScreen.setBrightnessOverride(Brightness.FULL_BRIGHT);
        spawnDisplay(level, errorScreen, centre, screenSide.toYRot(), new Quaternionf(), 1f, COOLDOWN_TAG);

        Display.TextDisplay timer = new Display.TextDisplay(EntityType.TEXT_DISPLAY, level);
        timer.setText(text);
        timer.setBackgroundColor(0);
        timer.setBrightnessOverride(Brightness.FULL_BRIGHT);
        Vec3 timerPos = centre.add(Vec3.atLowerCornerOf(screenSide.getNormal()).scale(TIMER_OFFSET))
                .add(0, SCREEN_CENTRE_Y - 0.5 - TIMER_CENTRE_Y * TIMER_SCALE, 0);
        spawnDisplay(level, timer, timerPos, screenSide.toYRot(), new Quaternionf(), TIMER_SCALE, COOLDOWN_TAG);
    }

    private static void spawnDisplay(ServerLevel level, Display display, Vec3 pos, float yaw, Quaternionf rotation,
                                     float scale, String tag) {
        display.moveTo(pos.x, pos.y, pos.z, yaw, 0);
        display.setTransformation(new Transformation(new Vector3f(), rotation, new Vector3f(scale), new Quaternionf()));
        display.addTag(tag);
        level.addFreshEntity(display);
    }
}
