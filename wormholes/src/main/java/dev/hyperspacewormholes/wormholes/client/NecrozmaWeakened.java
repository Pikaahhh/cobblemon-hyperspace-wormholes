package dev.hyperspacewormholes.wormholes.client;

import com.cobblemon.mod.common.client.render.models.blockbench.PosableState;
import com.cobblemon.mod.common.client.render.models.blockbench.animation.PrimaryAnimation;
import com.cobblemon.mod.common.client.render.models.blockbench.bedrock.animation.*;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.client.cinematic.Cinematics;
import java.util.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

// A defeated Ultra Necrozma stays where it fell until the server changes its form. After that it's a weakened Necrozma,
// which keeps facing the same way and lies on the floor
public final class NecrozmaWeakened {
    private static final String MOTIONS = "necrozma_ultraburst";
    private static final String WEAKENED_POSE = "weakened";
    private static final String DEFEATED_POSE = "defeat_down";
    private static final String ULTRA = "ultra-fusion";
    private static final String DIM_ASPECT = "ultra-dim-3";
    private static final Set<String> FUSED_ASPECTS = Set.of("dusk-fusion", "dawn-fusion", ULTRA);
    private static final Map<PosableState, PrimaryAnimation> PLAYING = new WeakHashMap<>();
    private static final Map<Integer, Defeated> DEFEATED = new HashMap<>();
    private static final Map<Integer, Double> WEAKENED_FLOORS = new HashMap<>();
    private static final Map<Integer, Float> WEAKENED_YAWS = new HashMap<>();

    private record Defeated(Vec3 pos, float yaw, double floor) {}

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(NecrozmaWeakened::tick);
    }

    public static void keepDefeated(PokemonEntity necrozma, Vec3 pos, float yaw, double floor) {
        DEFEATED.put(necrozma.getId(), new Defeated(pos, yaw, floor));
    }

    public static boolean isAnyDefeated() {
        return !DEFEATED.isEmpty();
    }

    public static boolean isAnyOnFloor() {
        return isAnyDefeated() || !WEAKENED_FLOORS.isEmpty();
    }

    public static @Nullable Double getDefeatedFloor(int entityId) {
        Defeated defeated = DEFEATED.get(entityId);
        if (defeated == null) return null;
        return defeated.floor;
    }

    public static @Nullable Double getWeakenedFloor(int entityId) {
        return WEAKENED_FLOORS.get(entityId);
    }

    public static void release(int entityId) {
        DEFEATED.remove(entityId);
        WEAKENED_FLOORS.remove(entityId);
    }

    public static void startWeakened(PokemonEntity necrozma, float yaw, double floor) {
        WEAKENED_FLOORS.put(necrozma.getId(), floor);
        WEAKENED_YAWS.put(necrozma.getId(), yaw);
        face(necrozma, yaw);
        if (necrozma.getDelegate() instanceof PosableState state) playAnimation(state, WEAKENED_POSE, false);
    }

    private static void tick(Minecraft mc) {
        if (mc.player == null) {
            DEFEATED.clear();
            WEAKENED_YAWS.clear();
            WEAKENED_FLOORS.clear();
            return;
        }
        WEAKENED_YAWS.keySet().removeIf(id -> getWild(mc.level, id) == null);
        WEAKENED_FLOORS.keySet().removeIf(id -> {
            PokemonEntity necrozma = getWild(mc.level, id);
            return necrozma == null || isFused(necrozma);
        });
        holdDefeated(mc.level);
        if (mc.level.dimension() == Wormholes.ULTRA_MEGALOPOLIS) holdWeakened(mc);
        else WEAKENED_FLOORS.clear();
    }

    private static void holdDefeated(Level level) {
        DEFEATED.entrySet().removeIf(entry -> {
            PokemonEntity necrozma = getUltra(level, entry.getKey());
            if (necrozma == null) {
                WEAKENED_FLOORS.put(entry.getKey(), entry.getValue().floor);
                return true;
            }
            if (!Cinematics.isBoss(necrozma) && necrozma.getDelegate() instanceof PosableState state) {
                holdInPlace(necrozma, entry.getValue());
                playAnimation(state, DEFEATED_POSE, true);
            }
            return false;
        });
    }

    private static void holdWeakened(Minecraft mc) {
        List<PokemonEntity> weakened = mc.level.getEntitiesOfClass(PokemonEntity.class,
                mc.player.getBoundingBox().inflate(96),
                pokemon -> pokemon.getOwner() == null && !isFused(pokemon)
                        && pokemon.getPokemon().getSpecies().getName().equalsIgnoreCase("necrozma"));
        for (PokemonEntity pokemon : weakened) {
            if (!(pokemon.getDelegate() instanceof PosableState state)) continue;
            WEAKENED_FLOORS.computeIfAbsent(pokemon.getId(), id -> findFloor(pokemon.level(), pokemon.position()));
            float yaw = WEAKENED_YAWS.computeIfAbsent(pokemon.getId(), id -> pokemon.getYRot());
            if (!Cinematics.isBoss(pokemon)) face(pokemon, yaw);
            playAnimation(state, WEAKENED_POSE, true);
        }
    }

    private static @Nullable PokemonEntity getUltra(Level level, int id) {
        if (!(level.getEntity(id) instanceof PokemonEntity pokemon)) return null;
        if (pokemon.isRemoved() || !getAspects(pokemon).contains(ULTRA)) return null;
        return pokemon;
    }

    private static @Nullable PokemonEntity getWild(Level level, int id) {
        if (!(level.getEntity(id) instanceof PokemonEntity pokemon)) return null;
        if (pokemon.isRemoved() || pokemon.getOwner() != null) return null;
        return pokemon;
    }

    private static Set<String> getAspects(PokemonEntity pokemon) {
        return pokemon.getEntityData().get(PokemonEntity.getASPECTS());
    }

    static boolean isFused(PokemonEntity pokemon) {
        return !Collections.disjoint(getAspects(pokemon), FUSED_ASPECTS);
    }

    public static double findFloor(Level level, Vec3 pos) {
        for (int dy = 0; dy <= 6; dy++) {
            BlockPos floorPos = BlockPos.containing(pos.x, pos.y + 0.5, pos.z).below(dy);
            VoxelShape shape = level.getBlockState(floorPos).getCollisionShape(level, floorPos);
            if (shape.isEmpty()) continue;
            double top = floorPos.getY() + shape.max(Direction.Axis.Y);
            if (top <= pos.y + 0.5) return top;
            return pos.y;
        }
        return pos.y;
    }

    private static void face(PokemonEntity pokemon, float yaw) {
        turn(pokemon, yaw);
        pokemon.xRotO = 0;
        pokemon.setXRot(0);
    }

    private static void turn(PokemonEntity pokemon, float yaw) {
        pokemon.yBodyRotO = yaw;
        pokemon.yHeadRotO = yaw;
        pokemon.yRotO = yaw;
        pokemon.setYBodyRot(yaw);
        pokemon.setYHeadRot(yaw);
        pokemon.setYRot(yaw);
    }

    private static void holdInPlace(PokemonEntity pokemon, Defeated defeated) {
        pokemon.setPos(defeated.pos);
        pokemon.xo = defeated.pos.x;
        pokemon.yo = defeated.pos.y;
        pokemon.zo = defeated.pos.z;
        pokemon.setDeltaMovement(Vec3.ZERO);
        turn(pokemon, defeated.yaw);
        if (getAspects(pokemon).contains(DIM_ASPECT)) return;
        Set<String> aspects = new HashSet<>(getAspects(pokemon));
        aspects.removeIf(aspect -> aspect.startsWith("ultra-dim-"));
        aspects.add(DIM_ASPECT);
        pokemon.getEntityData().set(PokemonEntity.getASPECTS(), aspects);
    }

    private static void playAnimation(PosableState state, String name, boolean blend) {
        PrimaryAnimation playing = PLAYING.get(state);
        if (playing != null && state.getPrimaryAnimation() == playing && isNamed(playing, name)) return;
        BedrockAnimation animation =
                BedrockAnimationRepository.INSTANCE.getAnimationOrNull(MOTIONS, "animation." + MOTIONS + "." + name);
        if (animation == null) return;
        boolean blendIn = blend && playing == null;
        PrimaryAnimation primary = new PrimaryAnimation(new BedrockActiveAnimation(animation), t -> 1f, Set.of(), blendIn);
        state.addPrimaryAnimation(primary);
        PLAYING.put(state, primary);
    }

    private static boolean isNamed(PrimaryAnimation animation, String name) {
        return animation.getAnimation() instanceof BedrockActiveAnimation active
                && active.getAnimation().getName().endsWith("." + name);
    }
}
