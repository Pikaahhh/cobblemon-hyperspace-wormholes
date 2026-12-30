package dev.hyperspacewormholes.hyperspace;

import static dev.hyperspacewormholes.hyperspace.HoopaRings.FLAT;
import static dev.hyperspacewormholes.hyperspace.HoopaRings.INNER_WIDTH;
import static dev.hyperspacewormholes.hyperspace.HoopaRings.OUTER_WIDTH;
import static dev.hyperspacewormholes.hyperspace.HoopaRings.RING_YELLOW;
import static dev.hyperspacewormholes.hyperspace.HoopaRings.createDust;
import static dev.hyperspacewormholes.hyperspace.HoopaRings.createRing;
import static dev.hyperspacewormholes.hyperspace.HoopaRings.resizeRing;
import static dev.hyperspacewormholes.hyperspace.HoopaRings.sendClip;
import static dev.hyperspacewormholes.hyperspace.HoopaRings.setItem;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.hyperspacewormholes.hyperspace.HoopaBody.Wrist;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.*;
import net.minecraft.world.entity.Display;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;

// The giant ring above the island that Hoopa comes and goes through. Clients don't draw the part of Hoopa that's still
// above it
final class HoopaSkyRing {
    static final float THROWN_PIXELS = 8;
    static final int CLOSE_TICKS = 8;
    static final int RETURN_TICKS = 12;
    private static final int FLIGHT_TICKS = 9;
    private static final int OPEN_TICKS = 9;
    private static final double HEIGHT_PIXELS = 160;
    private static final double OPEN_PIXELS = 96;
    private static final double HIDE_CLIP_HEIGHT = 100;
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final Vec3 DOWN = new Vec3(0, -1, 0);

    private static final Wrist THROW_WRIST = new Wrist(new Vec3(-45.99, 43.85, 12.40), new Vec3(-0.555, 0.790, 0.262),
            new Quaternionf(-0.5443f, -0.2700f, 0.1202f, 0.7851f));
    private static final Wrist CATCH_WRIST = new Wrist(new Vec3(-44.67, 36.53, 19.12), new Vec3(-0.559, 0.532, 0.636),
            new Quaternionf(-0.3438f, -0.2524f, 0.1597f, 0.8903f));

    private final HoopaSpots spots;
    private final PokemonEntity hoopa;
    private final Vec3 pos;
    private @Nullable Display.ItemDisplay display;
    private boolean hoopaHidden;
    private boolean closedForGood;

    HoopaSkyRing(HoopaSpots spots, PokemonEntity hoopa) {
        this.spots = spots;
        this.hoopa = hoopa;
        pos = spots.hoopaPos.add(0, HEIGHT_PIXELS * HoopaBody.getScale(hoopa), 0);
    }

    private float getThrownSize() {
        return (float) (THROWN_PIXELS * HoopaBody.getScale(hoopa));
    }

    private float getClosedScale() {
        return getThrownSize() / OUTER_WIDTH;
    }

    private float getOpenScale() {
        return (float) (OPEN_PIXELS * HoopaBody.getScale(hoopa) / INNER_WIDTH);
    }

    void hideHoopa() {
        hoopaHidden = true;
        sendClip(spots.level, hoopa, pos.add(0, HIDE_CLIP_HEIGHT, 0), UP, true);
    }

    boolean isHoopaHidden() {
        return hoopaHidden;
    }

    void clipHoopa(boolean enabled) {
        hoopaHidden = false;
        sendClip(spots.level, hoopa, pos, DOWN, enabled);
    }

    void open() {
        display = createRing(spots.level, pos, spots.yaw, getClosedScale(), 8, HoopaEvent.TAG);
        spots.level.sendParticles(ParticleTypes.END_ROD, pos.x, pos.y, pos.z, 40, 1.5, 0.3, 1.5, 0.15);
        spots.level.sendParticles(createDust(RING_YELLOW, 2f), pos.x, pos.y, pos.z, 40, 2, 0.3, 2, 0);
        playSound(SoundEvents.BEACON_ACTIVATE, 3f, 0.7f);
        playSound(SoundEvents.AMETHYST_BLOCK_RESONATE, 3f, 0.6f);
    }

    void grow(int ticks) {
        resizeRing(display, getClosedScale(), getOpenScale(), ticks, true);
    }

    void fill() {
        setItem(display, ModItems.HOOPA_PORTAL.get());
        spots.level.sendParticles(ParticleTypes.REVERSE_PORTAL, pos.x, pos.y, pos.z, 120, 4, 0.5, 4, 0.3);
        playSound(SoundEvents.BEACON_POWER_SELECT, 3f, 0.8f);
    }

    void flyToHoopa() {
        clipHoopa(false);
        float yaw = hoopa.getYRot();
        Vec3 handPos = HoopaBody.getHandPos(hoopa, spots.hoopaPos, yaw, CATCH_WRIST.pos());
        RingFlight flight = createFlight(pos, handPos, yaw, CATCH_WRIST, RETURN_TICKS, true);
        shrink(() -> {
            if (closedForGood) return;
            flight.start(spots.level, 1, () -> {});
            HoopaRings.playSound(spots.level, pos, SoundEvents.TRIDENT_RETURN, 1f, 1.3f);
        });
        playSound(SoundEvents.BEACON_DEACTIVATE, 3f, 0.8f);
    }

    void throwFromHoopa() {
        float yaw = hoopa.getYRot();
        Vec3 handPos = HoopaBody.getHandPos(hoopa, hoopa.position(), yaw, THROW_WRIST.pos());
        createFlight(handPos, pos, yaw, THROW_WRIST, FLIGHT_TICKS, false).start(spots.level, 1, () -> {
            if (closedForGood) return;
            open();
            grow(OPEN_TICKS);
            Display.ItemDisplay ring = display;
            Scenes.runLater(OPEN_TICKS, () -> setItem(ring, ModItems.HOOPA_PORTAL.get()));
        });
        HoopaRings.playSound(spots.level, handPos, SoundEvents.TRIDENT_THROW.value(), 1f, 1.3f);
    }

    private RingFlight createFlight(Vec3 from, Vec3 to, float yaw, Wrist wrist, int ticks, boolean returning) {
        return new RingFlight(from, to, yaw, wrist, HoopaBody.rotateByYaw(yaw, FLAT), getThrownSize(), ticks, returning);
    }

    void close() {
        closedForGood = true;
        if (display != null) shrink(() -> {});
    }

    private void shrink(Runnable onDone) {
        Display.ItemDisplay ring = display;
        display = null;
        setItem(ring, ModItems.HOOPA_PORTAL_CLOSED.get());
        resizeRing(ring, getOpenScale(), getClosedScale(), CLOSE_TICKS, false);
        Scenes.runLater(CLOSE_TICKS, () -> {
            Scenes.remove(ring);
            onDone.run();
        });
    }

    void remove() {
        closedForGood = true;
        Scenes.remove(display);
    }

    void playSound(SoundEvent sound, float volume, float pitch) {
        spots.playSound(pos, sound, volume, pitch);
    }
}
