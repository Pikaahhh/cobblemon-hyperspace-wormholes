package dev.hyperspacewormholes.hyperspace;

import static dev.hyperspacewormholes.hyperspace.HoopaRings.INNER_WIDTH;
import static dev.hyperspacewormholes.hyperspace.HoopaRings.OUTER_WIDTH;
import static dev.hyperspacewormholes.hyperspace.HoopaRings.RING_YELLOW;
import static dev.hyperspacewormholes.hyperspace.HoopaRings.createDust;

import com.cobblemon.mod.common.api.drop.DropTable;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.hyperspacewormholes.wormholes.boss.*;
import java.util.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

// Hoopa glides back, throws a ring for each legendary, catches the rings again and leaves. The legendaries take its
// place in the battle until they're all down
final class HoopaLegends {
    private static final int GLIDE_TICKS = 36;
    private static final int HOLD_EARLY = 3; // Clients drop an animation when it runs out. The next one can't be late
    private static final int CATCH_EARLY = 4;
    private static final int CATCH_TICKS = 20;
    // Ticks into the ascend animation
    private static final int THROW_SKY_RING_AT = 9;
    private static final int CLIP_AT = 21;
    private static final int HIDE_AT = 54;

    private static final double LEGEND_DISTANCE = 7;
    private static final double RETREAT_DISTANCE = 6;
    private static final double RETREAT_HEIGHT = 4;
    private static final double RING_GAP = 2;

    private final HoopaSpots spots;
    private final HoopaSkyRing skyRing;
    private final PokemonEntity hoopa;
    private final HoopaLegendCall call;
    private final Vec3 retreatPos;
    private final List<PokemonEntity> legends = new ArrayList<>();
    private final List<HoopaSummon> summons = new ArrayList<>();
    private @Nullable LegendWave wave;

    private final long summonAt;
    private final long holdAt;
    private long ringsBackAt;
    private long catchAt = -1;
    private long ascendAt = -1;
    private boolean hoopaLeft;

    HoopaLegends(HoopaSpots spots, HoopaSkyRing skyRing, PokemonEntity hoopa, HoopaLegendCall call) {
        this.spots = spots;
        this.skyRing = skyRing;
        this.hoopa = hoopa;
        this.call = call;
        HoopaBody.setYaw(hoopa, spots.yaw);
        playAnimation(call.getAnimation("summon"));
        summonAt = spots.level.getGameTime();
        holdAt = summonAt + call.ticks() - HOLD_EARLY;
        retreatPos = spots.hoopaPos.subtract(spots.forward.scale(RETREAT_DISTANCE)).add(0, RETREAT_HEIGHT, 0);
        hoopa.setNoGravity(true);
    }

    // Not in the constructor. The fight has to know about the ones already here to remove them if this crashes halfway
    void summonAll() {
        HoopaLegendCall.RingThrow[] rings = call.rings();
        for (int i = 0; i < rings.length; i++) {
            double ringsFromMiddle = (rings.length - 1) / 2.0 - i;
            summonLegend(rings[i], ringsFromMiddle);
        }

        int lastReturnTick = summons.stream().mapToInt(HoopaSummon::getReturnTick).max().orElse(0);
        summons.forEach(summon -> summon.setReturnBy(lastReturnTick));
        ringsBackAt = Math.max(holdAt + 1, summonAt + 1 + lastReturnTick);
    }

    private void playAnimation(String animation) {
        HoopaFeed.sendAnimation(hoopa, HoopaFeed.Action.PLAY, animation, spots.yaw);
    }

    private void summonLegend(HoopaLegendCall.RingThrow ring, double ringsFromMiddle) {
        PokemonEntity legend = ring.createLegend(spots.level);
        if (legend == null) return;
        HoopaLegendCall.measureLegends(spots.level);
        legend.setPersistenceRequired();
        legend.setDrops(new DropTable());
        legends.add(HoopaEvent.makeUntouchable(legend));

        double outerRingWidth = HoopaLegendCall.ringWidth / INNER_WIDTH * OUTER_WIDTH;
        Vec3 landingPos = spots.findGroundPos(LEGEND_DISTANCE, ringsFromMiddle * (outerRingWidth + RING_GAP), 4);
        Vec3 ringPos = new Vec3(landingPos.x, spots.hoopaPos.y + HoopaLegendCall.tallestLegend + 3, landingPos.z);
        summons.add(new HoopaSummon(hoopa, retreatPos, legend, ring, ringPos, landingPos, spots.yaw));
    }

    void tickHoopa() {
        long now = spots.level.getGameTime();
        if (!hoopaLeft) glideHoopa(now);

        if (now == holdAt) playAnimation(call.getAnimation("hold"));
        if (catchAt < 0 && now > holdAt && now >= ringsBackAt - CATCH_EARLY) {
            catchAt = now;
            playAnimation(call.getAnimation("catch"));
        }
        if (catchAt >= 0 && ascendAt < 0 && now >= catchAt + CATCH_TICKS) {
            ascendAt = now;
            playAnimation(HoopaFight.ANIMATION_FOLDER + "ascend");
            spots.playSound(hoopa.position(), SoundEvents.PHANTOM_FLAP, 2f, 0.5f);
        }

        if (ascendAt < 0) return;
        if (now == ascendAt + CLIP_AT) skyRing.clipHoopa(true);
        if (now == ascendAt + THROW_SKY_RING_AT) skyRing.throwFromHoopa();
        if (hoopaLeft || now < ascendAt + HIDE_AT) return;
        hoopa.setInvisible(true);
        skyRing.hideHoopa();
        hoopaLeft = true;
    }

    private void glideHoopa(long now) {
        HoopaBody.setYaw(hoopa, spots.yaw);
        if (ascendAt >= 0) {
            Vec3 underRing = new Vec3(spots.hoopaPos.x, retreatPos.y, spots.hoopaPos.z);
            glide(retreatPos, underRing, now - ascendAt);
        } else if (now <= summonAt + GLIDE_TICKS) {
            glide(spots.hoopaPos, retreatPos, now - summonAt);
        }
    }

    private void glide(Vec3 from, Vec3 to, long ticks) {
        hoopa.setPos(from.lerp(to, HoopaSummon.easeInOut(ticks / (float) GLIDE_TICKS)));
        hoopa.setDeltaMovement(Vec3.ZERO);
    }

    boolean areReady() {
        return hoopaLeft && summons.stream().allMatch(HoopaSummon::isOut);
    }

    boolean isEmpty() {
        return legends.isEmpty();
    }

    void startWave(Boss boss) {
        wave = new LegendWave(boss, legends, Math.max(1, boss.getBattles().size()));
    }

    void tickWave() {
        wave.tick();
    }

    boolean isWaveCleared() {
        return wave.isCleared();
    }

    void finishWave() {
        if (legends.isEmpty() || !wave.isSettled()) return;
        wave.finish();
        vanishAll();
    }

    PokemonEntity getOpponent(Boss.TrainerPokemon facing) {
        for (PokemonEntity legend : legends) {
            boolean isTarget = facing.target() != null && facing.target().getSpecies() == legend.getPokemon().getSpecies();
            if (isTarget) return legend;
        }
        return getClosest(legends, facing.pokemon());
    }

    void turnTowardsClosest(List<PokemonEntity> fighters, float maxTurn) {
        for (PokemonEntity legend : legends) HoopaBody.turnTowards(legend, getClosest(fighters, legend).position(), maxTurn);
    }

    private static PokemonEntity getClosest(List<PokemonEntity> entities, Entity to) {
        return Collections.min(entities, Comparator.comparingDouble(each -> each.distanceToSqr(to)));
    }

    void callOff() {
        if (wave != null) wave.close();
        vanishAll();
    }

    private void vanishAll() {
        for (PokemonEntity legend : legends) vanish(spots, legend);
        legends.clear();
    }

    static void vanish(HoopaSpots spots, PokemonEntity pokemon) {
        if (pokemon.isRemoved()) return;
        double halfHeight = pokemon.getBbHeight() / 2;
        Vec3 centre = pokemon.position().add(0, halfHeight, 0);
        spots.level.sendParticles(ParticleTypes.REVERSE_PORTAL, centre.x, centre.y, centre.z, 60, 0.6, halfHeight, 0.6, 0.2);
        spots.level.sendParticles(createDust(RING_YELLOW, 1.4f), centre.x, centre.y, centre.z, 20, 0.6, halfHeight, 0.6, 0);
        spots.playSound(pokemon.position(), SoundEvents.PORTAL_TRAVEL, 0.3f, 1.8f);
        Scenes.remove(pokemon);
    }

    void remove() {
        if (wave != null) wave.close();
        legends.forEach(Scenes::remove);
    }
}
