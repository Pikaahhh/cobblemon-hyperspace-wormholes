package dev.hyperspacewormholes.wormholes.ride;

import com.cobblemon.mod.common.api.Priority;
import com.cobblemon.mod.common.api.battles.model.PokemonBattle;
import com.cobblemon.mod.common.api.battles.model.actor.BattleActor;
import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.battles.pokemon.BattlePokemon;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.net.messages.client.animation.PlayPosableAnimationPacket;
import com.cobblemon.mod.common.net.messages.client.effect.*;
import com.cobblemon.mod.common.net.messages.client.sound.UnvalidatedPlaySoundS2CPacket;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.mixin.ChunkMapAccessor;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;
import net.minecraft.server.level.*;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.entity.XpOrbTargetingEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import org.jetbrains.annotations.Nullable;

public final class OwnEncounters {
    private static final Set<Entity> LOADED = ConcurrentHashMap.newKeySet();
    // Whoever owns what's going on right now. Sounds and drops from it are only for them
    private static final ThreadLocal<UUID> CURRENT_OWNER = new ThreadLocal<>();
    private static boolean tickingEntity;

    public interface Tracked {
        void hyperspace_wormholes$retrack(List<ServerPlayer> players);
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> {
            LOADED.clear();
            CURRENT_OWNER.remove();
        });
        NeoForge.EVENT_BUS.addListener((XpOrbTargetingEvent event) -> {
            UUID owner = getOwner(event.getXpOrb());
            if (owner == null) return;
            Player player = event.getXpOrb().level().getPlayerByUUID(owner);
            boolean near = player != null && !player.isSpectator() && player.distanceToSqr(event.getXpOrb()) <= 64;
            event.setFollowingPlayer(near ? player : null);
        });
        CobblemonEvents.BATTLE_STARTED_PRE.subscribe(Priority.HIGHEST, event -> {
            for (UUID player : event.getBattle().getPlayerUUIDs()) {
                if (!canJoin(event.getBattle(), player)) event.cancel();
            }
        });
        CobblemonEvents.THROWN_POKEBALL_HIT.subscribe(Priority.HIGHEST, event -> {
            if (cannotInteract(event.getPokeBall(), event.getPokemon())) event.cancel();
        });
    }

    public static void onLoad(Entity entity) {
        if (getOwner(entity) != null) LOADED.add(entity);
    }

    public static void onUnload(Entity entity) {
        LOADED.remove(entity);
    }

    static void setOwner(Entity entity, UUID owner) {
        entity.setData(Wormholes.OWN_PLAYER, owner);
        if (entity instanceof ItemEntity item) item.setTarget(owner);
        if (entity instanceof PokemonEntity pokemon) pokemon.setCountsTowardsSpawnCap(false);
        if (!(entity.level() instanceof ServerLevel level) || level.getEntity(entity.getId()) != entity) return;

        LOADED.add(entity);
        ChunkMapAccessor chunkMap = (ChunkMapAccessor) level.getChunkSource().chunkMap;
        Object tracked = chunkMap.hyperspace_wormholes$entityMap().get(entity.getId());
        if (tracked instanceof Tracked tracker) tracker.hyperspace_wormholes$retrack(level.players());
    }

    static void copyOwner(Entity entity, Entity source) {
        UUID owner = getOwner(source);
        if (owner != null) setOwner(entity, owner);
    }

    public static @Nullable UUID getOwner(Entity entity) {
        return entity.getExistingDataOrNull(Wormholes.OWN_PLAYER);
    }

    static List<PokemonEntity> getLoadedPokemon() {
        return LOADED.stream().filter(entity -> entity instanceof PokemonEntity).map(PokemonEntity.class::cast).toList();
    }

    private static @Nullable UUID getPlayerBehind(Entity entity) {
        if (entity instanceof Player) return entity.getUUID();
        if (getOwner(entity) != null) return getOwner(entity);
        if (entity instanceof PokemonEntity pokemon && pokemon.getOwnerUUID() != null) return pokemon.getOwnerUUID();

        Entity source = null;
        if (entity instanceof TraceableEntity thrown) source = thrown.getOwner();
        else if (entity instanceof OwnableEntity pet) source = pet.getOwner();
        if (source instanceof PokemonEntity pokemon && pokemon.getOwnerUUID() != null) return pokemon.getOwnerUUID();

        if (!(source instanceof Player)) source = entity.getControllingPassenger();
        if (!(source instanceof Player)) source = entity.getFirstPassenger();
        if (source instanceof Player) return source.getUUID();
        return null;
    }

    public static boolean isHiddenFrom(Entity entity, @Nullable Entity viewer) {
        UUID owner = getOwner(entity);
        if (owner == null) owner = PrizeOwners.get(entity);
        return owner != null && (viewer == null || !owner.equals(getPlayerBehind(viewer)));
    }

    private static boolean belongsToOther(Entity entity, Entity other) {
        UUID owner = getOwner(entity);
        return owner != null && !owner.equals(getPlayerBehind(other));
    }

    public static boolean cannotInteract(@Nullable Entity a, @Nullable Entity b) {
        return a != null && b != null && a != b && !LOADED.isEmpty() && (belongsToOther(a, b) || belongsToOther(b, a));
    }

    public static boolean ignoresDamage(Entity entity, DamageSource source) {
        if (LOADED.isEmpty()) return false;
        Entity attacker = source.getEntity() != null ? source.getEntity() : source.getDirectEntity();
        if (attacker != null) return cannotInteract(entity, attacker);
        return getOwner(entity) != null && source.is(DamageTypeTags.IS_EXPLOSION);
    }

    public static <T extends Entity> List<T> filterHidden(@Nullable Entity viewer, List<T> entities) {
        if (viewer == null || LOADED.isEmpty() || viewer.level().isClientSide()) return entities;
        List<T> kept = new ArrayList<>(entities);
        if (kept.removeIf(entity -> cannotInteract(viewer, entity))) return kept;
        return entities;
    }

    static @Nullable Player getNearestPlayer(Entity entity, Vec3 pos, double range) {
        UUID owner = getOwner(entity);
        if (owner == null) return entity.level().getNearestPlayer(pos.x, pos.y, pos.z, range, false);
        Player player = entity.level().getPlayerByUUID(owner);
        if (player == null || player.isSpectator()) return null;
        if (range >= 0 && player.distanceToSqr(pos) >= range * range) return null;
        return player;
    }

    private static boolean canJoin(PokemonBattle battle, UUID player) {
        for (BattleActor actor : battle.getActors()) {
            for (BattlePokemon pokemon : actor.getPokemonList()) {
                PokemonEntity entity = pokemon.getEntity();
                if (entity != null && getOwner(entity) != null && !player.equals(getOwner(entity))) return false;
            }
        }
        return true;
    }

    public static boolean canWatch(@Nullable PokemonBattle battle, ServerPlayer watcher) {
        return battle == null || canJoin(battle, watcher.getUUID());
    }

    public static void runForOwner(@Nullable Entity entity, Runnable action) {
        checkForOwner(entity, () -> {
            action.run();
            return true;
        });
    }

    public static boolean checkForOwner(@Nullable Entity entity, BooleanSupplier check) {
        if (entity == null || entity.level().isClientSide() || getOwner(entity) == null) return check.getAsBoolean();
        UUID previousOwner = getCurrentOwner();
        CURRENT_OWNER.set(getOwner(entity));
        try {
            return check.getAsBoolean();
        } finally {
            CURRENT_OWNER.set(previousOwner);
        }
    }

    public static @Nullable UUID getCurrentOwner() {
        return CURRENT_OWNER.get();
    }

    public static boolean canHear(ServerPlayer player) {
        return getCurrentOwner() == null || getCurrentOwner().equals(player.getUUID());
    }

    public static void onTickStart(Entity entity) {
        tickingEntity = true;
        CURRENT_OWNER.set(LOADED.isEmpty() ? null : getOwner(entity));
    }

    public static void onTickEnd() {
        tickingEntity = false;
        CURRENT_OWNER.remove();
    }

    public static void claimProjectile(Entity projectile, Entity target) {
        UUID owner = getOwner(target);
        if (owner == null || target.level().isClientSide() || owner.equals(getOwner(projectile))) return;
        setOwner(projectile, owner);
        if (tickingEntity) CURRENT_OWNER.set(owner);
    }

    public static void claimDrop(Entity entity) {
        boolean isDrop = entity instanceof ItemEntity || entity instanceof ExperienceOrb;
        if (isDrop && getCurrentOwner() != null && getOwner(entity) == null) setOwner(entity, getCurrentOwner());
    }

    public static boolean shouldHidePacket(ServerPlayer player, Object packet) {
        if (LOADED.isEmpty()) return false;
        if (packet instanceof PlayPosableAnimationPacket p) return isHidden(player, p.getEntityId());
        if (packet instanceof RunPosableMoLangPacket p) return isHidden(player, p.getEntityId());
        if (packet instanceof SpawnSnowstormEntityParticlePacket p) {
            if (isHidden(player, p.getSourceEntityId())) return true;
            return p.getTargetedEntityId() != null && isHidden(player, p.getTargetedEntityId());
        }
        // These two don't say which entity they're from
        boolean anonymous = packet instanceof SpawnSnowstormParticlePacket || packet instanceof UnvalidatedPlaySoundS2CPacket;
        return anonymous && !canHear(player);
    }

    private static boolean isHidden(ServerPlayer player, int id) {
        Entity entity = player.level().getEntity(id);
        return entity != null && isHiddenFrom(entity, player);
    }
}
