package dev.hyperspacewormholes.wormholes.ride;

import dev.hyperspacewormholes.wormholes.Wormholes;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** The Ultra Deep Sea: no drowning, light gravity, and walking along the sea floor. */
public final class UltraDeepSea {
    private static final double GRAVITY = 0.055;
    private static final ResourceLocation LIGHT_GRAVITY = Wormholes.id("deep_sea_gravity");
    private static final ResourceLocation DRY_MINING = Wormholes.id("deep_sea_mining");

    private UltraDeepSea() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> tick(event.getServer()));
        Wormholes.onEntityLoad((entity, level) -> {
            if (entity instanceof Enemy && !entity.hasCustomName() && isDeepSea(level)) entity.discard();
        });
        NeoForge.EVENT_BUS.addListener((ChunkEvent.Load event) -> {
            if (event.getLevel() instanceof ServerLevel level && isDeepSea(level) && event.getChunk() instanceof LevelChunk chunk) killCoral(chunk);
        });
    }

    private static void killCoral(LevelChunk chunk) {
        boolean changed = false;
        for (LevelChunkSection section : chunk.getSections()) {
            if (section.hasOnlyAir() || !section.maybeHas(s -> deadVersion(s) != s)) continue;
            for (int y = 0; y < 16; y++) {
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        BlockState state = section.getBlockState(x, y, z);
                        BlockState dead = deadVersion(state);
                        if (dead != state) {
                            section.setBlockState(x, y, z, dead, false);
                            changed = true;
                        }
                    }
                }
            }
        }
        if (changed) chunk.setUnsaved(true);
    }

    private static void tick(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            boolean inSea = isDeepSea(player.level());
            setModifier(player, Attributes.GRAVITY, LIGHT_GRAVITY, inSea, GRAVITY - 0.08);
            setModifier(player, Attributes.SUBMERGED_MINING_SPEED, DRY_MINING, inSea, 0.8);
        }
        ServerLevel sea = server.getLevel(Wormholes.ULTRA_DEEP_SEA);
        if (sea == null) return;
        for (Entity entity : sea.getAllEntities()) {
            if (entity instanceof LivingEntity living) refillAir(living);
        }
    }

    private static boolean isDeepSea(Level level) {
        return level.dimension() == Wormholes.ULTRA_DEEP_SEA;
    }

    private static BlockState deadVersion(BlockState state) {
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        if (!id.getNamespace().equals("minecraft") || !id.getPath().contains("coral") || id.getPath().startsWith("dead_")) return state;
        Block dead = BuiltInRegistries.BLOCK.get(ResourceLocation.withDefaultNamespace("dead_" + id.getPath()));
        return dead == Blocks.AIR ? state : dead.withPropertiesOf(state);
    }

    private static void setModifier(ServerPlayer player, Holder<Attribute> attribute, ResourceLocation id, boolean on, double amount) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance.hasModifier(id) == on) return;
        if (on) instance.addTransientModifier(new AttributeModifier(id, amount, AttributeModifier.Operation.ADD_VALUE));
        else instance.removeModifier(id);
    }

    private static void refillAir(LivingEntity entity) {
        if (entity.getAirSupply() < entity.getMaxAirSupply()) entity.setAirSupply(entity.getMaxAirSupply());
    }
}
