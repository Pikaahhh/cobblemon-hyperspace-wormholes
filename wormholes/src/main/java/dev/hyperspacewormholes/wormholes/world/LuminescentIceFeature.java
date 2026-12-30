package dev.hyperspacewormholes.wormholes.world;

import dev.hyperspacewormholes.wormholes.LuminescentIce;
import java.util.*;
import java.util.stream.Stream;
import net.minecraft.core.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.*;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

public class LuminescentIceFeature extends Feature<NoneFeatureConfiguration> {
    private static final int GROWTH_CYCLES = 100;
    private static final int MAX_CONNECTED = 16;
    private static final int REACH = 8;
    private static final int BUD_STAGES = 4;
    private static final float BUD_CHANCE = 0.1f;

    public LuminescentIceFeature() {
        super(NoneFeatureConfiguration.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        WorldGenLevel level = context.level();
        BlockPos origin = context.origin();
        RandomSource random = context.random();
        if (!level.getBlockState(origin).is(BlockTags.DEEPSLATE_ORE_REPLACEABLES)) return false;
        List<BlockPos> open = Stream.of(Direction.values()).map(origin::relative).filter(pos -> isAir(level, pos)).toList();
        if (open.isEmpty()) return false;

        Set<BlockPos> ice = new LinkedHashSet<>(Set.of(open.get(random.nextInt(open.size()))));
        Map<BlockPos, Integer> buds = new HashMap<>();
        BoundingBox bounds = new BoundingBox(origin).inflatedBy(REACH);
        for (int cycle = 0; cycle < GROWTH_CYCLES; cycle++) {
            for (BlockPos pos : findConnectedIce(origin, ice)) {
                if (!pos.equals(origin)) growBuds(level, bounds, pos, ice, buds, random);
                for (Direction direction : Direction.values()) {
                    BlockPos bud = pos.relative(direction);
                    int stagesLeft = buds.getOrDefault(bud, 0);
                    if (stagesLeft > 0) buds.put(bud, stagesLeft - 1);
                    if (stagesLeft == 1) ice.add(bud);
                }
            }
        }
        for (BlockPos pos : ice) level.setBlock(pos, LuminescentIce.BLOCK.get().defaultBlockState(), Block.UPDATE_CLIENTS);
        return true;
    }

    private static List<BlockPos> findConnectedIce(BlockPos origin, Set<BlockPos> ice) {
        List<BlockPos> found = new ArrayList<>(List.of(origin));
        Set<BlockPos> remaining = new HashSet<>(ice);
        for (int i = 0; i < found.size(); i++) {
            for (Direction direction : Direction.values()) {
                BlockPos next = found.get(i).relative(direction);
                if (remaining.remove(next)) found.add(next);
            }
        }
        return found;
    }

    private static void growBuds(WorldGenLevel level, BoundingBox bounds, BlockPos pos, Set<BlockPos> ice,
                                 Map<BlockPos, Integer> buds, RandomSource random) {
        for (Direction direction : Direction.values()) {
            if (random.nextFloat() >= BUD_CHANCE) continue;
            boolean canGrow = canGrowFully(ice.size(), random); // Has to roll before the checks or the ice grows differently
            BlockPos next = pos.relative(direction);
            if (ice.contains(next) || !bounds.isInside(next) || !isAir(level, next)) continue;
            buds.putIfAbsent(next, canGrow ? BUD_STAGES : 0);
        }
    }

    private static boolean canGrowFully(int connected, RandomSource random) {
        if (connected <= MAX_CONNECTED) {
            // Half of them, but < 0.5 would change the ice in every seed
            float roll = random.nextFloat();
            return roll >= 0.25f && roll < 0.75f;
        }
        // Nothing needs this roll but the rest of the ice grows differently without it
        random.nextBoolean();
        return false;
    }

    private static boolean isAir(WorldGenLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.is(Blocks.AIR) || state.is(Blocks.CAVE_AIR);
    }
}
