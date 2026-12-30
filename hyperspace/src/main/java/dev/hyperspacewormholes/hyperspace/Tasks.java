package dev.hyperspacewormholes.hyperspace;

import com.cobblemon.mod.common.api.Priority;
import com.cobblemon.mod.common.api.battles.model.actor.ActorType;
import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.battles.pokemon.BattlePokemon;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.pokemon.Pokemon;
import dev.hyperspacewormholes.Packets;
import dev.hyperspacewormholes.wormholes.modes.HwModes;
import io.netty.buffer.ByteBuf;
import java.util.*;
import java.util.stream.IntStream;
import kotlin.Unit;
import net.minecraft.nbt.*;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.*;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;

public class Tasks {
    public enum Kind {
        DEFEAT("Defeat 3 Pokémon.", 3),
        CATCH("Catch 3 Pokémon.", 3),
        BALLS("Destroy 3 Hyperspace Poké Balls.", 3),
        QUICK("Quick battle and defeat 5 Pokémon.", 5),
        LEGENDARY("Catch or defeat the legendary Pokémon.", 1);

        final String description;
        final int goal;

        Kind(String description, int goal) {
            this.description = description;
            this.goal = goal;
        }
    }

    public record Line(String text, String reward, int progress, int goal) {
        public static final StreamCodec<ByteBuf, Line> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Line::text,
                ByteBufCodecs.STRING_UTF8, Line::reward,
                ByteBufCodecs.VAR_INT, Line::progress,
                ByteBufCodecs.VAR_INT, Line::goal, Line::new);

        public boolean isDone() {
            return progress >= goal;
        }
    }

    public record TasksPacket(List<Line> tasks, List<Line> missions) implements CustomPacketPayload {
        public static final Type<TasksPacket> TYPE = new Type<>(Hyperspace.id("tasks"));
        public static final StreamCodec<ByteBuf, TasksPacket> CODEC = StreamCodec.composite(
                Line.CODEC.apply(ByteBufCodecs.list()), TasksPacket::tasks,
                Line.CODEC.apply(ByteBufCodecs.list()), TasksPacket::missions, TasksPacket::new);

        @Override
        public Type<TasksPacket> type() { return TYPE; }
    }

    public static void register() {
        Packets.toClient(TasksPacket.TYPE, TasksPacket.CODEC);
        // Has to run before LevelScaling, that takes the boss tag off
        CobblemonEvents.POKEMON_CAPTURED.subscribe(Priority.HIGH, event -> {
            addProgress(event.getPlayer(), Kind.CATCH, event.getPokemon());
            return Unit.INSTANCE;
        });
        CobblemonEvents.BATTLE_FAINTED.subscribe(Priority.LOW, event -> {
            BattlePokemon killed = event.getKilled();
            if (killed.getActor().getType() != ActorType.WILD) return Unit.INSTANCE;
            event.getBattle().getPlayers().stream().filter(Hyperspace::inHyperspace).findFirst()
                    .ifPresent(player -> addProgress(player, Kind.DEFEAT, killed.getEffectedPokemon()));
            return Unit.INSTANCE;
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, (LivingDeathEvent event) -> {
            if (!(event.getEntity() instanceof PokemonEntity pokemon)
                    || !(event.getSource().getEntity() instanceof ServerPlayer player)) return;
            // The ones that fainted in a battle got counted up there already
            Pokemon wild = pokemon.getPokemon();
            if (wild.isWild() && !HyperspaceBosses.hasFaintedInBattle(wild)) addProgress(player, Kind.DEFEAT, wild);
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent event) -> sendTasks((ServerPlayer) event.getEntity()));
    }

    private static void addProgress(ServerPlayer player, Kind kind, Pokemon pokemon) {
        if (!Hyperspace.inHyperspace(player)) return;
        addProgress(player, kind);
        if (BossSpawns.isBoss(pokemon)) addProgress(player, Kind.LEGENDARY);
    }

    public static void onArrive(ServerPlayer player, WorldData.Trip trip) {
        CompoundTag board = WorldData.get(player.server).tasks.computeIfAbsent(trip.island, island -> createBoard(player.getRandom()));
        if (!board.contains("special") && trip.legendaryPending && HwModes.hyperspaceLegendaryAvailable(player)) {
            board.putInt("special", Kind.LEGENDARY.ordinal());
            board.putIntArray("kinds", new int[0]);
            board.putIntArray("progress", new int[0]);
        }
        if (isComplete(board)) spawnGoldenBall(player, trip.island, board);
        getMembers(player.server, trip.island).forEach(Tasks::sendTasks);
    }

    public static void clearTasks(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player, new TasksPacket(List.of(), List.of()));
    }

    public static void removeBoardIfEmpty(MinecraftServer server, int island) {
        WorldData data = WorldData.get(server);
        if (data.trips.values().stream().anyMatch(trip -> trip.island == island) || data.tasks.remove(island) == null) return;
        ServerLevel hyperspace = server.getLevel(Hyperspace.HYPERSPACE);
        if (hyperspace != null) FloatingBalls.clearGolden(hyperspace, island);
    }

    public static void addProgress(ServerPlayer player, Kind kind) {
        int island = WorldData.trip(player).island;
        CompoundTag board = WorldData.get(player.server).tasks.get(island);
        if (board == null) return;

        List<ServerPlayer> members = getMembers(player.server, island);
        boolean changed = addTaskProgress(board, kind, members);
        if (changed && isComplete(board)) {
            for (ServerPlayer member : members) {
                playSound(member, SoundEvents.PLAYER_LEVELUP, 0.7f, 1.2f);
                spawnGoldenBall(member, island, board);
                HyperspaceAdvancements.fire(member, "tasks");
            }
        }
        if (finishMission(board, kind, members)) changed = true;
        if (changed) members.forEach(Tasks::sendTasks);
    }

    private static boolean addTaskProgress(CompoundTag board, Kind kind, List<ServerPlayer> members) {
        int[] kinds = board.getIntArray("kinds");
        int[] progress = board.getIntArray("progress");
        boolean changed = false;
        for (int i = 0; i < kinds.length; i++) {
            if (kinds[i] != kind.ordinal() || progress[i] >= kind.goal) continue;
            progress[i]++;
            changed = true;
            if (progress[i] < kind.goal) continue;
            for (ServerPlayer member : members) {
                give(member, new ItemStack(HoopaStars.getExpCandy(member)));
                playSound(member, SoundEvents.EXPERIENCE_ORB_PICKUP, 0.6f, 1.2f);
            }
        }
        board.putIntArray("progress", progress);
        return changed;
    }

    private static boolean finishMission(CompoundTag board, Kind kind, List<ServerPlayer> members) {
        if (!board.contains("special") || board.getInt("special") != kind.ordinal() || board.getBoolean("specialDone")) return false;
        board.putBoolean("specialDone", true);
        for (ServerPlayer member : members) {
            playSound(member, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.6f, 1f);
            if (kind != Kind.LEGENDARY) continue;
            give(member, new ItemStack(Items.ENCHANTED_GOLDEN_APPLE));
            give(member, new ItemStack(HoopaStars.getExpCandy(member), 3));
        }
        return true;
    }

    private static void playSound(ServerPlayer player, SoundEvent sound, float volume, float pitch) {
        player.playNotifySound(sound, SoundSource.MASTER, volume, pitch);
    }

    private static CompoundTag createBoard(RandomSource random) {
        List<Kind> pool = new ArrayList<>(List.of(Kind.DEFEAT, Kind.CATCH, Kind.BALLS, Kind.QUICK));
        CompoundTag board = new CompoundTag();
        int[] kinds = new int[3];
        for (int i = 0; i < kinds.length; i++) kinds[i] = pool.remove(random.nextInt(pool.size())).ordinal();
        board.putIntArray("kinds", kinds);
        board.putIntArray("progress", new int[kinds.length]);
        board.put("golden", new ListTag());
        return board;
    }

    private static boolean isComplete(CompoundTag board) {
        int[] kinds = board.getIntArray("kinds");
        int[] progress = board.getIntArray("progress");
        return kinds.length > 0 && IntStream.range(0, kinds.length).allMatch(i -> progress[i] >= Kind.values()[kinds[i]].goal);
    }

    private static void spawnGoldenBall(ServerPlayer player, int island, CompoundTag board) {
        ListTag playersGiven = board.getList("golden", Tag.TAG_INT_ARRAY);
        Tag id = NbtUtils.createUUID(player.getUUID());
        if (playersGiven.contains(id)) return;
        ServerLevel hyperspace = player.server.getLevel(Hyperspace.HYPERSPACE);
        if (hyperspace == null || !FloatingBalls.spawnGolden(hyperspace, island, player.getUUID())) return;
        playersGiven.add(id);
        board.put("golden", playersGiven);
    }

    private static List<ServerPlayer> getMembers(MinecraftServer server, int island) {
        return server.getPlayerList().getPlayers().stream().filter(player -> WorldData.trip(player).island == island).toList();
    }

    private static void sendTasks(ServerPlayer player) {
        CompoundTag board = WorldData.get(player.server).tasks.getOrDefault(WorldData.trip(player).island, new CompoundTag());
        String candy = HoopaStars.getExpCandyName(player);
        int[] kinds = board.getIntArray("kinds");
        int[] progress = board.getIntArray("progress");
        List<Line> tasks = new ArrayList<>();
        List<Line> missions = new ArrayList<>();

        for (int i = 0; i < kinds.length; i++) {
            Kind kind = Kind.values()[kinds[i]];
            tasks.add(new Line(kind.description, candy + " x1", Math.min(progress[i], kind.goal), kind.goal));
        }
        if (board.contains("special")) {
            missions.add(new Line(Kind.values()[board.getInt("special")].description, "Enchanted Golden Apple x1, " + candy + " x3",
                    board.getBoolean("specialDone") ? 1 : 0, 1));
        }
        PacketDistributor.sendToPlayer(player, new TasksPacket(tasks, missions));
    }

    static void give(ServerPlayer player, ItemStack stack) {
        if (!player.getInventory().add(stack)) player.drop(stack, false);
    }
}
