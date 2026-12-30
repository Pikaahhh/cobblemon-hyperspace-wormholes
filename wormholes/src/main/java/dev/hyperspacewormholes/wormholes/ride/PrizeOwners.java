package dev.hyperspacewormholes.wormholes.ride;

import com.cobblemon.mod.common.api.Priority;
import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.api.pokeball.catching.CaptureContext;
import java.util.*;
import kotlin.Unit;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import org.jetbrains.annotations.Nullable;

// Everyone who beats a boss gets their own one to catch. Nobody else can see it and their balls don't work on it
public final class PrizeOwners {
    private static final Map<Entity, UUID> OWNERS = new HashMap<>();

    private PrizeOwners() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> OWNERS.clear());
        CobblemonEvents.THROWN_POKEBALL_HIT.subscribe(Priority.HIGHEST, event -> {
            UUID owner = OWNERS.get(event.getPokemon());
            boolean isOwner = event.getPokeBall().getOwner() instanceof ServerPlayer thrower && thrower.getUUID().equals(owner);
            if (owner != null && !isOwner) event.cancel();
            return Unit.INSTANCE;
        });
        CobblemonEvents.POKE_BALL_CAPTURE_CALCULATED.subscribe(Priority.LOWEST, event -> {
            if (isPrize(event.getPokemonEntity())) event.setCaptureResult(new CaptureContext(4, true, false));
            return Unit.INSTANCE;
        });
    }

    public static void add(Entity prize, UUID owner) {
        OWNERS.put(prize, owner);
    }

    public static void remove(Entity prize) {
        OWNERS.remove(prize);
    }

    static boolean isPrize(Entity entity) {
        return OWNERS.containsKey(entity);
    }

    static @Nullable UUID get(Entity prize) {
        return OWNERS.get(prize);
    }
}
