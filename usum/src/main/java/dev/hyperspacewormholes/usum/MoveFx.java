package dev.hyperspacewormholes.usum;

import com.cobblemon.mod.common.api.moves.animations.*;
import com.cobblemon.mod.common.api.moves.animations.keyframes.ActionEffectKeyframe;
import com.cobblemon.mod.common.battles.ActiveBattlePokemon;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import java.util.*;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

public final class MoveFx implements ModInitializer {
    public static final String NAMESPACE = "horizons_movefx";
    private static final double RANGE = 48;

    static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(NAMESPACE, path);
    }

    @Override
    public void onInitialize() {
        PayloadTypeRegistry.playS2C().register(CameraShakePayload.TYPE, CameraShakePayload.CODEC);
        PayloadTypeRegistry.playS2C().register(ModelMotionPayload.TYPE, ModelMotionPayload.CODEC);
        ActionEffectKeyframe.Companion.getTypes().putAll(Map.of(
                "horizons_movefx:camera_shake", CameraShakeKeyframe.class,
                "horizons_movefx:travel", TravelKeyframe.class,
                "horizons_movefx:usum_sound", UsumSoundKeyframe.class,
                "horizons_movefx:stand_in", StandInKeyframe.class,
                "horizons_movefx:model_motion", ModelMotionKeyframe.class));
    }

    public static List<Entity> getEntities(ActionEffectContext context, Class<? extends EntityProvider> type) {
        Set<Entity> found = new LinkedHashSet<>();
        for (Object provider : context.getProviders()) {
            if (type.isInstance(provider)) found.addAll(type.cast(provider).getEntities());
        }
        return new ArrayList<>(found);
    }

    public static List<PokemonEntity> getPokemonOnField(List<ActiveBattlePokemon> slots) {
        List<PokemonEntity> found = new ArrayList<>();
        for (ActiveBattlePokemon slot : slots) {
            if (slot.getBattlePokemon() == null) continue;
            PokemonEntity entity = slot.getBattlePokemon().getEntity();
            if (entity != null) found.add(entity);
        }
        return found;
    }

    public static Vec3 getCentre(Collection<Entity> entities) {
        Vec3 sum = Vec3.ZERO;
        for (Entity entity : entities) sum = sum.add(entity.position());
        return sum.scale(1.0 / entities.size());
    }

    static void sendNearby(List<Entity> battlers, CustomPacketPayload payload) {
        if (!(battlers.getFirst().level() instanceof ServerLevel level)) return;
        for (ServerPlayer player : level.players()) {
            boolean isNear = battlers.stream().anyMatch(b -> b.level() == level && player.distanceToSqr(b) < RANGE * RANGE);
            boolean isHidden = battlers.stream().anyMatch(b -> b instanceof PokemonEntity && !b.broadcastToPlayer(player));
            if (isNear && !isHidden) ServerPlayNetworking.send(player, payload);
        }
    }
}
