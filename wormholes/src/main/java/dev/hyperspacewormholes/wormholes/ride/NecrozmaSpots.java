package dev.hyperspacewormholes.wormholes.ride;

import dev.hyperspacewormholes.wormholes.boss.BossArena;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

final class NecrozmaSpots {
    static final Vec3 STAIRS = new Vec3(0, 0, -1);
    private static final Vec3 ACROSS = new Vec3(1, 0, 0);
    private static final double BOSS_OFFSET = 5.0;
    private static final double TRAINER_OFFSET = 7.2;
    private static final double POKEMON_OFFSET = 2.5;
    private static final double CHALLENGER_AHEAD = 1;
    private static final double CUTSCENE_GAP = 1.5;
    // How far to the side everyone stands, one row for each number of trainers
    private static final double[][] SIDES = {{0}, {-2, 2}, {-3.6, 0, 3.6}, {-5.1, -1.7, 1.7, 5.1}};

    private static final double DEFAULT_RIM_DISTANCE = 9.0;
    private static final double RIM_SEARCH_START = 4;
    private static final double RIM_SEARCH_END = 13;
    private static final double RIM_SEARCH_STEP = 0.125;
    private static final int GROUND_SEARCH_ABOVE = 2;
    private static final int GROUND_SEARCH_BLOCKS = 12;

    record Seat(Vec3 trainerPos, Vec3 pokemonPos) {}

    private final ServerLevel level;
    private final Vec3 centre;

    NecrozmaSpots(ServerLevel level, Vec3 centre) {
        this.level = level;
        this.centre = centre;
    }

    float getStairsYaw() {
        return WildsShadows.getYawTo(centre, centre.add(STAIRS));
    }

    Vec3 findBossPos() {
        return findGround(centre.subtract(STAIRS.scale(BOSS_OFFSET)));
    }

    float getBossYaw(Vec3 bossPos) {
        return WildsShadows.getYawTo(bossPos, centre.add(STAIRS.scale(TRAINER_OFFSET)));
    }

    List<Seat> findSeats(int trainers, int challenger) {
        double[] sides = SIDES[trainers - 1];
        double[] distances = new double[trainers];
        for (int i = 0; i < trainers; i++) {
            distances[i] = Math.max(TRAINER_OFFSET, findRim(centre.add(ACROSS.scale(sides[i])), STAIRS));
        }
        if (challenger >= 0 && trainers > 1) moveChallengerAhead(distances, challenger);

        List<Seat> seats = new ArrayList<>();
        for (int i = 0; i < trainers; i++) {
            Vec3 trainerPos = centre.add(STAIRS.scale(distances[i])).add(ACROSS.scale(sides[i]));
            double pokemonDistance = POKEMON_OFFSET + distances[i] - TRAINER_OFFSET;
            double pokemonSide = sides[i] * BossArena.POKEMON_SPREAD;
            seats.add(new Seat(trainerPos, centre.add(STAIRS.scale(pokemonDistance)).add(ACROSS.scale(pokemonSide))));
        }
        return seats;
    }

    private static void moveChallengerAhead(double[] distances, int challenger) {
        double furthestOther = 0;
        for (int i = 0; i < distances.length; i++) {
            if (i != challenger) furthestOther = Math.max(furthestOther, distances[i]);
        }
        distances[challenger] = Math.max(TRAINER_OFFSET, furthestOther - CHALLENGER_AHEAD);
    }

    Vec3 findCutscenePos(int index, int players) {
        double angle = (index - (players - 1) / 2.0) * CUTSCENE_GAP / DEFAULT_RIM_DISTANCE;
        Vec3 direction = STAIRS.scale(Math.cos(angle)).add(ACROSS.scale(Math.sin(angle)));
        return findGround(centre.add(direction.scale(findRim(centre, direction))));
    }

    // The arena has a ring of polished andesite around it and everyone stands on the middle of that
    private double findRim(Vec3 from, Vec3 direction) {
        double first = -1;
        double last = -1;
        for (double distance = RIM_SEARCH_START; distance <= RIM_SEARCH_END; distance += RIM_SEARCH_STEP) {
            Vec3 pos = from.add(direction.scale(distance));
            if (level.getBlockState(BlockPos.containing(pos.x, centre.y - 0.5, pos.z)).is(Blocks.POLISHED_ANDESITE)) {
                if (first < 0) first = distance;
                last = distance;
            } else if (first >= 0) {
                break;
            }
        }
        if (first < 0) return DEFAULT_RIM_DISTANCE;
        return (first + last) / 2;
    }

    Vec3 findGround(Vec3 pos) {
        int top = Mth.floor(centre.y) + GROUND_SEARCH_ABOVE;
        for (int y = top; y > top - GROUND_SEARCH_BLOCKS; y--) {
            BlockPos feet = BlockPos.containing(pos.x, y, pos.z);
            VoxelShape shape = getShape(feet);
            double height = shape.isEmpty() ? 0 : shape.max(Direction.Axis.Y);
            boolean canStand = !getShape(feet.below()).isEmpty() && getShape(feet.above()).isEmpty();
            if (canStand && height <= 0.5) return new Vec3(pos.x, y + height, pos.z);
        }
        return pos;
    }

    private VoxelShape getShape(BlockPos pos) {
        return level.getBlockState(pos).getCollisionShape(level, pos);
    }
}
