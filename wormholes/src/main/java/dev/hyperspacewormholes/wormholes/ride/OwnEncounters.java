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
            PrivateFights.clear();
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
        retrack(entity, level);
    }

    static void retrack(Entity entity, ServerLevel level) {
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

    private static @Nullable UUID getOwnerOrFighter(Entity entity) {
        UUID owner = getOwner(entity);
        return owner != null ? owner : PrivateFights.getFighterAgainst(entity);
    }

    // The one player who can see this, or null if everyone can. In a private fight that goes for anything they send out or throw too
    static @Nullable UUID getOnlyViewer(Entity entity) {
        if (PrivateFights.isEmpty() || entity.level().isClientSide()) return getOwner(entity);
        UUID viewer = getOwnerOrFighter(entity);
        if (viewer != null) return viewer;
        UUID player = getControllingPlayer(entity);
        return PrivateFights.isFighting(player) ? player : null;
    }

    private static boolean isNothingHidden() {
        return LOADED.isEmpty() && PrivateFights.isEmpty();
    }

    static List<PokemonEntity> getLoadedPokemon() {
        return LOADED.stream().filter(entity -> entity instanceof PokemonEntity).map(PokemonEntity.class::cast).toList();
    }

    private static @Nullable UUID getControllingPlayer(Entity entity) {
        if (entity instanceof Player) return entity.getUUID();
        UUID owner = getOwnerOrFighter(entity);
        if (owner != null) return owner;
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
        UUID onlyViewer = getOnlyViewer(entity);
        if (onlyViewer == null) onlyViewer = PrizeOwners.get(entity);
        return onlyViewer != null && (viewer == null || !onlyViewer.equals(getControllingPlayer(viewer)));
    }

    private static boolean belongsToOther(Entity entity, Entity other) {
        UUID onlyViewer = getOnlyViewer(entity);
        return onlyViewer != null && !onlyViewer.equals(getControllingPlayer(other));
    }

    public static boolean cannotInteract(@Nullable Entity a, @Nullable Entity b) {
        return a != null && b != null && a != b && !isNothingHidden() && (belongsToOther(a, b) || belongsToOther(b, a));
    }

    public static boolean ignoresDamage(Entity entity, DamageSource source) {
        if (isNothingHidden()) return false;
        Entity attacker = source.getEntity() != null ? source.getEntity() : source.getDirectEntity();
        if (attacker != null) return cannotInteract(entity, attacker);
        return getOnlyViewer(entity) != null && source.is(DamageTypeTags.IS_EXPLOSION);
    }

    public static <T extends Entity> List<T> filterHidden(@Nullable Entity viewer, List<T> entities) {
        if (viewer == null || isNothingHidden() || viewer.level().isClientSide()) return entities;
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
        UUID fighter = PrivateFights.getFighterInBattle(battle);
        if (fighter != null && !fighter.equals(player)) return false;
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

    public static void runForViewerOf(@Nullable Entity entity, Runnable action) {
        runForPlayer(entity == null || entity.level().isClientSide() ? null : getOnlyViewer(entity), action);
    }

    public static void runForPlayer(@Nullable UUID player, Runnable action) {
        if (player == null) {
            action.run();
            return;
        }
        UUID previousOwner = getCurrentOwner();
        CURRENT_OWNER.set(player);
        try {
            action.run();
        } finally {
            CURRENT_OWNER.set(previousOwner);
        }
    }

    public static void tickBattle(PokemonBattle battle, Runnable tick) {
        runForPlayer(PrivateFights.getFighterInBattle(battle), tick);
    }

    public static @Nullable UUID getCurrentOwner() {
        return CURRENT_OWNER.get();
    }

    public static boolean canHear(ServerPlayer player) {
        return getCurrentOwner() == null || getCurrentOwner().equals(player.getUUID());
    }

    public static void onTickStart(Entity entity) {
        tickingEntity = true;
        CURRENT_OWNER.set(isNothingHidden() ? null : getOnlyViewer(entity));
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
        if (isNothingHidden()) return false;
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
