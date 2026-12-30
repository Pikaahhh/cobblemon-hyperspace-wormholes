package dev.hyperspacewormholes.wormholes.ride;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.pokemon.Pokemon;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.entity.WormholeEntity;
import dev.hyperspacewormholes.wormholes.network.RoarPayload;
import java.util.*;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

public final class LegendRoar {
    public static final int ROAR_TICKS = 30;
    private static final int OPEN_DELAY = 16;
    private static final int COOLDOWN_TICKS = 150;
    private static final double DISTANCE_AHEAD = 14;
    private static final double LEAD_TICKS = 20;
    private static final float MAX_PITCH = 45f;
    private static final Map<String, String> FORM_CRIES = Map.of("800.dusk-mane", "dusk", "800.dawn-wings", "dawn", "800.ultra", "ultra");

    private static final Map<UUID, Long> COOLDOWN_UNTIL = new HashMap<>();
    private static final List<PendingRoar> PENDING = new ArrayList<>();
    private static int serverTicks;

    private record PendingRoar(PokemonEntity mount, boolean waystones, int opensAt) {}

    public static void request(ServerPlayer player, boolean waystones) {
        if (UltraWarpRules.inWarp(player)) return;
        if (!(player.getVehicle() instanceof PokemonEntity mount) || mount.getControllingPassenger() != player) return;
        Pokemon pokemon = Mounts.getMountedPokemon(mount);
        if (pokemon == null || !Mounts.isAllowedMount(pokemon)) return;
        boolean closeToGround = !mount.level().noCollision(mount, mount.getBoundingBox().move(0, -1.5, 0));
        if (mount.onGround() || mount.isInWater() || closeToGround) return;
        long now = player.serverLevel().getGameTime();
        if (RunCooldown.warnIfActive(player) || now < COOLDOWN_UNTIL.getOrDefault(player.getUUID(), 0L)) return;
        if (waystones && WaystoneWormholes.getDestinations(player).isEmpty()) {
            player.displayClientMessage(Component.translatable("hyperspace_wormholes.msg.no_waystones")
                    .withStyle(ChatFormatting.RED), true);
            return;
        }

        COOLDOWN_UNTIL.put(player.getUUID(), now + COOLDOWN_TICKS);

        Set<ServerPlayer> viewers = new HashSet<>(PlayerLookup.tracking(mount));
        viewers.add(player);
        for (ServerPlayer viewer : viewers) ServerPlayNetworking.send(viewer, new RoarPayload(mount.getId()));
        SoundEvent cry = SoundEvent.createVariableRangeEvent(getCryId(pokemon));
        mount.level().playSound(null, mount.getX(), mount.getY(), mount.getZ(), cry, SoundSource.NEUTRAL, 3f, 1f);
        PENDING.add(new PendingRoar(mount, waystones, serverTicks + OPEN_DELAY));
    }

    public static ResourceLocation getCryId(Pokemon pokemon) {
        int dex = pokemon.getSpecies().getNationalPokedexNumber();
        String form = FORM_CRIES.get(dex + "." + pokemon.getForm().getName().toLowerCase(Locale.ROOT));
        if (form == null) return Wormholes.id("cry." + dex);
        return Wormholes.id("cry." + dex + "." + form);
    }

    public static void tick(MinecraftServer server) {
        serverTicks++;
        PENDING.removeIf(roar -> {
            if (serverTicks < roar.opensAt()) return false;
            if (!roar.mount().isRemoved()) openWormhole(roar.mount(), roar.waystones());
            return true;
        });
    }

    public static void onStopping() {
        COOLDOWN_UNTIL.clear();
        PENDING.clear();
    }

    private static void openWormhole(PokemonEntity mount, boolean waystones) {
        Entity rider = mount.getControllingPassenger();
        if (UltraWarpRules.inHyperspace(mount)) {
            if (rider instanceof ServerPlayer player) UltraWarpRules.sendWormholeFailed(player, mount.getName());
            return;
        }
        float yaw = mount.getYRot();
        float pitch = 0f;
        if (rider != null) {
            yaw = rider.getYRot();
            pitch = Mth.clamp(rider.getXRot(), -MAX_PITCH, MAX_PITCH);
        }
        double distance = DISTANCE_AHEAD + mount.getDeltaMovement().horizontalDistance() * LEAD_TICKS;
        Vec3 centre = mount.position().add(0, mount.getBbHeight() / 2, 0).add(Vec3.directionFromRotation(pitch, yaw).scale(distance));

        ServerLevel level = (ServerLevel) mount.level();
        WormholeEntity wormhole = Wormholes.WORMHOLE.create(level);
        wormhole.setLifetime(200);
        wormhole.setSingleUse(true);
        if (waystones) wormhole.setOrder(WormholeOrder.WAYSTONES);
        wormhole.moveTo(centre.x, centre.y - WormholeEntity.SIZE / 2, centre.z, yaw + 180f, -pitch);
        level.addFreshEntity(wormhole);
        WormholeSounds.playOpen(level, centre, 0.8f, 1.6f);
    }
}
