package dev.hyperspacewormholes.wormholes.ride;

import com.cobblemon.mod.common.*;
import com.cobblemon.mod.common.api.fossil.Fossils;
import com.cobblemon.mod.common.api.multiblock.MultiblockEntity;
import com.cobblemon.mod.common.block.MonitorBlock;
import com.cobblemon.mod.common.block.MonitorBlock.MonitorScreen;
import com.cobblemon.mod.common.block.multiblock.FossilMultiblockStructure;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.hyperspacewormholes.wormholes.*;
import dev.hyperspacewormholes.wormholes.ride.AnalyserData.MachineContents;
import dev.hyperspacewormholes.wormholes.ride.AnalyserData.MonitorPower;
import java.util.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.*;

// Turns Cobblemon's fossil analyser and monitor into a machine that summons Pokemon. Put a type gem and blaze
// powder in, or a full Cosmic Jar and a golden apple, charge the monitor with an Electric move and click on it
public final class ItemAnalyser {
    private static final SoundEvent CHARGED_SOUND = SoundEvent.createVariableRangeEvent(
            ResourceLocation.fromNamespaceAndPath("cobblemon", "move.thunderwave.actor"));
    private static final EnumProperty<MonitorScreen> SCREEN = MonitorBlock.Companion.getSCREEN();
    static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;

    private static final double MAX_BREAK_CHANCE = 0.90;
    private static final double GUARANTEED_BREAK_POWER = 150;
    private static final double DEFAULT_MOVE_POWER = 60;
    private static final double BREAK_CHANCE_PER_BATTERY = 0.05;
    private static final int MAX_BATTERIES = 10;
    private static final int HISS_DELAY_TICKS = 12;

    public static final Item ERROR_SCREEN = Registry.register(BuiltInRegistries.ITEM, Wormholes.id("error_screen"),
            new Item(new Item.Properties()));

    private record RunningMachine(ServerLevel level, BlockPos monitor, int closesAt) {}
    private record PendingHiss(ServerLevel level, BlockPos monitor, int playAt) {}

    private static final List<RunningMachine> RUNNING_MACHINES = new ArrayList<>();
    private static final List<PendingHiss> PENDING_HISSES = new ArrayList<>();
    private static int ticks;

    public static void register() {
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            RUNNING_MACHINES.clear();
            PENDING_HISSES.clear();
        });
    }

    public static boolean isMonitor(BlockState state) {
        return state.is(CobblemonBlocks.MONITOR);
    }

    static boolean isAnalyser(Level level, BlockPos pos) {
        return level.getBlockState(pos).is(CobblemonBlocks.FOSSIL_ANALYZER);
    }

    public static InteractionResult onUseBlock(Player player, Level level, InteractionHand hand, BlockHitResult hit) {
        BlockPos pos = hit.getBlockPos();
        ItemStack stack = player.getItemInHand(hand);
        if (isMonitor(level.getBlockState(pos))) return onUseMonitor(player, level, hand, stack, pos);
        if (!isAnalyser(level, pos)) return InteractionResult.PASS;
        if (stack.isEmpty() && hand == InteractionHand.MAIN_HAND) return takeItemBack(player, level, pos);
        boolean isCore = AnalyserData.isCore(stack);
        if (!isCore && !stack.is(Items.BLAZE_POWDER) && !stack.is(Items.GOLDEN_APPLE)) return InteractionResult.PASS;
        if (!(level instanceof ServerLevel server)) return InteractionResult.SUCCESS;
        return addItem(player, server, pos, stack, isCore);
    }

    private static InteractionResult onUseMonitor(Player player, Level level, InteractionHand hand, ItemStack stack, BlockPos monitor) {
        boolean isBuilding = stack.getItem() instanceof BlockItem || player.isSecondaryUseActive();
        if (hand != InteractionHand.MAIN_HAND || isBuilding || !isAnalyser(level, monitor.below())) return InteractionResult.PASS;
        if (!(level instanceof ServerLevel server)) return InteractionResult.PASS;
        if (stack.is(CobblemonItems.CELL_BATTERY)) return addBattery(player, server, monitor, stack);
        return useMachine((ServerPlayer) player, server, monitor);
    }

    private static InteractionResult addItem(Player player, ServerLevel level, BlockPos analyser, ItemStack stack, boolean isCore) {
        AnalyserData data = AnalyserData.get(level);
        MachineContents contents = data.getContents(analyser);
        boolean emptyJar = stack.is(CosmicJar.ITEM) && !CosmicJar.isFull(stack);
        if (!emptyJar && shouldUseFossilMachine(level, analyser, stack, contents)) return InteractionResult.PASS;
        if (emptyJar || !contents.hasRoomFor(stack, isCore)) {
            playFailSound(level, analyser);
            return InteractionResult.CONSUME;
        }

        if (isCore) contents.core = stack.copyWithCount(1);
        else contents.partner = stack.copyWithCount(1);
        contents.partnerAddedLast = !isCore;
        data.contents.put(analyser.asLong(), contents);
        data.setDirty();
        stack.consume(1, player);
        level.playSound(null, analyser, CobblemonSounds.FOSSIL_MACHINE_INSERT_FOSSIL, SoundSource.BLOCKS, 1f, 1f);
        AnalyserDisplays.showContents(level, analyser, contents);
        refreshScreen(level, analyser);
        return InteractionResult.CONSUME;
    }

    private static InteractionResult takeItemBack(Player player, Level level, BlockPos analyser) {
        if (!(level instanceof ServerLevel server)) return InteractionResult.PASS;
        AnalyserData data = AnalyserData.get(server);
        MachineContents contents = data.getContents(analyser);
        if (contents.isEmpty()) return InteractionResult.PASS;
        boolean takePartner = !contents.partner.isEmpty() && (contents.partnerAddedLast || contents.core.isEmpty());
        player.setItemInHand(InteractionHand.MAIN_HAND, takePartner ? contents.partner : contents.core);
        if (takePartner) contents.partner = ItemStack.EMPTY;
        else contents.core = ItemStack.EMPTY;
        if (contents.isEmpty()) data.contents.remove(analyser.asLong());
        data.setDirty();
        server.playSound(null, analyser, CobblemonSounds.FOSSIL_MACHINE_RETRIEVE_FOSSIL, SoundSource.BLOCKS, 1f, 1f);
        AnalyserDisplays.showContents(server, analyser, contents);
        refreshScreen(server, analyser);
        return InteractionResult.SUCCESS;
    }

    // Golden apples and the others can be fossil ingredients too
    private static boolean shouldUseFossilMachine(ServerLevel level, BlockPos analyser, ItemStack stack, MachineContents contents) {
        if (!(level.getBlockEntity(analyser) instanceof MultiblockEntity blockEntity)) return false;
        if (!(blockEntity.getMultiblockStructure() instanceof FossilMultiblockStructure machine)) return false;
        return Fossils.isFossilIngredient(stack) && (!machine.getFossilInventory().isEmpty() || contents.isEmpty());
    }

    private static InteractionResult addBattery(Player player, ServerLevel level, BlockPos monitor, ItemStack stack) {
        AnalyserData data = AnalyserData.get(level);
        MonitorPower power = data.getPower(monitor);
        if (power.batteries >= MAX_BATTERIES) {
            playFailSound(level, monitor);
        } else {
            power.batteries++;
            data.monitorPower.put(monitor.asLong(), power);
            data.setDirty();
            stack.consume(1, player);
            level.playSound(null, monitor, CobblemonSounds.FOSSIL_MACHINE_INSERT_FOSSIL, SoundSource.BLOCKS, 1f, 1f);
        }
        Component message = Component.translatable("hyperspace_wormholes.msg.batteries", power.batteries, MAX_BATTERIES);
        player.displayClientMessage(message, true);
        return InteractionResult.CONSUME;
    }

    private static InteractionResult useMachine(ServerPlayer player, ServerLevel level, BlockPos monitor) {
        BlockPos analyser = monitor.below();
        AnalyserData data = AnalyserData.get(level);
        if (data.getContents(analyser).getRecipe() == AnalyserData.Recipe.NONE) return InteractionResult.PASS;
        boolean overheated = AnalyserCooldown.isActive(level, analyser, data);
        if (!overheated && data.getPower(monitor).charges > 0) {
            summonPokemon(level, analyser, data, player);
        } else if (overheated) {
            level.levelEvent(LevelEvent.LAVA_FIZZ, monitor, 0);
            AnalyserCooldown.showError(level, analyser, data);
        } else {
            playFailSound(level, monitor);
        }
        return InteractionResult.CONSUME;
    }

    private static void summonPokemon(ServerLevel level, BlockPos analyser, AnalyserData data, ServerPlayer summoner) {
        BlockPos monitor = analyser.above();
        BlockState monitorState = level.getBlockState(monitor);
        WormholesAdvancements.onMachineUsed(summoner);
        MachineContents contents = data.getContents(analyser);
        PokemonEntity entity = AnalyserPokemon.create(level, contents, summoner);
        if (entity == null) return;
        Direction behind = monitorState.getValue(FACING);
        Vec3 landingPos = AnalyserPokemon.findLandingPos(level, monitor, behind, entity);
        if (landingPos == null) {
            playFailSound(level, analyser);
            return;
        }

        data.contents.remove(analyser.asLong());
        useCharge(level, analyser, data);
        AnalyserDisplays.removeContents(level, analyser);
        boolean isCosmog = contents.getRecipe() == AnalyserData.Recipe.COSMOG;
        if (isCosmog) Block.popResource(level, analyser.above(2), new ItemStack(CosmicJar.ITEM));
        WormholeType colour = isCosmog ? WormholeType.WHITE : WormholeType.GREEN;
        PokemonArrivals.start(entity, landingPos, behind.getOpposite().toYRot(), colour, false);
        CosmicJar.maybeCharge(summoner);
        if (isCosmog) WormholesAdvancements.onCosmogSummoned(summoner);
        else WormholesAdvancements.onPokemonSummoned(summoner);

        MonitorScreen screen = getScreenForType(contents.getTypeName(), MonitorScreen.BLUE_PROGRESS_9);
        level.setBlockAndUpdate(monitor, monitorState.setValue(SCREEN, screen));
        level.playSound(null, monitor, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 1.5f, 1.4f);
        level.playSound(null, monitor, CobblemonSounds.PC_ON, SoundSource.BLOCKS, 1.5f, 0.5f);
        RUNNING_MACHINES.add(new RunningMachine(level, monitor, ticks + PokemonArrivals.TICKS_UNTIL_CLOSED));
    }

    private static void useCharge(ServerLevel level, BlockPos analyser, AnalyserData data) {
        MonitorPower power = data.getPower(analyser.above());
        boolean usedBattery = power.charges > 0 && power.batteries > 0;
        power.charges = Math.max(0, power.charges - 1);
        if (usedBattery) {
            power.batteries--;
            power.batteriesUsed++;
        }
        AnalyserCooldown.start(level, analyser, data, usedBattery);
        data.setDirty();
    }

    public static void onHitByMove(ServerLevel level, BlockPos monitor, boolean isElectric, double movePower) {
        if (!isMonitor(level.getBlockState(monitor)) || isRunning(level, monitor)) return;
        AnalyserData data = AnalyserData.get(level);
        MonitorPower monitorPower = data.getPower(monitor);
        double power = movePower > 0 ? movePower : DEFAULT_MOVE_POWER;
        double breakChance = power / GUARANTEED_BREAK_POWER + BREAK_CHANCE_PER_BATTERY * monitorPower.batteriesUsed;
        if (level.getServer().getGameRules().getBoolean(Wormholes.MOVE_BREAKS_MONITOR)
                && (!isElectric || level.getRandom().nextDouble() < Math.min(MAX_BREAK_CHANCE, breakChance))) {
            breakMonitor(level, monitor);
            return;
        }
        if (!isElectric) return;

        monitorPower.charges = Math.max(1, monitorPower.batteries);
        data.monitorPower.put(monitor.asLong(), monitorPower);
        data.setDirty();
        Vec3 centre = Vec3.atCenterOf(monitor);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, centre.x, centre.y, centre.z, 20, 0.3, 0.3, 0.3, 0.1);
        level.playSound(null, monitor, CHARGED_SOUND, SoundSource.BLOCKS, 1f, 1f);
        refreshScreen(level, monitor.below());
    }

    private static void breakMonitor(ServerLevel level, BlockPos monitor) {
        Direction facing = level.getBlockState(monitor).getValue(FACING);
        level.setBlockAndUpdate(monitor, CobblemonBlocks.DAMAGED_MONITOR.defaultBlockState().trySetValue(FACING, facing));
        AnalyserData data = AnalyserData.get(level);
        if (data.monitorPower.remove(monitor.asLong()) != null) data.setDirty();
        Vec3 centre = Vec3.atCenterOf(monitor);
        level.sendParticles(ParticleTypes.EXPLOSION, centre.x, centre.y, centre.z, 1, 0, 0, 0, 0);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, centre.x, centre.y + 0.3, centre.z, 8, 0.25, 0.2, 0.25, 0.02);
        level.playSound(null, monitor, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 0.6f, 1.3f);
        PENDING_HISSES.add(new PendingHiss(level, monitor, ticks + HISS_DELAY_TICKS));
    }

    // The fossil machine uses the same monitor and its screens aren't ours to change
    static void refreshScreen(ServerLevel level, BlockPos analyser) {
        BlockPos monitor = analyser.above();
        BlockState monitorState = level.getBlockState(monitor);
        if (!isMonitor(monitorState) || isRunning(level, monitor)) return;
        AnalyserData data = AnalyserData.get(level);
        MonitorScreen current = monitorState.getValue(SCREEN);
        boolean isOurs = current == MonitorScreen.BLUE_PROGRESS_9 || current.name().startsWith("TM_");
        if (data.getPower(monitor).charges == 0 && !isOurs) return;
        MonitorScreen wanted = getIdleScreen(data, analyser);
        if (current != wanted) level.setBlockAndUpdate(monitor, monitorState.setValue(SCREEN, wanted));
    }

    private static MonitorScreen getIdleScreen(AnalyserData data, BlockPos analyser) {
        if (data.getPower(analyser.above()).charges == 0) return MonitorScreen.OFF;
        return getScreenForType(data.getContents(analyser).getTypeName(), MonitorScreen.TM_ELECTRIC);
    }

    private static MonitorScreen getScreenForType(String type, MonitorScreen fallback) {
        String name = "TM_" + type.toUpperCase(Locale.ROOT);
        return Arrays.stream(MonitorScreen.values()).filter(screen -> screen.name().equals(name)).findFirst().orElse(fallback);
    }

    public static void tick(MinecraftServer server) {
        ticks++;
        PENDING_HISSES.removeIf(hiss -> {
            if (ticks < hiss.playAt()) return false;
            hiss.level().playSound(null, hiss.monitor(), SoundEvents.LAVA_EXTINGUISH, SoundSource.BLOCKS, 1f, 1f);
            return true;
        });
        long now = server.overworld().getGameTime();
        for (ServerLevel level : server.getAllLevels()) {
            if (server.getTickCount() % 20 == 0) {
                forgetMissingMachines(level);
                AnalyserCooldown.endFinished(level, now);
            }
            if (server.getTickCount() % 3 == 0) AnalyserCooldown.spawnSmoke(level, now);
            AnalyserCooldown.clearOldErrors(level, now);
        }
        RUNNING_MACHINES.removeIf(ItemAnalyser::turnOffWhenDone);
    }

    private static boolean turnOffWhenDone(RunningMachine running) {
        if (ticks < running.closesAt()) return false;
        ServerLevel level = running.level();
        BlockPos monitor = running.monitor();
        BlockState monitorState = level.getBlockState(monitor);
        if (!isMonitor(monitorState)) return true;
        level.setBlockAndUpdate(monitor, monitorState.setValue(SCREEN, getIdleScreen(AnalyserData.get(level), monitor.below())));
        level.playSound(null, monitor, CobblemonSounds.PC_OFF, SoundSource.BLOCKS, 1.5f, 0.5f);
        return true;
    }

    private static void forgetMissingMachines(ServerLevel level) {
        AnalyserData data = AnalyserData.get(level);
        boolean removed = data.monitorPower.keySet().removeIf(key -> {
            BlockPos monitor = BlockPos.of(key);
            return level.isLoaded(monitor) && !isMonitor(level.getBlockState(monitor));
        });
        if (removed) data.setDirty();
        for (long key : List.copyOf(data.contents.keySet())) {
            BlockPos analyser = BlockPos.of(key);
            if (level.isLoaded(analyser) && !isAnalyser(level, analyser)) dropContents(level, analyser, data);
        }
    }

    public static boolean canBreak(Level level, BlockPos pos) {
        return !isRunning(level, pos) && !isRunning(level, pos.above());
    }

    public static void onBroken(Level level, BlockPos pos, BlockState state) {
        if (!(level instanceof ServerLevel server)) return;
        AnalyserData data = AnalyserData.get(server);
        if (isMonitor(state) && data.monitorPower.remove(pos.asLong()) != null) data.setDirty();
        if (state.is(CobblemonBlocks.FOSSIL_ANALYZER)) dropContents(server, pos, data);
    }

    private static void dropContents(ServerLevel level, BlockPos analyser, AnalyserData data) {
        Block.popResource(level, analyser, data.getContents(analyser).core);
        Block.popResource(level, analyser, data.getContents(analyser).partner);
        data.contents.remove(analyser.asLong());
        data.setDirty();
        AnalyserDisplays.removeContents(level, analyser);
    }

    static boolean isRunning(Level level, BlockPos monitor) {
        return RUNNING_MACHINES.stream().anyMatch(running -> running.level() == level && running.monitor().equals(monitor));
    }

    private static void playFailSound(ServerLevel level, BlockPos pos) {
        level.playSound(null, pos, SoundEvents.DISPENSER_FAIL, SoundSource.BLOCKS, 0.6f, 1.2f);
    }
}
