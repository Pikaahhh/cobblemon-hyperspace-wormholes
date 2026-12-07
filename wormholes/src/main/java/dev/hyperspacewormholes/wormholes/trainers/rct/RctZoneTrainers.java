package dev.hyperspacewormholes.wormholes.trainers.rct;

import com.gitlab.srcmc.rctapi.api.RCTApi;
import com.gitlab.srcmc.rctapi.api.battle.BattleFormat;
import com.gitlab.srcmc.rctapi.api.battle.BattleRules;
import com.gitlab.srcmc.rctapi.api.battle.BattleState;
import com.gitlab.srcmc.rctapi.api.events.Events;
import com.gitlab.srcmc.rctapi.api.trainer.TrainerNPC;
import com.gitlab.srcmc.rctapi.api.trainer.TrainerPlayer;
import com.gitlab.srcmc.rctapi.api.trainer.TrainerRegistry;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.hyperspacewormholes.wormholes.Wormholes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.io.Reader;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The Radical Cobblemon Trainers side of the Ultra world trainers, loaded only when rctapi is installed (ZoneTrainers).
 * Registers players while they're online and each trainer in data/NAMESPACE/zone_trainers/*.json as an RCT NPC
 * trainer, and runs their battles (singles, no healing, an uncatchable copy of the team each time).
 */
public final class RctZoneTrainers {
    private static final RCTApi API = RCTApi.initInstance(Wormholes.MOD_ID);
    private static List<ZoneTrainerFile> files = List.of();

    private RctZoneTrainers() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ServerAboutToStartEvent event) -> API.getTrainerRegistry().init(event.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> load(event.getServer()));
        NeoForge.EVENT_BUS.addListener((OnDatapackSyncEvent event) -> {
            if (event.getPlayer() == null) load(event.getPlayerList().getServer());
        });
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent event) -> TrainerPosts.clear(true));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) player(player);
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> {
            if (!(event.getEntity() instanceof ServerPlayer player)) return;
            TrainerPosts.onDisconnect(player);
            API.getTrainerRegistry().unregisterById(trainerId(player));
        });
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> TrainerPosts.tick(event.getServer(), files));
        Wormholes.onEntityLoad(TrainerPosts::onLoad);
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangedDimensionEvent event) -> {
            ServerPlayer player = (ServerPlayer) event.getEntity();
            ServerLevel from = player.server.getLevel(event.getFrom());
            if (from != null) TrainerPosts.onLeave(player, from);
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.Clone event) -> {
            ServerPlayer old = (ServerPlayer) event.getOriginal();
            if (old.serverLevel() != event.getEntity().level()) TrainerPosts.onLeave(old, old.serverLevel());
        });
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.EntityInteract event) -> {
            if (event.getLevel().isClientSide() || !(event.getEntity() instanceof ServerPlayer player)) return;
            if (!TrainerPosts.isPost(event.getTarget())) return;
            if (event.getHand() == InteractionHand.MAIN_HAND) TrainerPosts.onUse(player, event.getTarget());
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
        });
        API.getEventContext().register(Events.BATTLE_ENDED, event -> ended(event.getValue()));
    }

    private static void load(MinecraftServer server) {
        TrainerRegistry registry = API.getTrainerRegistry();
        for (ZoneTrainerFile file : files) {
            for (ZoneTrainerFile.Person person : file.people()) registry.unregisterById(trainerId(file, person));
        }
        Gson gson = API.gsonBuilder().create();
        List<ZoneTrainerFile> loaded = new ArrayList<>();
        for (Map.Entry<ResourceLocation, Resource> entry : server.getResourceManager()
                .listResources("zone_trainers", path -> path.getPath().endsWith(".json")).entrySet()) {
            try (Reader reader = entry.getValue().openAsReader()) {
                JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
                ZoneTrainerFile file = ZoneTrainerFile.parse(entry.getKey(), json, gson);
                for (ZoneTrainerFile.Person person : file.people()) {
                    if (person.trainer() == null) continue;
                    try {
                        registry.registerNPC(trainerId(file, person), person.trainer());
                    } catch (RuntimeException e) {
                        Wormholes.LOGGER.error("Trainer {} in {} didn't register with RCT", person.id(), entry.getKey(), e);
                    }
                }
                loaded.add(file);
            } catch (Exception e) {
                Wormholes.LOGGER.error("Couldn't read zone trainers {}", entry.getKey(), e);
            }
        }
        files = List.copyOf(loaded);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) player(player);
        TrainerPosts.clear(false);
    }

    private static void player(ServerPlayer player) {
        TrainerRegistry registry = API.getTrainerRegistry();
        registry.unregisterById(trainerId(player));
        registry.registerPlayer(trainerId(player), player);
    }

    static String trainerId(ZoneTrainerFile file, ZoneTrainerFile.Person person) {
        return file.file().getPath().replace("zone_trainers/", "").replace(".json", "") + "/" + person.id();
    }

    private static String trainerId(ServerPlayer player) {
        return player.getUUID().toString();
    }

    /** Starts the battle between player and the person's RCT trainer, standing as entity; the battle's id, or null. */
    static @Nullable UUID start(ServerPlayer player, ZoneTrainerFile file, ZoneTrainerFile.Person person, LivingEntity entity) {
        TrainerRegistry registry = API.getTrainerRegistry();
        TrainerNPC npc = registry.getById(trainerId(file, person), TrainerNPC.class);
        if (npc == null) return null;
        TrainerPlayer trainer = registry.getById(trainerId(player), TrainerPlayer.class);
        if (trainer == null || trainer.getPlayer() != player) {
            player(player);
            trainer = registry.getById(trainerId(player), TrainerPlayer.class);
        }
        npc.setEntity(entity);
        try {
            return API.getBattleManager().startBattle(List.of(trainer), List.of(npc), BattleFormat.GEN_9_SINGLES, new BattleRules());
        } catch (RuntimeException e) {
            Wormholes.LOGGER.error("RCT couldn't start {}'s battle with {}", player.getName().getString(), person.id(), e);
            return null;
        }
    }

    private static void ended(BattleState state) {
        TrainerPosts.onBattleEnded(state.getBattle().getBattleId(),
                state.getWinners().stream().anyMatch(trainer -> trainer instanceof TrainerPlayer));
    }
}
