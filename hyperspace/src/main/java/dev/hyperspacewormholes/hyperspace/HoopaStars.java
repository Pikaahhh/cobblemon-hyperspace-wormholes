package dev.hyperspacewormholes.hyperspace;

import com.mojang.serialization.*;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.core.registries.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.item.*;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.functions.*;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.jetbrains.annotations.Nullable;

public record HoopaStars(int min, int max) implements LootItemCondition {
    private static final int MAX_STARS = 5;
    private static final List<String> CANDY_SIZES = List.of("xs", "s", "m", "l", "xl");
    private static final MapCodec<HoopaStars> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Codec.INT.optionalFieldOf("min", 1).forGetter(HoopaStars::min),
            Codec.INT.optionalFieldOf("max", MAX_STARS).forGetter(HoopaStars::max)).apply(instance, HoopaStars::new));
    private static final LootItemConditionType TYPE = new LootItemConditionType(CODEC);

    private static final DeferredRegister<LootItemConditionType> CONDITIONS =
            DeferredRegister.create(Registries.LOOT_CONDITION_TYPE, Hyperspace.MOD_ID);
    private static final DeferredRegister<LootItemFunctionType<?>> FUNCTIONS =
            DeferredRegister.create(Registries.LOOT_FUNCTION_TYPE, Hyperspace.MOD_ID);

    private record ScaleCountFunction() implements LootItemFunction {
        static final LootItemFunctionType<ScaleCountFunction> TYPE = new LootItemFunctionType<>(MapCodec.unit(new ScaleCountFunction()));

        @Override
        public LootItemFunctionType<ScaleCountFunction> getType() { return TYPE; }

        @Override
        public ItemStack apply(ItemStack stack, LootContext context) {
            float scaled = stack.getCount() * getLootMultiplier(getStars(context));
            int count = Mth.floor(scaled);
            if (context.getRandom().nextFloat() < scaled - count) count++;
            stack.setCount(Math.max(1, count));
            return stack;
        }
    }

    public static void register(IEventBus modBus) {
        CONDITIONS.register("hoopa_stars", () -> TYPE);
        FUNCTIONS.register("hoopa_stars_count", () -> ScaleCountFunction.TYPE);
        CONDITIONS.register(modBus);
        FUNCTIONS.register(modBus);
    }

    public static int getStars(@Nullable ServerPlayer player) {
        if (player == null) return MAX_STARS;
        WorldData.Trip trip = WorldData.get(player.server).trips.get(player.getUUID());
        if (trip == null) return MAX_STARS;
        return Math.min(MAX_STARS, trip.getStarsOrOne());
    }

    private static int getStars(LootContext context) {
        return getStars(context.getParamOrNull(LootContextParams.THIS_ENTITY) instanceof ServerPlayer player ? player : null);
    }

    public static float getLootMultiplier(int stars) {
        return Mth.clamp(stars, 1, MAX_STARS) / (float) MAX_STARS;
    }

    public static Item getExpCandy(ServerPlayer player) {
        return BuiltInRegistries.ITEM.get(ResourceLocation.parse("cobblemon:exp_candy_" + getCandySize(player)));
    }

    public static String getExpCandyName(ServerPlayer player) {
        return "EXP Candy " + getCandySize(player).toUpperCase();
    }

    private static String getCandySize(ServerPlayer player) {
        return CANDY_SIZES.get(Mth.clamp(getStars(player), 1, MAX_STARS) - 1);
    }

    @Override
    public LootItemConditionType getType() { return TYPE; }

    @Override
    public boolean test(LootContext context) {
        return getStars(context) >= min && getStars(context) <= max;
    }
}
