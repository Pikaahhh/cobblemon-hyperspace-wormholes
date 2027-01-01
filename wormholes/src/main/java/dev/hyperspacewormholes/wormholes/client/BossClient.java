package dev.hyperspacewormholes.wormholes.client;

import com.cobblemon.mod.common.api.battles.model.actor.ActorType;
import com.cobblemon.mod.common.battles.Targetable;
import com.cobblemon.mod.common.client.CobblemonClient;
import com.cobblemon.mod.common.client.battle.*;
import com.cobblemon.mod.common.client.battle.animations.MoveTileOffscreenAnimation;
import com.cobblemon.mod.common.client.gui.battle.subscreen.BattleTargetSelection;
import com.google.common.collect.Iterables;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.boss.*;
import dev.hyperspacewormholes.wormholes.client.cinematic.*;
import dev.hyperspacewormholes.wormholes.network.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.network.chat.*;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;

public final class BossClient {
    private static final Map<UUID, Integer> ENTITY_IDS = new ConcurrentHashMap<>();
    private static final Map<Integer, BossCamera> CAMERAS = new ConcurrentHashMap<>();
    private static volatile int waitState;
    private static boolean isSeenSent;

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(BossLinkPayload.TYPE,
                (payload, context) -> setLink(payload.pokemon(), payload.entityId()));
        ClientPlayNetworking.registerGlobalReceiver(BossCameraPayload.TYPE,
                (payload, context) -> CAMERAS.put(payload.entityId(), payload.camera()));
        ClientPlayNetworking.registerGlobalReceiver(BossCameraCopyPayload.TYPE,
                (payload, context) -> context.client().keyboardHandler.setClipboard(payload.text()));
        ClientPlayNetworking.registerGlobalReceiver(BossWaitPayload.TYPE, (payload, context) -> {
            waitState = payload.state();
            Wormholes.LOGGER.debug("[boss] client waiting state {}", payload.state());
        });
        ClientPlayNetworking.registerGlobalReceiver(BossSlotsPayload.TYPE, (payload, context) -> setWildSlots(payload.count()));
        // Nothing to do here but the server still sends it
        ClientPlayNetworking.registerGlobalReceiver(BossBanPayload.TYPE, (payload, context) -> {});
        ClientTickEvents.END_CLIENT_TICK.register(BossClient::tellWhenSeen);
        WormholesClient.onDisconnect(() -> {
            ENTITY_IDS.clear();
            CAMERAS.clear();
            waitState = BossWaitPayload.NONE;
        });
    }

    private static void setLink(UUID pokemon, int entityId) {
        Wormholes.LOGGER.debug("[boss] client link {} -> {}", pokemon, entityId);
        if (entityId >= 0) {
            ENTITY_IDS.put(pokemon, entityId);
            return;
        }
        Integer old = ENTITY_IDS.remove(pokemon);
        if (old != null && !ENTITY_IDS.containsValue(old)) CAMERAS.remove(old);
    }

    public static @Nullable Entity getEntity(UUID pokemon) {
        Integer id = ENTITY_IDS.get(pokemon);
        if (id == null) return null;
        return Minecraft.getInstance().level.getEntity(id);
    }

    public static @Nullable BossCamera getCamera(Entity boss) {
        return CAMERAS.get(boss.getId());
    }

    private static void tellWhenSeen(Minecraft mc) {
        if (waitState != BossWaitPayload.PLAYERS) isSeenSent = false;
        if (waitState != BossWaitPayload.PLAYERS || isSeenSent || !hasSeenEverything(mc)) return;
        isSeenSent = true;
        ClientPlayNetworking.send(new BossSeenPayload());
    }

    private static boolean hasSeenEverything(Minecraft mc) {
        if (mc.player == null || CobblemonClient.INSTANCE.getBattle() == null || mc.screen instanceof ReceivingLevelScreen) return false;
        if (BossTransition.hidesUi() || UltraBurstCinematic.isShowing() || Cinematics.isShowing()) return false;
        return mc.level.hasChunkAt(mc.player.blockPosition());
    }

    public static @Nullable MutableComponent getWaitHint() {
        ClientBattle battle = CobblemonClient.INSTANCE.getBattle();
        if (battle == null || battle.getMustChoose() || battle.getSpectating()) return null;
        if (waitState == BossWaitPayload.PLAYERS && isSeenSent) {
            return Component.translatableWithFallback("hyperspace_wormholes.boss.waiting_players",
                    "Waiting for everyone to be ready…");
        }
        if (waitState != BossWaitPayload.PICKS) return null;
        return Component.translatableWithFallback("hyperspace_wormholes.boss.waiting_picks",
                "Waiting for all moves to be selected…");
    }

    public static boolean isUneven(ActiveClientBattlePokemon own) {
        int slots = Iterables.size(own.getSidePokemon());
        int foes = own.getAllActivePokemon().size() - slots;
        return own.getFormat().getBattleType().getPokemonPerSide() > 1 && (slots == 1 || slots != foes);
    }

    public static boolean isStanding(ActiveClientBattlePokemon slot) {
        ClientBattlePokemon pokemon = slot.getBattlePokemon();
        if (pokemon == null || pokemon.getHpValue() <= 0) return false;
        boolean isLeaving = slot.getAnimations().size() == 1
                && slot.getAnimations().peek() instanceof MoveTileOffscreenAnimation;
        return !isLeaving;
    }

    private static List<Targetable> getStanding(List<Targetable> targets) {
        return targets.stream()
                .filter(target -> target instanceof ActiveClientBattlePokemon slot && isStanding(slot)).toList();
    }

    public static boolean hasNothingToPick(BattleTargetSelection picker) {
        ActiveClientBattlePokemon own = picker.getRequest().getActivePokemon();
        if (!isUneven(own)) return false;
        long foes = own.getAllActivePokemon().stream().filter(slot -> !slot.isAllied(own) && isStanding(slot)).count();
        List<Targetable> targets = picker.getSelectableTargetList();
        return foes == 1 && (targets == null || getStanding(targets).size() == 1);
    }

    public static @Nullable String getOnlyTarget(BattleTargetSelection picker) {
        List<Targetable> targets = picker.getSelectableTargetList();
        if (targets == null) return null;
        return getStanding(targets).getFirst().getPNX();
    }

    private static void setWildSlots(int count) {
        ClientBattle battle = CobblemonClient.INSTANCE.getBattle();
        if (battle == null) return;
        for (ClientBattleSide side : battle.getSides()) {
            for (ClientBattleActor actor : side.getActors()) {
                if (actor.getType() != ActorType.WILD) continue;
                List<ActiveClientBattlePokemon> active = actor.getActivePokemon();
                while (active.size() < count) active.add(new ActiveClientBattlePokemon(actor, null));
                while (active.size() > count) active.removeLast();
            }
        }
    }
}
