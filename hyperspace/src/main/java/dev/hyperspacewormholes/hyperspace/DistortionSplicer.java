package dev.hyperspacewormholes.hyperspace;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.hyperspacewormholes.wormholes.*;
import dev.hyperspacewormholes.wormholes.modes.HwModes;
import java.util.*;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;

public class DistortionSplicer extends Item {
    private static final int MIN_SECONDS = 90, MAX_SECONDS = 300;
    private static final int USES = 4;
    private static final int HOLD_TICKS = 10;
    private static final float HEALTH_LOST = 0.5f, ARMOUR_LOST = 0.35f;
    private static final float HOOPA_CHANCE = 0.05f;

    private static final Map<Player, Integer> LAST_CLICKS = new WeakHashMap<>();

    public DistortionSplicer(Properties properties) {
        super(properties.durability(USES).rarity(Rarity.EPIC));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        boolean inHyperspace = level.dimension().equals(Hyperspace.HYPERSPACE);
        InteractionResultHolder<ItemStack> fail = InteractionResultHolder.fail(stack);
        InteractionResultHolder<ItemStack> success = InteractionResultHolder.success(stack);
        if (!(player instanceof ServerPlayer user)) return inHyperspace ? fail : success;

        if (inHyperspace) {
            if (!HoopaEvent.splice(user)) {
                if (!isHolding(user) && Portals.isAimingAtReturnPortal(user)) {
                    user.sendSystemMessage(Component.literal("You can't go to Hyperspace Hyperspace, that isn't a thing!")
                            .withStyle(ChatFormatting.RED));
                }
                return fail;
            }
        } else if (!spliceNearby(user)) {
            return fail;
        }
        stack.hurtAndBreak(1, user, LivingEntity.getSlotForHand(hand));
        return success;
    }

    // Clicking Hoopa to start the battle would use this too and send you home
    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
        boolean hoopa = target instanceof PokemonEntity pokemon && PokemonEntry.matches(pokemon.getPokemon(), "hoopa");
        if (hoopa && Hyperspace.inHyperspace(target)) return InteractionResult.SUCCESS;
        return InteractionResult.PASS;
    }

    // Holding right click uses it again every few ticks
    private static boolean isHolding(ServerPlayer player) {
        int now = player.server.getTickCount();
        Integer lastClick = LAST_CLICKS.put(player, now);
        return lastClick != null && now - lastClick <= HOLD_TICKS;
    }

    private static boolean spliceNearby(ServerPlayer player) {
        if (!Trips.ready(player.server)) return false;
        Distortions.Distortion distortion = Distortions.findInRange(player);
        if (distortion != null) return Distortions.splice(player, distortion);
        Distortions.sendNoneNearby(player);
        return false;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        String key = "tooltip.hyperspace_wormholes.splicer";
        tooltip.add(Component.translatable(key).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable(key + ".unstable").withStyle(ChatFormatting.RED));
    }

    static int rollSeconds(RandomSource random) {
        return random.nextIntBetweenInclusive(MIN_SECONDS, MAX_SECONDS);
    }

    static boolean rollHoopa(ServerPlayer player, boolean forced) {
        if (forced) return true;
        int needed = HwModes.hoopaPity(player);
        boolean pity = needed > 0 && !player.getAttachedOrElse(Wormholes.HOOPA_BEATEN, false)
                && player.getAttachedOrElse(Wormholes.SPLICES_WITHOUT_HOOPA, 0) >= needed;
        return pity || player.getRandom().nextFloat() < HOOPA_CHANCE;
    }

    static void updatePity(ServerPlayer player, boolean hoopa) {
        int splices = player.getAttachedOrElse(Wormholes.SPLICES_WITHOUT_HOOPA, 0);
        player.setAttached(Wormholes.SPLICES_WITHOUT_HOOPA, hoopa ? 0 : splices + 1);
    }

    static void punishPlayer(ServerPlayer player) {
        if (!player.isAlive() || player.getAbilities().invulnerable) return;
        player.setHealth(Math.max(1f, player.getHealth() - player.getMaxHealth() * HEALTH_LOST));
        player.level().broadcastDamageEvent(player, player.damageSources().magic());
        for (EquipmentSlot slot : List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET)) {
            ItemStack armour = player.getItemBySlot(slot);
            if (armour.isDamageableItem()) armour.hurtAndBreak(Mth.ceil(armour.getMaxDamage() * ARMOUR_LOST), player, slot);
        }
    }
}
