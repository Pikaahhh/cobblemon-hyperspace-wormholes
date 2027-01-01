package dev.hyperspacewormholes.wormholes.ride;

import java.util.List;
import net.minecraft.util.ExtraCodecs.TagOrElementLocation;

// Either one of our own Wormholes or one from a datapack
public interface WormholeKind {
    String getId();

    float[] getColour();

    default boolean leadsToStructures() {
        return false;
    }

    // Empty if it goes by how many rings there are
    default List<TagOrElementLocation> structures() {
        return List.of();
    }
}
