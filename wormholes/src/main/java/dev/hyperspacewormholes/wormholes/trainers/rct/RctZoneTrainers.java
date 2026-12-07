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
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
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
        ServerLifecycleEvents.SERVER_STARTING.register(server -> API.getTrainerRegistry().init(server));
        ServerLifecycleEvents.SERVER_STARTED.register(RctZoneTrainers::load);
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, manager, success) -> {
            if (success) load(server);
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> TrainerPosts.clear(true));
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> player(handler.getPlayer()));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            TrainerPosts.onDisconnect(handler.getPlayer());
            API.getTrainerRegistry().unregisterById(trainerId(handler.getPlayer()));
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> TrainerPosts.tick(server, files));
        ServerEntityEvents.ENTITY_LOAD.register(TrainerPosts::onLoad);
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, from, to) -> TrainerPosts.onLeave(player, from));
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (level.isClientSide || !(player instanceof ServerPlayer serverPlayer)) return InteractionResult.PASS;
            if (!TrainerPosts.isPost(entity)) return InteractionResult.PASS;
            if (hand == InteractionHand.MAIN_HAND) TrainerPosts.onUse(serverPlayer, entity);
            return InteractionResult.SUCCESS;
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
