package dev.hyperspacewormholes.wormholes;

import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;

public final class MegaloLights {
    static void register() {
        add("megalo_light", 13, MapColor.COLOR_CYAN);
        add("megalo_tread", 13, MapColor.COLOR_CYAN);
        add("megalo_shard", 10, MapColor.SNOW);
    }

    private static void add(String path, int light, MapColor colour) {
        Wormholes.BLOCKS.registerSimpleBlock(path, BlockBehaviour.Properties.of().mapColor(colour).strength(1.5f)
                .sound(SoundType.GLASS).lightLevel(state -> light).isValidSpawn((state, level, pos, type) -> false));
    }
}
