package dev.hyperspacewormholes.wormholes.client;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.ride.PlantXurkitrees;
import java.util.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.*;
import org.jetbrains.annotations.Nullable;

public final class UltraPlantAmbience {
    private static final int SCAN_TICKS = 20;
    private static final int SPARK_TICKS = 3;
    private static final int POCKET_TICKS = 4;

    private static final int POCKET_CHUNKS = 5;
    private static final int MOUTH_SEARCH = 6;
    private static final int PUFF_LIMIT = 600;
    private static final int SPARK_RANGE = 96;
    private static final double IN_SPEED = 0.16, OUT_SPEED = 0.22;
    private static final double PUFF_DRAG = 0.88;
    private static final double POCKET_RISE = 0.07;
    private static final double POCKET_LIFT = 0.006;

    // Where smoke comes out, marked by a light block
    private record Pocket(BlockPos pos, Direction out, double depth) {}

    private static final class Puff {
        final Particle particle;
        double vx;
        double vy;
        double vz;
        int levelTicks;

        Puff(Particle particle, double vx, double vz, int levelTicks) {
            this.particle = particle;
            this.vx = vx;
            this.vz = vz;
            this.levelTicks = levelTicks;
        }

        void tick() {
            if (levelTicks > 0) {
                levelTicks--;
                double inward = IN_SPEED / Math.hypot(vx, vz);
                particle.setParticleSpeed(vx * inward, 0, vz * inward);
                return;
            }
            vx *= PUFF_DRAG;
            vz *= PUFF_DRAG;
            vy = Math.min(POCKET_RISE, vy + POCKET_LIFT);
            particle.setParticleSpeed(vx, vy, vz);
        }
    }

    private static final List<Pocket> pockets = new ArrayList<>();
    private static final List<Puff> puffs = new ArrayList<>();
    private static int ticks;

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(UltraPlantAmbience::tick);
        WorldRenderEvents.START.register(context -> Firefly.updateView(context.projectionMatrix()));
    }

    private static void tick(Minecraft mc) {
        ClientLevel level = mc.level;
        if (mc.player == null || level.dimension() != Wormholes.ULTRA_PLANT) {
            pockets.clear();
            puffs.clear();
            return;
        }
        if (mc.isPaused()) return;
        ticks++;
        if (ticks % SCAN_TICKS == 0) scanPockets(level, mc.player.chunkPosition().x, mc.player.chunkPosition().z);

        RandomSource random = level.getRandom();
        Firefly.spawnAround(mc, level, random);
        puffs.removeIf(puff -> !puff.particle.isAlive());
        puffs.forEach(Puff::tick);
        if (ticks % SPARK_TICKS == 0) spawnSparks(mc, level, random);
        if (ticks % POCKET_TICKS == 0) pockets.forEach(pocket -> addPuff(mc, pocket, random));
    }

    private static void scanPockets(ClientLevel level, int chunkX, int chunkZ) {
        pockets.clear();
        for (int cx = chunkX - POCKET_CHUNKS; cx <= chunkX + POCKET_CHUNKS; cx++) {
            for (int cz = chunkZ - POCKET_CHUNKS; cz <= chunkZ + POCKET_CHUNKS; cz++) {
                LevelChunk chunk = level.getChunkSource().getChunk(cx, cz, false);
                if (chunk == null) continue;
                for (int i = 0; i < chunk.getSectionsCount(); i++) {
                    LevelChunkSection section = chunk.getSection(i);
                    if (section.hasOnlyAir() || !section.maybeHas(state -> state.is(Blocks.LIGHT))) continue;
                    scanSection(level, section, SectionPos.of(cx, chunk.getSectionYFromSectionIndex(i), cz).origin());
                }
            }
        }
    }

    private static void scanSection(ClientLevel level, LevelChunkSection section, BlockPos origin) {
        for (int x = 0; x < 16; x++) {
            for (int y = 0; y < 16; y++) {
                for (int z = 0; z < 16; z++) {
                    if (!section.getBlockState(x, y, z).is(Blocks.LIGHT)) continue;
                    BlockPos pos = origin.offset(x, y, z);
                    Direction out = findOpenSide(level, pos);
                    if (out != null) pockets.add(new Pocket(pos, out, getMouthDistance(level, pos, out)));
                }
            }
        }
    }

    private static @Nullable Direction findOpenSide(ClientLevel level, BlockPos pos) {
        Direction best = null;
        int bestRun = 1;
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            int run = 0;
            while (run < 4 && level.getBlockState(pos.relative(direction, run + 1)).isAir()) run++;
            if (run <= bestRun) continue;
            bestRun = run;
            best = direction;
        }
        return best;
    }

    private static double getMouthDistance(ClientLevel level, BlockPos pos, Direction out) {
        for (int distance = 1; distance <= MOUTH_SEARCH; distance++) {
            BlockPos cell = pos.relative(out, distance);
            if (!level.getBlockState(cell).isAir()) return distance - 0.5;
            boolean isOpenAbove = level.getBlockState(cell.above()).isAir() && level.getBlockState(cell.above(2)).isAir();
            if (isOpenAbove) return distance + 0.5;
        }
        return MOUTH_SEARCH + 0.5;
    }

    private static void addPuff(Minecraft mc, Pocket pocket, RandomSource random) {
        if (puffs.size() >= PUFF_LIMIT) return;
        double outX = pocket.out.getStepX();
        double outZ = pocket.out.getStepZ();
        double side = random.nextGaussian() * 0.25;
        double x = pocket.pos.getX() + 0.5 - outZ * side;
        double y = pocket.pos.getY() + 0.3 + random.nextDouble() * 0.4;
        double z = pocket.pos.getZ() + 0.5 + outX * side;
        Particle smoke = mc.particleEngine.createParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, x, y, z,
                outX * IN_SPEED, 0, outZ * IN_SPEED);
        if (smoke == null) return;
        double speed = OUT_SPEED * (0.8 + random.nextDouble() * 0.4);
        puffs.add(new Puff(smoke, outX * speed, outZ * speed, Mth.ceil(pocket.depth / IN_SPEED)));
    }

    private static void spawnSparks(Minecraft mc, ClientLevel level, RandomSource random) {
        List<PokemonEntity> statues = level.getEntitiesOfClass(PokemonEntity.class,
                mc.player.getBoundingBox().inflate(SPARK_RANGE),
                pokemon -> pokemon.getAspects().contains(PlantXurkitrees.STATUE));
        for (PokemonEntity statue : statues) {
            double spread = 0.12 * statue.getBbHeight();
            double y = statue.getY() + statue.getBbHeight() * 0.86;
            for (int i = random.nextInt(3); i > 0; i--) {
                mc.particleEngine.createParticle(ParticleTypes.ELECTRIC_SPARK, statue.getX() + random.nextGaussian() * spread,
                        y + random.nextGaussian() * spread, statue.getZ() + random.nextGaussian() * spread,
                        random.nextGaussian() * 0.08, random.nextGaussian() * 0.08, random.nextGaussian() * 0.08);
            }
        }
    }
}
