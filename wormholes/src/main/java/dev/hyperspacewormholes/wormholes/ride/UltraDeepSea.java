package dev.hyperspacewormholes.wormholes.ride;

import dev.hyperspacewormholes.wormholes.Wormholes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.monster.Enemy;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

public final class UltraDeepSea {
    private static final double DEEP_SEA_GRAVITY = 0.055;
    private static final double NORMAL_GRAVITY = 0.08;
    private static final ResourceLocation LIGHT_GRAVITY = Wormholes.id("deep_sea_gravity");
    private static final ResourceLocation DRY_MINING = Wormholes.id("deep_sea_mining");

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> tick(event.getServer()));
        Wormholes.onEntityLoad((entity, level) -> {
            if (entity instanceof Enemy && !entity.hasCustomName() && UltraWarpRules.isUnderwater(level)) entity.discard();
        });
    }

    private static void tick(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            boolean inSea = UltraWarpRules.isUnderwater(player);
            setModifier(player.getAttribute(Attributes.GRAVITY), LIGHT_GRAVITY, inSea, DEEP_SEA_GRAVITY - NORMAL_GRAVITY);
            // Mining under water goes at 0.2 of the normal speed. This makes it 1
            setModifier(player.getAttribute(Attributes.SUBMERGED_MINING_SPEED), DRY_MINING, inSea, 0.8);
        }
        ServerLevel sea = server.getLevel(Wormholes.ULTRA_DEEP_SEA);
        if (sea == null) return;
        for (Entity entity : sea.getAllEntities()) {
            int maxAir = entity.getMaxAirSupply();
            if (entity instanceof LivingEntity && entity.getAirSupply() < maxAir) entity.setAirSupply(maxAir);
        }
    }

    private static void setModifier(AttributeInstance attribute, ResourceLocation id, boolean enabled, double amount) {
        if (attribute.hasModifier(id) == enabled) return;
        if (enabled) attribute.addTransientModifier(new AttributeModifier(id, amount, AttributeModifier.Operation.ADD_VALUE));
        else attribute.removeModifier(id);
    }
}
