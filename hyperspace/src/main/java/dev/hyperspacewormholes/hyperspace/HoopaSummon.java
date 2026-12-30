package dev.hyperspacewormholes.hyperspace;

import static dev.hyperspacewormholes.hyperspace.HoopaRings.FLAT;
import static dev.hyperspacewormholes.hyperspace.HoopaRings.INNER_WIDTH;
import static dev.hyperspacewormholes.hyperspace.HoopaRings.OUTER_WIDTH;
import static dev.hyperspacewormholes.hyperspace.HoopaRings.RING_YELLOW;
import static dev.hyperspacewormholes.hyperspace.HoopaRings.TAG;
import static dev.hyperspacewormholes.hyperspace.HoopaRings.createDust;
import static dev.hyperspacewormholes.hyperspace.HoopaRings.createRing;
import static dev.hyperspacewormholes.hyperspace.HoopaRings.playSound;
import static dev.hyperspacewormholes.hyperspace.HoopaRings.resizeRing;
import static dev.hyperspacewormholes.hyperspace.HoopaRings.sendClip;
import static dev.hyperspacewormholes.hyperspace.HoopaRings.setItem;
import static dev.hyperspacewormholes.hyperspace.HoopaRings.spawnParticles;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.hyperspacewormholes.hyperspace.HoopaRings.DisplayPosesPacket;
import dev.hyperspacewormholes.hyperspace.HoopaRings.PortalClipPacket;
import dev.hyperspacewormholes.wormholes.ride.StaticPokemon;
import java.util.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.core.particles.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.*;
import net.minecraft.world.entity.Display;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

final class HoopaSummon {
    private static final int OPEN_TICKS = 12;
    private static final int FILL_DELAY = 13;
    private static final int EMERGE_DELAY = 22;
    private static final int MIN_EMERGE_TICKS = 30;
    private static final int CRY_DELAY = 2;
    private static final int CLIP_OFF_DELAY = 3;
    private static final int CLOSE_DELAY = 16;
    private static final int SHRINK_TICKS = 12;
    private static final int MIN_FLIGHT_TICKS = 5, MAX_FLIGHT_TICKS = 30;
    private static final int MIN_RETURN_TICKS = 6, MAX_RETURN_TICKS = 18;
    private static final double DROP_SPEED = 0.2, RING_SPEED = 0.55, RETURN_SPEED = 1.1;
    private static final double START_HEIGHT = 0.3;
    private static final float RIM_RADIUS = 20.8f / 16;
    private static final Vec3 DOWN = new Vec3(0, -1, 0);

    private static final List<HoopaSummon> SUMMONS = new ArrayList<>();

    private final ServerLevel level;
    private final PokemonEntity summoned;
    private final HoopaLegendCall.RingThrow ring;
    private final Vec3 centre;
    private final Vec3 startPos, endPos;
    private final Vec3 hoopaPos;
    private final Vec3 ringStart;
    private final float yaw;
    private final float ringSize;
    private final float closedScale;
    private final float openScale;

    private final int arriveAt;
    private final int emergeAt;
    private final int outAt;
    private final int closeAt;
    private int homeAt = Integer.MAX_VALUE;
    private int returnBy; // 0 lets the ring take however long it needs
    private int age = -1;

    private @Nullable PokemonEntity hoopa;
    private Display.ItemDisplay portalDisplay;
    private Display.ItemDisplay returningRing;

    HoopaSummon(PokemonEntity hoopa, Vec3 hoopaPos, PokemonEntity summoned, HoopaLegendCall.RingThrow ring, Vec3 ringPos,
                Vec3 landingPos, float yaw) {
        level = (ServerLevel) hoopa.level();
        this.hoopa = hoopa;
        this.hoopaPos = hoopaPos;
        this.summoned = summoned;
        this.ring = ring;
        this.yaw = yaw;
        centre = ringPos;
        startPos = ringPos.add(0, START_HEIGHT, 0);
        endPos = landingPos;
        openScale = (float) (HoopaLegendCall.ringWidth / INNER_WIDTH);
        ringSize = (float) (HoopaSkyRing.THROWN_PIXELS * HoopaBody.getScale(hoopa));
        closedScale = ringSize / OUTER_WIDTH;
        ringStart = HoopaBody.getHandPos(hoopa, hoopaPos, hoopa.yBodyRot, ring.throwWrist().pos());

        int dropTicks = (int) Math.round(startPos.distanceTo(endPos) / DROP_SPEED);
        arriveAt = ring.throwAt() + getFlightTicks(ringStart, centre);
        emergeAt = arriveAt + OPEN_TICKS + EMERGE_DELAY;
        outAt = emergeAt + Math.max(MIN_EMERGE_TICKS, dropTicks);
        closeAt = outAt + CLOSE_DELAY;
        SUMMONS.add(this);
    }

    public static void register() {
        PayloadTypeRegistry.playS2C().register(PortalClipPacket.TYPE, PortalClipPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(DisplayPosesPacket.TYPE, DisplayPosesPacket.CODEC);
        Scenes.register();
        ServerTickEvents.END_SERVER_TICK.register(server -> SUMMONS.removeIf(HoopaSummon::tickUntilHome));
        Scenes.removeLeftovers(TAG);
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> SUMMONS.clear());
    }

    static int getFlightTicks(Vec3 from, Vec3 to) {
        return Mth.clamp((int) Math.round(from.distanceTo(to) / RING_SPEED), MIN_FLIGHT_TICKS, MAX_FLIGHT_TICKS);
    }

    private int getReturnTicks(Vec3 hand) {
        return Mth.clamp((int) Math.round(centre.distanceTo(hand) / RETURN_SPEED), MIN_RETURN_TICKS, MAX_RETURN_TICKS);
    }

    boolean isOut() {
        return age >= outAt;
    }

    int getReturnTick() {
        Vec3 hand = HoopaBody.getHandPos(hoopa, hoopaPos, hoopa.yBodyRot, ring.catchWrist().pos());
        return closeAt + SHRINK_TICKS + getReturnTicks(hand);
    }

    void setReturnBy(int tick) {
        returnBy = tick;
    }

    private boolean tickUntilHome() {
        age++;
        int closeTicks = age - closeAt;
        if (hoopa != null && (hoopa.isRemoved() || hoopa.level() != level)) {
            hoopa = null;
            boolean ringIsFlyingBack = closeTicks > SHRINK_TICKS;
            if (ringIsFlyingBack) {
                Scenes.remove(returningRing);
                homeAt = Math.min(homeAt, age);
            }
        }
        if (hoopa != null && age == ring.throwAt()) throwRing();

        tickOpening(age - arriveAt);
        tickEmerging();

        if (closeTicks == 0) {
            setItem(portalDisplay, ModItems.HOOPA_PORTAL_CLOSED);
            resizeRing(portalDisplay, openScale, closedScale, SHRINK_TICKS, false);
            playSound(level, centre, SoundEvents.BEACON_DEACTIVATE, 0.6f, 1.6f);
        }
        if (closeTicks == SHRINK_TICKS) returnRing();
        return age >= homeAt;
    }

    private void throwRing() {
        new RingFlight(ringStart, centre, hoopa.yBodyRot, ring.throwWrist(), HoopaBody.rotateByYaw(yaw, FLAT), ringSize,
                arriveAt - ring.throwAt(), false).start(level, 0, () -> {});
        playSound(level, ringStart, SoundEvents.TRIDENT_THROW.value(), 1f, 1.3f);
        playSound(level, ringStart, SoundEvents.PLAYER_ATTACK_SWEEP, 0.6f, 1.6f);
    }

    private void tickOpening(int ticks) {
        if (ticks == 0) openRing();
        if (ticks == 1) resizeRing(portalDisplay, closedScale, openScale, OPEN_TICKS, true);
        if (ticks > 0 && ticks < OPEN_TICKS) spawnRimParticles(2);
        if (ticks == OPEN_TICKS + FILL_DELAY - 6) playSound(level, centre, SoundEvents.PORTAL_TRIGGER, 0.35f, 1.9f);
        if (ticks == OPEN_TICKS + FILL_DELAY) fillRing();
    }

    private void openRing() {
        portalDisplay = createRing(level, centre, yaw, closedScale, 4, TAG);
        spawnParticles(level, ParticleTypes.END_ROD, centre, 14, 0.25, 0.1);
        spawnParticles(level, createDust(RING_YELLOW, 1.2f), centre, 12, 0.3, 0);
        playSound(level, centre, SoundEvents.AMETHYST_BLOCK_RESONATE, 1f, 1.4f);
        playSound(level, centre, SoundEvents.BEACON_ACTIVATE, 0.7f, 1.8f);
    }

    private void fillRing() {
        setItem(portalDisplay, ModItems.HOOPA_PORTAL);
        double radius = openScale * INNER_WIDTH / 2;
        spawnParticles(level, ParticleTypes.END_ROD, centre, 24, radius * 0.5, 0.06);
        spawnParticles(level, ParticleTypes.REVERSE_PORTAL, centre, 40, radius * 0.4, 0.2);
        playSound(level, centre, SoundEvents.BEACON_POWER_SELECT, 1f, 1.2f);
    }

    private void spawnRimParticles(int count) {
        RandomSource random = level.getRandom();
        double radius = openScale * RIM_RADIUS;
        for (int i = 0; i < count; i++) {
            double along = (random.nextDouble() * 2 - 1) * radius;
            boolean alongX = random.nextBoolean();
            double edge = random.nextBoolean() ? radius : -radius;
            Vec3 offset = alongX ? new Vec3(along, -0.1, edge) : new Vec3(edge, -0.1, along);
            ParticleOptions particle = i % 2 == 0 ? ParticleTypes.WAX_ON : ParticleTypes.END_ROD;
            spawnParticles(level, particle, centre.add(offset), 1, 0.02, 0.01);
        }
    }

    private void tickEmerging() {
        if (age == emergeAt) bringOutPokemon();
        boolean isPresent = age >= emergeAt && !summoned.isRemoved();
        if (isPresent && age > emergeAt && age <= outAt) {
            float progress = (age - emergeAt) / (float) (outAt - emergeAt);
            moveSummoned(startPos.lerp(endPos, easeInOut(progress)));
        }
        if (age > emergeAt && age < outAt && age % 2 == 0) spawnRimParticles(3);

        if (age == outAt) {
            if (isPresent) {
                Vec3 middle = summoned.position().add(0, summoned.getBbHeight() / 2, 0);
                spawnParticles(level, ParticleTypes.END_ROD, middle, 8, 0.4, 0.05);
            }
            playSound(level, centre, SoundEvents.AMETHYST_BLOCK_CHIME, 1f, 1.2f);
        }
        if (isPresent && age == outAt + CRY_DELAY) summoned.cry();
        if (age == outAt + CLIP_OFF_DELAY) sendClip(level, summoned, centre, DOWN, false);
    }

    private void bringOutPokemon() {
        summoned.moveTo(startPos.x, startPos.y, startPos.z, yaw, 0f);
        summoned.setNoGravity(true);
        summoned.setNoAi(true);
        level.addFreshEntity(summoned);
        sendClip(level, summoned, centre, DOWN, true);
        playSound(level, centre, SoundEvents.PORTAL_TRAVEL, 0.25f, 1.8f);
    }

    private void moveSummoned(Vec3 pos) {
        summoned.setPos(pos);
        summoned.setDeltaMovement(Vec3.ZERO);
        StaticPokemon.setYaw(summoned, yaw);
        summoned.fallDistance = 0;
    }

    static float easeInOut(float progress) {
        float clamped = Mth.clamp(progress, 0f, 1f);
        return clamped * clamped * (3 - 2 * clamped);
    }

    private void returnRing() {
        Scenes.remove(portalDisplay);
        homeAt = age;
        if (hoopa == null) {
            breakRing();
            return;
        }

        float hoopaYaw = hoopa.yBodyRot;
        Vec3 hand = HoopaBody.getHandPos(hoopa, hoopa.position(), hoopaYaw, ring.catchWrist().pos());
        int ticks = returnBy > age ? returnBy - age : getReturnTicks(hand);
        homeAt += ticks;
        RingFlight flight = new RingFlight(centre, hand, hoopaYaw, ring.catchWrist(), HoopaBody.rotateByYaw(yaw, FLAT), ringSize,
                ticks, true);
        returningRing = flight.start(level, 0, () -> {
            if (hoopa == null) return;
            spawnParticles(level, ParticleTypes.END_ROD, hand, 4, 0.08, 0.02);
            playSound(level, hand, SoundEvents.AMETHYST_BLOCK_CHIME, 0.9f, 1.6f);
        });
        playSound(level, centre, SoundEvents.TRIDENT_RETURN, 1f, 1.4f);
    }

    private void breakRing() {
        ItemStack pieces = new ItemStack(ModItems.HOOPA_PORTAL_CLOSED);
        spawnParticles(level, new ItemParticleOption(ParticleTypes.ITEM, pieces), centre, 30, 0.3, 0.12);
        spawnParticles(level, createDust(RING_YELLOW, 1.2f), centre, 12, 0.35, 0);
        playSound(level, centre, SoundEvents.ITEM_BREAK, 0.8f, 1.2f);
    }
}
