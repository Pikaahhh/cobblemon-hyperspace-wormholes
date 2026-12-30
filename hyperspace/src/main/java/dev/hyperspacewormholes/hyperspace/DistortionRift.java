package dev.hyperspacewormholes.hyperspace;

import dev.hyperspacewormholes.hyperspace.Distortions.Distortion;
import java.util.UUID;
import net.minecraft.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Display;
import org.jetbrains.annotations.Nullable;

// The part of a distortion you can see. Rifts don't get saved, so it's put back whenever it's missing
class DistortionRift {
    private UUID riftId = Util.NIL_UUID;
    // Old saves have the label as its own entity
    private UUID labelId = Util.NIL_UUID;

    void save(CompoundTag tag) {
        if (!riftId.equals(Util.NIL_UUID)) tag.putUUID("rift", riftId);
    }

    void load(CompoundTag tag) {
        if (tag.hasUUID("rift")) riftId = tag.getUUID("rift");
        if (tag.hasUUID("label")) labelId = tag.getUUID("label");
    }

    boolean spawnIfMissing(ServerLevel level, Distortion distortion) {
        boolean removedLabel = removeOldLabel(level);
        if (find(level) != null) return removedLabel;
        Component stars = Distortions.formatStars(distortion.stars);
        Component label = Component.translatable("distortion.hyperspace_wormholes.label", stars)
                .withStyle(ChatFormatting.LIGHT_PURPLE).append("\n").append(Distortions.formatTypes(distortion.types));
        riftId = Rift.spawnDistortion(level, distortion.base(), distortion.normal(), distortion.born, label).getUUID();
        return true;
    }

    void stir(ServerLevel level) {
        Rift rift = find(level);
        if (rift != null) rift.stir();
    }

    void end(ServerLevel level) {
        Rift rift = find(level);
        if (rift != null) rift.end();
        removeOldLabel(level);
    }

    void remove(ServerLevel level) {
        Rift rift = find(level);
        if (rift != null) rift.discard();
        removeOldLabel(level);
    }

    private @Nullable Rift find(ServerLevel level) {
        return level.getEntity(riftId) instanceof Rift rift ? rift : null;
    }

    private boolean removeOldLabel(ServerLevel level) {
        if (labelId.equals(Util.NIL_UUID)) return false;
        if (level.getEntity(labelId) instanceof Display label) label.discard();
        labelId = Util.NIL_UUID;
        return true;
    }
}
