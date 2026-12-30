package dev.hyperspacewormholes.hyperspace;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.advancements.*;
import net.minecraft.advancements.critereon.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec2;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

public class HyperspaceAdvancements extends SimpleCriterionTrigger<HyperspaceAdvancements.Event> {
    public static final ResourceLocation ROOT = Hyperspace.id("hyperspace/root");
    private static final HyperspaceAdvancements TRIGGER = new HyperspaceAdvancements();
    private static final DeferredRegister<CriterionTrigger<?>> TRIGGERS =
            DeferredRegister.create(Registries.TRIGGER_TYPE, Hyperspace.MOD_ID);

    // Minecraft always lays these out itself and the files can't change that, so they get moved afterwards
    private static final Map<String, Vec2> POSITIONS = Map.ofEntries(
            Map.entry("hyperspace/root", new Vec2(0, 0)),
            Map.entry("hyperspace/enter_hyperspace", new Vec2(1.5f, 0)),
            Map.entry("hyperspace/legendary_encounter", new Vec2(2.9f, -2.2f)),
            Map.entry("hyperspace/hoopa_unbound", new Vec2(4.5f, -2.6f)),
            Map.entry("hyperspace/untapped_power", new Vec2(3.7f, -1.1f)),
            Map.entry("hyperspace/taskmaster", new Vec2(4.1f, 0)),
            Map.entry("hyperspace/quite_dazzling", new Vec2(3.7f, 1.1f)),
            Map.entry("hyperspace/poppin_time", new Vec2(2.9f, 2.2f)),
            Map.entry("hyperspace/golden_glow", new Vec2(4.5f, 2.3f)),
            Map.entry("hyperspace/professional_popper", new Vec2(4.1f, 3.4f)),

            Map.entry("wormholes/root", new Vec2(0, 0)),
            Map.entry("wormholes/magical_summoner", new Vec2(1.6f, -1.4f)),
            Map.entry("wormholes/cosmic_filling", new Vec2(3.2f, 0)),
            Map.entry("wormholes/sun_and_moon", new Vec2(4.8f, -1.4f)),
            Map.entry("wormholes/ride_of_your_life", new Vec2(6.4f, 0)),
            Map.entry("wormholes/maximum_rings", new Vec2(8, -1.4f)),
            Map.entry("wormholes/no_location_untouched", new Vec2(8.4f, 0)),
            Map.entry("wormholes/light_recaptured", new Vec2(8, 1.4f)));

    public record Event(Optional<ContextAwarePredicate> player, String event) implements SimpleCriterionTrigger.SimpleInstance {
        public static final Codec<Event> CODEC = RecordCodecBuilder.create(i -> i.group(
                EntityPredicate.ADVANCEMENT_CODEC.optionalFieldOf("player").forGetter(Event::player),
                Codec.STRING.fieldOf("event").forGetter(Event::event)).apply(i, Event::new));
    }

    public static void register(IEventBus modBus) {
        TRIGGERS.register("hyperspace", () -> TRIGGER);
        TRIGGERS.register(modBus);
    }

    @Override
    public Codec<Event> codec() { return Event.CODEC; }

    public static void fire(ServerPlayer player, String event) {
        TRIGGER.trigger(player, conditions -> conditions.event().equals(event));
    }

    public static void setPositions(AdvancementNode node) {
        ResourceLocation id = node.holder().id();
        if (id.getNamespace().equals(Hyperspace.MOD_ID) && POSITIONS.containsKey(id.getPath())) {
            Vec2 position = POSITIONS.get(id.getPath());
            node.advancement().display().ifPresent(display -> display.setLocation(position.x, position.y));
        }
        node.children().forEach(HyperspaceAdvancements::setPositions);
    }
}
