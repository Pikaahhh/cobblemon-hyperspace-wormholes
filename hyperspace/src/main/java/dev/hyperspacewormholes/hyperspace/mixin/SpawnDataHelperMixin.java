package dev.hyperspacewormholes.hyperspace.mixin;

import com.metacontent.cobblenav.spawndata.CheckedSpawnData;
import com.metacontent.cobblenav.utils.WeightedBucket;
import dev.hyperspacewormholes.hyperspace.*;
import java.util.List;
import kotlin.Pair;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "com.metacontent.cobblenav.spawndata.SpawnDataHelper", remap = false)
public class SpawnDataHelperMixin {
    @Inject(method = "checkPlayerSpawns", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$hyperspaceSpawns(ServerPlayer player, String bucketName,
                                                       CallbackInfoReturnable<Pair<WeightedBucket, List<CheckedSpawnData>>> cir) {
        if (Hyperspace.inHyperspace(player)) cir.setReturnValue(CobbleNavSpawns.getSpawns(player, bucketName));
    }
}
