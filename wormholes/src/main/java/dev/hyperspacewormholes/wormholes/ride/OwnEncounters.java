package dev.hyperspacewormholes.wormholes.ride;

import com.cobblemon.mod.common.api.Priority;
import com.cobblemon.mod.common.api.battles.model.PokemonBattle;
import com.cobblemon.mod.common.api.battles.model.actor.BattleActor;
import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.battles.pokemon.BattlePokemon;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.net.messages.client.animation.PlayPosableAnimationPacket;
import com.cobblemon.mod.common.net.messages.client.effect.RunPosableMoLangPacket;
import com.cobblemon.mod.common.net.messages.client.effect.SpawnSnowstormEntityParticlePacket;
import com.cobblemon.mod.common.net.messages.client.effect.SpawnSnowstormParticlePacket;
import com.cobblemon.mod.common.net.messages.client.sound.UnvalidatedPlaySoundS2CPacket;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.mixin.ChunkMapAccessor;
import kotlin.Unit;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.TraceableEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.entity.XpOrbTargetingEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Wormhole Pokemon that belong to one player, and are hidden from everyone else. */
public final class OwnEncounters {
    private static final Set<Entity> LOADED = ConcurrentHashMap.newKeySet();
    private static @Nullable UUID scope;
    private static @Nullable Thread scopeThread;
    private static boolean ticking;

    public interface Tracked {
        void hyperspace_wormholes$retrack(List<ServerPlayer> players);
    }

    private OwnEncounters() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> {
            LOADED.clear();
            scope = null;
        });
        NeoForge.EVENT_BUS.addListener((XpOrbTargetingEvent event) -> {
            UUID owner = owner(event.getXpOrb());
            if (owner == null) return;
            Player player = event.getXpOrb().level().getPlayerByUUID(owner);
            boolean near = player != null && !player.isSpectator() && player.distanceToSqr(event.getXpOrb()) <= 64;
            event.setFollowingPlayer(near ? player : null);
        });
        CobblemonEvents.BATTLE_STARTED_PRE.subscribe(Priority.HIGHEST, event -> {
            for (UUID player : event.getBattle().getPlayerUUIDs()) {
                if (!mayJoin(event.getBattle(), player)) event.cancel();
            }
            return Unit.INSTANCE;
        });
        CobblemonEvents.THROWN_POKEBALL_HIT.subscribe(Priority.HIGHEST, event -> {
            if (cannotInteract(event.getPokeBall(), event.getPokemon())) event.cancel();
            return Unit.INSTANCE;
        });
    }

    public static void onLoad(Entity entity) {
        if (owner(entity) != null) LOADED.add(entity);
    }

    public static void onUnload(Entity entity) {
        LOADED.remove(entity);
    }

    static void give(Entity entity, UUID owner) {
        entity.setData(Wormholes.OWN_PLAYER, owner);
        if (entity instanceof ItemEntity item) item.setTarget(owner);
        if (entity instanceof PokemonEntity pokemon) pokemon.setCountsTowardsSpawnCap(false);
        if (entity.level() instanceof ServerLevel level && level.getEntity(entity.getId()) == entity) {
            LOADED.add(entity);
            Object tracked = ((ChunkMapAccessor) level.getChunkSource().chunkMap).hyperspace_wormholes$entityMap().get(entity.getId());
            if (tracked instanceof Tracked t) t.hyperspace_wormholes$retrack(level.players());
        }
    }

    static void share(Entity entity, Entity of) {
        UUID owner = owner(of);
        if (owner != null) give(entity, owner);
    }

    public static @Nullable UUID owner(Entity entity) {
        return entity.getExistingDataOrNull(Wormholes.OWN_PLAYER);
    }

    private static boolean anyLoaded() {
        return !LOADED.isEmpty();
    }

    static List<PokemonEntity> loaded() {
        List<PokemonEntity> pokemon = new ArrayList<>();
        for (Entity entity : LOADED) {
            if (entity instanceof PokemonEntity p) pokemon.add(p);
        }
        return pokemon;
    }

    private static @Nullable UUID playerBehind(Entity entity) {
        if (entity instanceof Player) return entity.getUUID();
        UUID owner = owner(entity);
        if (owner != null) return owner;
        if (entity instanceof PokemonEntity pokemon && pokemon.getOwnerUUID() != null) return pokemon.getOwnerUUID();
        Entity from = null;
        if (entity instanceof TraceableEntity traceable) from = traceable.getOwner();
        else if (entity instanceof OwnableEntity ownable) from = ownable.getOwner();
        if (from instanceof PokemonEntity pokemon && pokemon.getOwnerUUID() != null) return pokemon.getOwnerUUID();
        if (!(from instanceof Player)) from = entity.getControllingPassenger();
        if (!(from instanceof Player)) from = entity.getFirstPassenger();
        return from instanceof Player ? from.getUUID() : null;
    }

    public static boolean hiddenFrom(Entity entity, @Nullable Entity viewer) {
        UUID owner = owner(entity);
        if (owner == null) owner = NecrozmaFight.prizeOwner(entity);
        return owner != null && (viewer == null || !owner.equals(playerBehind(viewer)));
    }

    public static boolean cannotInteract(@Nullable Entity a, @Nullable Entity b) {
        if (a == null || b == null || a == b || !anyLoaded()) return false;
        UUID ownerA = owner(a), ownerB = owner(b);
        return ownerA != null && !ownerA.equals(playerBehind(b)) || ownerB != null && !ownerB.equals(playerBehind(a));
    }

    public static boolean unhurt(Entity entity, DamageSource source) {
        if (!anyLoaded()) return false;
        Entity from = source.getEntity() != null ? source.getEntity() : source.getDirectEntity();
        return from != null ? cannotInteract(entity, from) : owner(entity) != null && source.is(DamageTypeTags.IS_EXPLOSION);
    }

    public static <T extends Entity> List<T> filterHidden(@Nullable Entity viewer, List<T> entities) {
        if (viewer == null || !anyLoaded() || viewer.level().isClientSide()) return entities;
        for (T entity : entities) {
            if (!cannotInteract(viewer, entity)) continue;
            List<T> kept = new ArrayList<>(entities);
            kept.removeIf(e -> cannotInteract(viewer, e));
            return kept;
        }
        return entities;
    }

    static @Nullable Player nearest(Entity entity, ServerLevel level, Vec3 at, double range) {
        UUID owner = owner(entity);
        if (owner == null) return level.getNearestPlayer(at.x, at.y, at.z, range, false);
        Player player = level.getPlayerByUUID(owner);
        if (player == null || player.isSpectator()) return null;
        return range >= 0 && player.distanceToSqr(at) >= range * range ? null : player;
    }

    private static boolean mayJoin(PokemonBattle battle, UUID player) {
        for (BattleActor actor : battle.getActors()) {
            for (BattlePokemon pokemon : actor.getPokemonList()) {
                PokemonEntity entity = pokemon.getEntity();
                UUID owner = entity == null ? null : owner(entity);
                if (owner != null && !owner.equals(player)) return false;
            }
        }
        return true;
    }

    public static boolean mayWatch(@Nullable PokemonBattle battle, ServerPlayer watcher) {
        return battle == null || mayJoin(battle, watcher.getUUID());
    }

    public static void runForOwner(@Nullable Entity entity, Runnable action) {
        UUID owner = entity == null || entity.level().isClientSide() ? null : owner(entity);
        if (owner == null) {
            action.run();
            return;
        }
        UUID before = scope();
        openScope(owner);
        try {
            action.run();
        } finally {
            scope = before;
        }
    }

    private static void openScope(UUID owner) {
        scope = owner;
        scopeThread = Thread.currentThread();
    }

    public static @Nullable UUID scope() {
        return scope != null && Thread.currentThread() == scopeThread ? scope : null;
    }

    public static boolean heard(ServerPlayer player) {
        UUID only = scope();
        return only == null || only.equals(player.getUUID());
    }

    public static void tickStarts(Entity entity) {
        ticking = true;
        scope = null;
        UUID owner = anyLoaded() ? owner(entity) : null;
        if (owner != null) openScope(owner);
    }

    public static void tickEnds() {
        ticking = false;
        scope = null;
    }

    public static void join(Entity projectile, Entity target) {
        UUID owner = owner(target);
        if (owner == null || target.level().isClientSide() || owner.equals(owner(projectile))) return;
        give(projectile, owner);
        if (ticking) openScope(owner);
    }

    public static void appears(Entity entity) {
        UUID only = scope();
        if (only == null || !(entity instanceof ItemEntity) && !(entity instanceof ExperienceOrb)) return;
        if (owner(entity) == null) give(entity, only);
    }

    public static boolean withheld(ServerPlayer player, Object packet) {
        if (!anyLoaded()) return false;
        if (packet instanceof PlayPosableAnimationPacket p) return hidden(player, p.getEntityId());
        if (packet instanceof RunPosableMoLangPacket p) return hidden(player, p.getEntityId());
        if (packet instanceof SpawnSnowstormEntityParticlePacket p) {
            return hidden(player, p.getSourceEntityId())
                    || p.getTargetedEntityId() != null && hidden(player, p.getTargetedEntityId());
        }
        return (packet instanceof SpawnSnowstormParticlePacket || packet instanceof UnvalidatedPlaySoundS2CPacket) && !heard(player);
    }

    private static boolean hidden(ServerPlayer player, int id) {
        Entity entity = player.level().getEntity(id);
        return entity != null && hiddenFrom(entity, player);
    }
}
