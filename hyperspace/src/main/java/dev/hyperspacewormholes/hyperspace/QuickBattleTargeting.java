package dev.hyperspacewormholes.hyperspace;

import com.cobblemon.mod.common.api.moves.*;
import com.cobblemon.mod.common.client.CobblemonClient;
import com.cobblemon.mod.common.client.render.models.blockbench.PosableState;
import com.cobblemon.mod.common.client.render.models.blockbench.bedrock.animation.*;
import com.cobblemon.mod.common.client.render.models.blockbench.repository.VaryingModelRepository;
import com.cobblemon.mod.common.client.storage.ClientStorageManager;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.mojang.blaze3d.platform.InputConstants;
import dev.hyperspacewormholes.hyperspace.mixin.MinecraftAccessor;
import dev.hyperspacewormholes.wormholes.ride.ItemAnalyser;
import java.util.*;
import java.util.stream.IntStream;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.*;
import net.fabricmc.fabric.api.client.rendering.v1.*;
import net.minecraft.client.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

public class QuickBattleTargeting {
    private static final KeyMapping TARGET_KEY = createKey("target", InputConstants.Type.MOUSE, GLFW.GLFW_MOUSE_BUTTON_MIDDLE);
    private static final int MOVE_SLOTS = 4;
    static final List<KeyMapping> MOVE_KEYS = IntStream.range(0, MOVE_SLOTS)
            .mapToObj(slot -> createKey("move" + (slot + 1), InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_1 + slot)).toList();
    private static final int ASK_TICKS = 20;
    private static final double RANGE = 8;
    private static final double AIM_CONE = Math.cos(Math.toRadians(20));

    public static int targetId = -1;
    static @Nullable BlockPos monitor;
    private static Optional<UUID> lastSelectedId = Optional.empty();
    private static boolean aiming;
    private static boolean holding;
    private static boolean busy;
    private static boolean targetWasDown;
    private static int aimTicks;
    static List<QuickBattlePackets.MoveInfo> moves = List.of();
    static final int[] cooldowns = new int[MOVE_SLOTS];
    private static final boolean[] moveWasDown = new boolean[MOVE_SLOTS];

    static {
        MoveKeys.keys = MOVE_KEYS;
        KeyMapping.resetMapping();
    }

    private static KeyMapping createKey(String name, InputConstants.Type type, int code) {
        return KeyBindingHelper.registerKeyBinding(new KeyMapping("key.hyperspace_wormholes." + name, type, code,
                "key.categories.hyperspace_wormholes"));
    }

    public static void register() {
        ClientTickEvents.START_CLIENT_TICK.register(QuickBattleTargeting::tick);
        ClientPlayNetworking.registerGlobalReceiver(QuickBattlePackets.MoveList.TYPE, (packet, context) -> {
            moves = packet.moves();
            busy = packet.busy();
            for (int slot = 0; slot < MOVE_SLOTS; slot++) {
                cooldowns[slot] = slot < moves.size() ? moves.get(slot).cooldown() : 0;
            }
        });
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            moves = List.of();
            busy = false;
        });
        HudRenderCallback.EVENT.register(QuickBattleHud::render);
        WorldRenderEvents.AFTER_ENTITIES.register(TargetBrackets::render);
    }

    static boolean canAttack() {
        return aiming && (targetId >= 0 || monitor != null);
    }

    private static void tick(Minecraft mc) {
        for (int slot = 0; slot < MOVE_SLOTS; slot++) {
            if (cooldowns[slot] > 0) cooldowns[slot]--;
        }
        boolean wasAiming = aiming;
        updateAiming(mc);
        // Has to run every tick or old clicks would all go off the next time you aim
        boolean[] pressed = new boolean[MOVE_SLOTS];
        for (int slot = 0; slot < MOVE_SLOTS; slot++) pressed[slot] = wasMovePressed(mc, slot);
        if (!aiming) {
            targetId = -1;
            monitor = null;
            moves = List.of();
            return;
        }
        // The move keys would swap your hotbar slot too
        for (KeyMapping hotbar : mc.options.keyHotbarSlots) {
            if (MOVE_KEYS.stream().anyMatch(hotbar::same)) consumeClicks(hotbar);
        }

        Optional<UUID> selectedId = getSelectedId();
        aimTicks++;
        if (!wasAiming || aimTicks >= ASK_TICKS || !selectedId.equals(lastSelectedId)) {
            lastSelectedId = selectedId;
            aimTicks = 0;
            QuickBattleHud.updateMoneyCorner();
            if (ClientPlayNetworking.canSend(QuickBattlePackets.Aim.TYPE)) ClientPlayNetworking.send(new QuickBattlePackets.Aim(selectedId));
        }
        monitor = findAimedMonitor(mc);
        targetId = monitor != null ? -1 : findTarget(mc);
        if (!canAttack()) return;
        PokemonEntity pokemon = findAttacker(mc);
        for (int slot = 0; slot < MOVE_SLOTS; slot++) {
            if (pressed[slot] && isUsable(slot)) attack(pokemon, slot, selectedId);
        }
    }

    private static void attack(PokemonEntity pokemon, int slot, Optional<UUID> selectedId) {
        if (!ClientPlayNetworking.canSend(QuickBattlePackets.BallAttack.TYPE)) return;
        MoveTemplate move = getMove(slot);
        int contactTicks = getContactTicks(pokemon, move);
        boolean canRun = canRun(pokemon);
        if (monitor == null) {
            ClientPlayNetworking.send(new QuickBattlePackets.BallAttack(targetId, slot, contactTicks, selectedId, canRun));
        } else {
            ClientPlayNetworking.send(new QuickBattlePackets.MonitorAttack(monitor, slot, contactTicks, selectedId, canRun));
        }
        cooldowns[slot] = QuickBattles.getCooldown(move);
        busy = true;
    }

    private static void updateAiming(Minecraft mc) {
        boolean sharesKey = TARGET_KEY.same(mc.options.keyPickItem);
        boolean clicked = consumeClicks(TARGET_KEY) + (sharesKey ? consumeClicks(mc.options.keyPickItem) : 0) > 0;
        boolean held = isKeyDown(mc, TARGET_KEY);
        boolean pressed = clicked || held && !targetWasDown && mc.screen == null;
        targetWasDown = held;
        boolean ready = (pressed || held && holding) && mc.player != null && mc.level != null && mc.screen == null
                && CobblemonClient.INSTANCE.getBattle() == null && findAttacker(mc) != null;
        if (pressed) {
            boolean onBlock = mc.hitResult != null && mc.hitResult.getType() == HitResult.Type.BLOCK;
            holding = ready && (!onBlock || findTarget(mc) >= 0 || findAimedMonitor(mc) != null);
            if (sharesKey && clicked && !holding) ((MinecraftAccessor) mc).hyperspace_wormholes$pickBlock();
        }
        holding &= held;
        aiming = ready && holding;
    }

    private static int consumeClicks(KeyMapping key) {
        int clicks = 0;
        while (key.consumeClick()) clicks++;
        return clicks;
    }

    // Shared keys sometimes miss their clicks
    private static boolean wasMovePressed(Minecraft mc, int slot) {
        boolean clicked = consumeClicks(MOVE_KEYS.get(slot)) > 0;
        boolean wasDown = moveWasDown[slot];
        moveWasDown[slot] = mc.screen == null && isKeyDown(mc, MOVE_KEYS.get(slot));
        return clicked || moveWasDown[slot] && !wasDown;
    }

    private static boolean isKeyDown(Minecraft mc, KeyMapping mapping) {
        InputConstants.Key key = KeyBindingHelper.getBoundKeyOf(mapping);
        long window = mc.getWindow().getWindow();
        if (key.getType() == InputConstants.Type.MOUSE) return GLFW.glfwGetMouseButton(window, key.getValue()) == GLFW.GLFW_PRESS;
        return key.getType() == InputConstants.Type.KEYSYM && key.getValue() >= 0 && InputConstants.isKeyDown(window, key.getValue());
    }

    private static int getContactTicks(PokemonEntity pokemon, MoveTemplate move) {
        String species = pokemon.getPokemon().getSpecies().getResourceIdentifier().getPath();
        for (String name : MoveTimeline.getAnimations(move.getName(), QuickBattles.isPhysical(move))) {
            BedrockAnimation animation = BedrockAnimationRepository.INSTANCE.getAnimationOrNull(species,
                    "animation." + species + "." + name);
            if (animation != null) return Math.max(1, (int) Math.round(animation.getAnimationLength() * 20 * 0.5));
        }
        return -1;
    }

    private static boolean canRun(PokemonEntity pokemon) {
        if (!(pokemon.getDelegate() instanceof PosableState state)) return false;
        try {
            return VaryingModelRepository.INSTANCE.getPoser(pokemon.getPokemon().getSpecies().getResourceIdentifier(), state)
                    .getPoses().keySet()
                    .stream().map(pose -> pose.toLowerCase(Locale.ROOT))
                    .anyMatch(pose -> !pose.contains("ride") && (pose.contains("run") || pose.contains("sprint")));
        } catch (RuntimeException e) {
            return false;
        }
    }

    static MoveTemplate getMove(int slot) {
        return Moves.getByName(moves.get(slot).name());
    }

    static boolean isUsable(int slot) {
        return !busy && slot < moves.size() && getMove(slot) != null && QuickBattles.canUseQuickly(getMove(slot))
                && moves.get(slot).pp() > 0 && cooldowns[slot] <= 0;
    }

    private static Optional<UUID> getSelectedId() {
        ClientStorageManager storage = CobblemonClient.INSTANCE.getStorage();
        return Optional.ofNullable(storage.getParty().get(storage.getSelectedSlot())).map(Pokemon::getUuid);
    }

    private static PokemonEntity findAttacker(Minecraft mc) {
        return QuickBattles.findSentOut(mc.player, getSelectedId());
    }

    private static @Nullable BlockPos findAimedMonitor(Minecraft mc) {
        Vec3 eye = mc.player.getEyePosition();
        Vec3 end = eye.add(mc.player.getViewVector(1f).scale(RANGE));
        BlockHitResult hit = mc.level.clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, mc.player));
        if (hit.getType() != HitResult.Type.BLOCK) return null;
        if (!ItemAnalyser.isMonitor(mc.level.getBlockState(hit.getBlockPos()))) return null;
        return hit.getBlockPos();
    }

    private static int findTarget(Minecraft mc) {
        Vec3 eye = mc.player.getEyePosition();
        int bestId = -1;
        double bestDot = AIM_CONE;
        List<Entity> targets = mc.level.getEntities(mc.player, mc.player.getBoundingBox().inflate(RANGE),
                entity -> entity instanceof FloatingBall ball && ball.belongsTo(mc.player) || QuickBattles.wild(entity));
        for (Entity entity : targets) {
            Vec3 centre = entity.getBoundingBox().getCenter();
            Vec3 direction = centre.subtract(eye);
            double dot = direction.normalize().dot(mc.player.getViewVector(1f));
            if (direction.lengthSqr() > RANGE * RANGE || dot <= bestDot) continue;
            ClipContext line = new ClipContext(eye, centre, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mc.player);
            if (mc.level.clip(line).getType() != HitResult.Type.MISS) continue;
            bestId = entity.getId();
            bestDot = dot;
        }
        return bestId;
    }
}
