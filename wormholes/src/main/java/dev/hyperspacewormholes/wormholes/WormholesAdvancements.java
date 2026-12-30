package dev.hyperspacewormholes.wormholes;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.hyperspacewormholes.hyperspace.HyperspaceAdvancements;
import java.util.*;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.minecraft.advancements.*;
import net.minecraft.advancements.critereon.*;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.*;
import net.minecraft.server.advancements.AdvancementVisibilityEvaluator;
import net.minecraft.server.level.*;
import net.minecraft.world.level.Level;

public class WormholesAdvancements extends SimpleCriterionTrigger<WormholesAdvancements.Event> {
    public static final ResourceLocation ROOT = Wormholes.id("wormholes/root");
    public static final Set<ResourceLocation> TABS = Set.of(ROOT, HyperspaceAdvancements.ROOT);
    private static final Set<ResourceLocation> VISIBLE_FROM_START = Set.of(ROOT, Wormholes.id("wormholes/magical_summoner"),
            Wormholes.id("wormholes/cosmic_filling"), Wormholes.id("wormholes/sun_and_moon"), Wormholes.id("wormholes/ride_of_your_life"));
    public static final List<ResourceKey<Level>> ULTRA_WORLDS = List.of(Wormholes.ULTRA_WARP, Wormholes.ULTRA_DEEP_SEA,
            Wormholes.ULTRA_JUNGLE, Wormholes.ULTRA_PLANT, Wormholes.ULTRA_DESERT, Wormholes.ULTRA_CRATER,
            Wormholes.ULTRA_MEGALOPOLIS, Wormholes.ULTRA_RUIN, Wormholes.ULTRA_FOREST, Wormholes.WILDS_CLIFF,
            Wormholes.WILDS_CRAG, Wormholes.WILDS_CAVE, Wormholes.WILDS_WATER);
    public static final AttachmentType<List<ResourceLocation>> VISITED = AttachmentRegistry.create(Wormholes.id("ultra_worlds_visited"),
            builder -> builder.persistent(ResourceLocation.CODEC.listOf()).copyOnDeath());
    private static final WormholesAdvancements TRIGGER = new WormholesAdvancements();

    public record Event(Optional<ContextAwarePredicate> player, String event) implements SimpleCriterionTrigger.SimpleInstance {
        public static final Codec<Event> CODEC = RecordCodecBuilder.create(i -> i.group(
                EntityPredicate.ADVANCEMENT_CODEC.optionalFieldOf("player").forGetter(Event::player),
                Codec.STRING.fieldOf("event").forGetter(Event::event)).apply(i, Event::new));
    }

    public static void register() {
        Registry.register(BuiltInRegistries.TRIGGER_TYPES, Wormholes.id("wormholes"), TRIGGER);
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, origin, destination) ->
                onWorldEntered(player, destination));
    }

    @Override
    public Codec<Event> codec() {
        return Event.CODEC;
    }

    public static void onMachineUsed(ServerPlayer player) {
        fire(player, "machine");
    }

    public static void onPokemonSummoned(ServerPlayer player) {
        fire(player, "summoned");
    }

    public static void onJarCharged(ServerPlayer player) {
        fire(player, "jar");
    }

    public static void onCosmogSummoned(ServerPlayer player) {
        fire(player, "cosmog");
    }

    public static void onRideStarted(ServerPlayer player) {
        fire(player, "ride");
    }

    public static void onWormholeEntered(ServerPlayer player, int rings) {
        if (rings >= 3) fire(player, "rings");
    }

    public static void onUltraNecrozmaBeaten(ServerPlayer player) {
        fire(player, "ultra_necrozma");
    }

    private static void onWorldEntered(ServerPlayer player, ServerLevel destination) {
        ResourceKey<Level> dimension = destination.dimension();
        if (!ULTRA_WORLDS.contains(dimension)) return;
        List<ResourceLocation> visited = new ArrayList<>(player.getAttachedOrElse(VISITED, List.of()));
        if (!visited.contains(dimension.location())) {
            visited.add(dimension.location());
            player.setAttached(VISITED, List.copyOf(visited));
        }
        if (ULTRA_WORLDS.stream().allMatch(world -> visited.contains(world.location()))) fire(player, "ultra_worlds");
    }

    private static void fire(ServerPlayer player, String event) {
        TRIGGER.trigger(player, instance -> instance.event.equals(event));
    }

    public static boolean updateVisibility(AdvancementNode node, Predicate<AdvancementNode> isDone,
                                     AdvancementVisibilityEvaluator.Output output) {
        boolean anyDone = isDone.test(node);
        for (AdvancementNode child : node.children()) {
            anyDone |= updateVisibility(child, isDone, output);
        }

        AdvancementNode parent = node.parent();
        boolean hidden = node.advancement().display().map(DisplayInfo::isHidden).orElse(true);
        boolean isNext = parent == null || VISIBLE_FROM_START.contains(node.holder().id()) || isDone.test(parent);
        output.accept(node, anyDone || !hidden && isNext);
        return anyDone;
    }
}
