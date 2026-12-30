package dev.hyperspacewormholes.hyperspace;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.memory.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

class QuickBattleChase {
    private static final double REACH = 2.5, REACH_MARGIN = 0.3;
    private static final float WALK_SPEED = 0.35f, SPRINT_SPEED = 0.6f;
    private static final double SPRINT_FROM = 8, SPRINT_UNTIL = 4;
    private static final int REPATH_TICKS = 10;
    private static final float SEARCH_MULTIPLIER = 4;
    private static final double STUCK_DISTANCE = 0.25;
    private static final int STUCK_CHECKS = 2;
    private static final int MAX_DROP = 6;

    private final PokemonEntity pokemon;
    private final Entity target;
    private final boolean canRun;
    private final Set<BlockPos> blockedSpots = new HashSet<>();
    private int stuckChecks;
    private @Nullable Vec3 lastPosition;
    private @Nullable BlockPos goal;

    QuickBattleChase(PokemonEntity pokemon, Entity target, boolean canRun) {
        this.pokemon = pokemon;
        this.target = target;
        this.canRun = canRun;
    }

    boolean isInReach() {
        return pokemon.getBoundingBox().inflate(REACH).intersects(target.getBoundingBox());
    }

    void tick(int age) {
        updateSprinting();
        if (age % REPATH_TICKS == 1) findNewPath();
    }

    void stop() {
        pokemon.getNavigation().resetMaxVisitedNodesMultiplier();
        pokemon.getNavigation().stop();
        pokemon.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
    }

    void cleanUp() {
        pokemon.getNavigation().resetMaxVisitedNodesMultiplier();
        pokemon.setSprinting(false);
        pokemon.removeTag(QuickBattles.FIT_PATH);
    }

    private void updateSprinting() {
        double sprintDistance = pokemon.isSprinting() ? SPRINT_UNTIL : SPRINT_FROM;
        boolean sprinting = canRun && pokemon.distanceTo(target) > sprintDistance;
        if (sprinting == pokemon.isSprinting()) return;
        pokemon.setSprinting(sprinting);
        pokemon.getNavigation().setSpeedModifier(getSpeed());
        if (goal != null) setWalkTarget(goal);
    }

    private float getSpeed() {
        return pokemon.isSprinting() ? SPRINT_SPEED : WALK_SPEED;
    }

    private void setWalkTarget(BlockPos pos) {
        pokemon.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(pos, getSpeed(), 0));
    }

    private void findNewPath() {
        updateBlockedSpots();
        pokemon.getNavigation().setMaxVisitedNodesMultiplier(SEARCH_MULTIPLIER);
        Set<BlockPos> spots = findAttackSpots();
        // Big Pokemon try to squeeze through gaps without this tag, which is still better than no path at all
        pokemon.addTag(QuickBattles.FIT_PATH);
        Path path = findPath(spots);
        if (path == null) {
            pokemon.removeTag(QuickBattles.FIT_PATH);
            path = findPath(spots);
        }
        if (path == null) return;
        goal = path.getTarget();
        setWalkTarget(goal);
        pokemon.getNavigation().moveTo(path, getSpeed());
    }

    private void updateBlockedSpots() {
        boolean moved = lastPosition == null
                || pokemon.position().distanceToSqr(lastPosition) >= STUCK_DISTANCE * STUCK_DISTANCE;
        lastPosition = pokemon.position();
        if (moved) {
            stuckChecks = 0;
            return;
        }
        stuckChecks++;
        if (stuckChecks < STUCK_CHECKS || goal == null) return;
        blockedSpots.add(goal);
        stuckChecks = 0;
    }

    private @Nullable Path findPath(Set<BlockPos> spots) {
        Path path = null;
        if (!spots.isEmpty()) path = pokemon.getNavigation().createPath(spots, 0);
        if (path != null) return path;
        return pokemon.getNavigation().createPath(target.blockPosition(), 1);
    }

    private Set<BlockPos> findAttackSpots() {
        double reach = (target.getBbWidth() + pokemon.getBbWidth()) / 2 + REACH - REACH_MARGIN;
        int cells = Mth.ceil(reach);
        BlockPos centre = target.blockPosition();
        Set<BlockPos> spots = new HashSet<>();
        for (int dx = -cells; dx <= cells; dx++) {
            for (int dz = -cells; dz <= cells; dz++) {
                double x = centre.getX() + dx + 0.5 - target.getX();
                double z = centre.getZ() + dz + 0.5 - target.getZ();
                boolean inReach = dx == 0 && dz == 0 || x * x + z * z <= reach * reach;
                if (!inReach) continue;
                BlockPos spot = findStandingSpot(centre.offset(dx, 1, dz));
                if (spot != null && !blockedSpots.contains(spot)) spots.add(spot);
            }
        }
        return spots;
    }

    private @Nullable BlockPos findStandingSpot(BlockPos from) {
        Level level = pokemon.level();
        for (int i = 0; i <= MAX_DROP; i++) {
            BlockPos pos = from.below(i);
            BlockPos below = pos.below();
            BlockState floor = level.getBlockState(below);
            if (!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()
                    || floor.getCollisionShape(level, below).isEmpty()) continue;
            boolean isTall = floor.is(BlockTags.FENCES) || floor.is(BlockTags.WALLS) || floor.is(BlockTags.FENCE_GATES);
            return isTall ? null : pos;
        }
        return null;
    }
}
