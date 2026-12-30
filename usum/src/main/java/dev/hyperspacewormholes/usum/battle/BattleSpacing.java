package dev.hyperspacewormholes.usum.battle;

import com.cobblemon.mod.common.api.Priority;
import com.cobblemon.mod.common.api.battles.model.PokemonBattle;
import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.battles.BattleSide;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.hyperspacewormholes.usum.MoveFx;
import dev.hyperspacewormholes.wormholes.boss.Bosses;
import java.util.*;
import kotlin.Unit;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

public final class BattleSpacing {
    private static final float TURN_SPEED = 14f;
    private static final List<PokemonBattle> battles = new ArrayList<>();

    public static void init(IEventBus modBus) {
        CobblemonEvents.BATTLE_STARTED_POST.subscribe(Priority.NORMAL, event -> {
            battles.add(event.getBattle());
            return Unit.INSTANCE;
        });
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, event -> tick());
    }

    private static void tick() {
        battles.removeIf(PokemonBattle::getEnded);
        Map<PokemonEntity, Set<Entity>> foes = new HashMap<>();
        for (PokemonBattle battle : battles) {
            for (BattleSide side : battle.getSides()) {
                List<PokemonEntity> opponents = MoveFx.getPokemonOnField(side.getOppositeSide().getActivePokemon());
                opponents.removeIf(Entity::isRemoved);
                for (PokemonEntity boss : MoveFx.getPokemonOnField(side.getActivePokemon())) {
                    if (canTurn(boss)) foes.computeIfAbsent(boss, b -> new LinkedHashSet<>()).addAll(opponents);
                }
            }
        }
        foes.forEach(BattleSpacing::faceTarget);
    }

    private static boolean canTurn(PokemonEntity entity) {
        Set<String> tags = entity.getTags();
        if (entity.isRemoved() || entity.isVehicle() || entity.isPassenger()) return false;
        return tags.contains("hyperspace_wormholes.boss") && !tags.contains("hyperspace_wormholes.necrozma_boss")
                && !tags.contains("hyperspace_wormholes.stays_put");
    }

    private static void faceTarget(PokemonEntity boss, Set<Entity> foes) {
        foes.removeIf(foe -> foe.level() != boss.level());
        if (foes.isEmpty()) return;
        Entity target = Bosses.getTarget(boss);
        boolean hasTarget = target != null && !target.isRemoved() && target.level() == boss.level();
        Vec3 lookAt = hasTarget ? target.position() : MoveFx.getCentre(foes);
        Vec3 direction = lookAt.subtract(boss.position());
        if (direction.horizontalDistanceSqr() < 1e-4) return;
        float targetYaw = (float) (Mth.atan2(direction.z, direction.x) * Mth.RAD_TO_DEG) - 90f;
        float yaw = Mth.approachDegrees(boss.getYRot(), targetYaw, TURN_SPEED);
        boss.setYRot(yaw);
        boss.setYBodyRot(yaw);
        boss.setYHeadRot(yaw);
    }
}
