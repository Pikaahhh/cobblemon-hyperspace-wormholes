package dev.hyperspacewormholes.wormholes.trainers.rct;

import com.cobblemon.mod.common.Cobblemon;
import com.cobblemon.mod.common.api.npc.NPCClass;
import com.cobblemon.mod.common.api.npc.NPCClasses;
import com.cobblemon.mod.common.battles.BattleRegistry;
import com.cobblemon.mod.common.entity.npc.NPCEntity;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.mojang.math.Transformation;
import dev.hyperspacewormholes.hyperspace.Money;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.hyperspace.mixin.DisplayAccessor;
import dev.hyperspacewormholes.wormholes.mixin.TextDisplayAccessor;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Stands the people from the zone trainer files in their Ultra world as Cobblemon NPCs when a player comes within
 * SPAWN_RANGE, and removes them once nobody is within DESPAWN_RANGE. A trainer who sees a player who can battle shows
 * a "!", walks up, says their line and starts a battle (RctZoneTrainers.start). Each trainer battles each player once
 * per visit; a loss or run lets them try again after RETRY_TICKS. Right-clicking a trainer starts the battle or gives
 * their line.
 */
public final class TrainerPosts {
    static final String TAG = "hyperspace_wormholes.zone_trainer";
    private static final double SPAWN_RANGE = 64, DESPAWN_RANGE = 96, STEP = 0.16, KEEP = 1.6, MIN_HALF_WIDTH = 1.0;
    private static final int NOTICE_TICKS = 24, WALK_LIMIT = 160, TALK_TICKS = 40, RETRY_TICKS = 200, LOST_BATTLE_TICKS = 200;
    private static final float TURN = 20;
    private static final Map<String, Post> POSTS = new HashMap<>();
    private static final Map<UUID, Post> ENGAGED = new HashMap<>();
    private static final Map<UUID, Set<String>> BEATEN = new HashMap<>();
    private static final Map<UUID, Long> RESTING = new HashMap<>();
    private static final Set<ResourceLocation> MISSING = new HashSet<>();

    private enum Stage { WATCH, NOTICE, WALK, TALK, BATTLE, RETURN }

    private static final class Post {
        final ZoneTrainerFile file;
        final ZoneTrainerFile.Person person;
        final Vec3 home;
        final float yaw;
        final NPCEntity entity;
        Stage stage = Stage.WATCH;
        int timer;
        @Nullable UUID player;
        @Nullable Vec3 lock;
        @Nullable UUID battle;
        @Nullable Display.TextDisplay mark;

        Post(ZoneTrainerFile file, ZoneTrainerFile.Person person, Vec3 home, NPCEntity entity) {
            this.file = file;
            this.person = person;
            this.home = home;
            this.yaw = ZoneTrainerFile.yaw(person);
            this.entity = entity;
        }

        String beatenKey() {
            return file.dimension().location() + "|" + RctZoneTrainers.trainerId(file, person);
        }
    }

    private TrainerPosts() {}

    static void tick(MinecraftServer server, List<ZoneTrainerFile> files) {
        long now = server.overworld().getGameTime();
        if (now % 20 == 0) place(server, files);
        for (Iterator<Post> it = POSTS.values().iterator(); it.hasNext(); ) {
            Post post = it.next();
            if (post.entity.isRemoved()) {
                release(post);
                unmark(post);
                it.remove();
                continue;
            }
            step(server, post, now);
        }
    }

    private static void place(MinecraftServer server, List<ZoneTrainerFile> files) {
        for (ZoneTrainerFile file : files) {
            ServerLevel level = server.getLevel(file.dimension());
            if (level == null || level.players().isEmpty()) continue;
            for (ZoneTrainerFile.Person person : file.people()) {
                Vec3 base = file.world(person);
                for (ServerPlayer player : level.players()) {
                    if (player.isSpectator()) continue;
                    Vec3 home = base.add(file.copyNear(base, player.getX(), player.getZ()));
                    if (flat(player.position(), home) > SPAWN_RANGE) continue;
                    String key = RctZoneTrainers.trainerId(file, person) + "@" + Mth.floor(home.x) + "," + Mth.floor(home.z);
                    if (POSTS.containsKey(key) || !level.isLoaded(BlockPos.containing(home))) continue;
                    spawn(level, file, person, home, key);
                }
            }
        }
        for (Iterator<Post> it = POSTS.values().iterator(); it.hasNext(); ) {
            Post post = it.next();
            if (post.stage != Stage.WATCH && post.stage != Stage.RETURN) continue;
            boolean near = false;
            for (ServerPlayer player : ((ServerLevel) post.entity.level()).players()) {
                if (!player.isSpectator() && flat(player.position(), post.home) <= DESPAWN_RANGE) near = true;
            }
            if (near) continue;
            release(post);
            unmark(post);
            post.entity.discard();
            it.remove();
        }
    }

    private static void spawn(ServerLevel level, ZoneTrainerFile file, ZoneTrainerFile.Person person, Vec3 home, String key) {
        NPCClass type = NPCClasses.getByIdentifier(person.npc());
        if (type == null) {
            if (MISSING.add(person.npc())) Wormholes.LOGGER.warn("No Cobblemon NPC class {} for zone trainer {}", person.npc(), person.id());
            return;
        }
        NPCEntity npc = new NPCEntity(level);
        npc.setNpc(type);
        npc.setBehavioursAreCustom(true);
        npc.getBehaviours().clear();
        float yaw = ZoneTrainerFile.yaw(person);
        Vec3 stand = new Vec3(home.x, standY(level, home.x, home.z, home.y), home.z);
        npc.moveTo(stand.x, stand.y, stand.z, yaw, 0);
        npc.initialize(person.battles() && !person.trainer().getTeam().isEmpty() ? person.trainer().getTeam().get(0).getLevel() : 1);
        face(npc, yaw, 360);
        npc.setPersistenceRequired();
        npc.addTag(TAG);
        POSTS.put(key, new Post(file, person, stand, npc));
        level.addFreshEntity(npc);
    }

    private static void step(MinecraftServer server, Post post, long now) {
        NPCEntity npc = post.entity;
        ServerLevel level = (ServerLevel) npc.level();
        ServerPlayer player = post.player == null ? null : server.getPlayerList().getPlayer(post.player);
        boolean held = post.stage == Stage.NOTICE || post.stage == Stage.WALK || post.stage == Stage.TALK;
        if (held && (player == null || player.level() != level || player.isSpectator()
                || BattleRegistry.getBattleByParticipatingPlayer(player) != null)) {
            back(post);
            return;
        }
        switch (post.stage) {
            case WATCH -> {
                face(npc, post.yaw, TURN);
                if (post.person.battles() && now % 4 == 0) {
                    ServerPlayer seen = spotted(level, post, now);
                    if (seen != null) notice(post, seen);
                }
            }
            case NOTICE -> {
                hold(player, post);
                face(npc, towards(npc.position(), player.position()), TURN);
                if (post.mark != null) post.mark.setPos(npc.getX(), npc.getY() + npc.getBbHeight() + 0.7, npc.getZ());
                if (--post.timer <= 0) {
                    unmark(post);
                    post.stage = Stage.WALK;
                    post.timer = WALK_LIMIT;
                }
            }
            case WALK -> {
                hold(player, post);
                Vec3 to = player.position().subtract(npc.position()).multiply(1, 0, 1);
                Vec3 target = to.length() <= KEEP ? npc.position() : player.position().subtract(to.normalize().scale(KEEP));
                if (walk(level, npc, target) || --post.timer <= 0) talk(post, player);
            }
            case TALK -> {
                hold(player, post);
                face(npc, towards(npc.position(), player.position()), TURN);
                if (--post.timer <= 0) begin(post, player, now);
            }
            case BATTLE -> {
                if (player != null && player.level() == level) face(npc, towards(npc.position(), player.position()), TURN);
                if (post.battle == null || BattleRegistry.getBattle(post.battle) == null && ++post.timer > LOST_BATTLE_TICKS) {
                    if (player != null) RESTING.put(player.getUUID(), now + RETRY_TICKS);
                    back(post);
                }
            }
            case RETURN -> {
                if (walk(level, npc, post.home)) {
                    npc.setPos(post.home.x, standY(level, post.home.x, post.home.z, npc.getY()), post.home.z);
                    post.stage = Stage.WATCH;
                }
            }
        }
    }

    private static @Nullable ServerPlayer spotted(ServerLevel level, Post post, long now) {
        NPCEntity npc = post.entity;
        float yaw = post.yaw * Mth.DEG_TO_RAD;
        double fx = -Mth.sin(yaw), fz = Mth.cos(yaw);
        double range = post.file.blocks(post.person.sightRange()) + npc.getBbWidth();
        double half = Math.max(post.file.blocks(post.person.sightHalfWidth()), MIN_HALF_WIDTH);
        for (ServerPlayer player : level.players()) {
            if (!ready(player, post, now)) continue;
            Vec3 rel = player.position().subtract(npc.position());
            if (Math.abs(rel.y) > 2.5) continue;
            double along = rel.x * fx + rel.z * fz, side = Math.abs(rel.x * fz - rel.z * fx);
            if (along <= 0 || along > range + player.getBbWidth() / 2 || side > half + player.getBbWidth() / 2) continue;
            if (npc.hasLineOfSight(player)) return player;
        }
        return null;
    }

    private static boolean ready(ServerPlayer player, Post post, long now) {
        if (player.isSpectator() || !player.isAlive() || player.isPassenger() || player.isSleeping()) return false;
        Post held = ENGAGED.get(player.getUUID());
        if (held != null && held != post || RESTING.getOrDefault(player.getUUID(), 0L) > now) return false;
        if (BEATEN.getOrDefault(player.getUUID(), Set.of()).contains(post.beatenKey())) return false;
        if (BattleRegistry.getBattleByParticipatingPlayer(player) != null) return false;
        for (Pokemon pokemon : Cobblemon.INSTANCE.getStorage().getParty(player)) {
            if (!pokemon.isFainted()) return true;
        }
        return false;
    }

    private static void notice(Post post, ServerPlayer player) {
        engage(post, player);
        post.stage = Stage.NOTICE;
        post.timer = NOTICE_TICKS;
        ServerLevel level = (ServerLevel) post.entity.level();
        Display.TextDisplay mark = EntityType.TEXT_DISPLAY.create(level);
        if (mark == null) return;
        ((TextDisplayAccessor) mark).hyperspace_wormholes$setText(Component.literal("!").withStyle(ChatFormatting.BOLD));
        ((DisplayAccessor) mark).hyperspace_wormholes$setBillboard(Display.BillboardConstraints.CENTER);
        ((DisplayAccessor) mark).hyperspace_wormholes$setTransformation(new Transformation(null, null, new Vector3f(1.6f), null));
        mark.moveTo(post.entity.getX(), post.entity.getY() + post.entity.getBbHeight() + 0.7, post.entity.getZ());
        mark.addTag(TAG);
        post.mark = mark;
        level.addFreshEntity(mark);
    }

    private static void engage(Post post, ServerPlayer player) {
        post.player = player.getUUID();
        post.lock = player.position();
        ENGAGED.put(player.getUUID(), post);
    }

    private static void talk(Post post, ServerPlayer player) {
        post.stage = Stage.TALK;
        post.timer = TALK_TICKS;
        Vec3 eyes = player.getEyePosition(), at = post.entity.getEyePosition();
        float yaw = towards(player.position(), post.entity.position());
        float pitch = (float) -(Mth.atan2(at.y - eyes.y, flat(eyes, at)) * Mth.RAD_TO_DEG);
        Vec3 lock = post.lock == null ? player.position() : post.lock;
        player.connection.teleport(lock.x, lock.y, lock.z, yaw, pitch);
        say(player, post, post.person.lines().before());
    }

    private static void begin(Post post, ServerPlayer player, long now) {
        if (!ready(player, post, now)) {
            back(post);
            return;
        }
        post.lock = null;
        UUID battle = RctZoneTrainers.start(player, post.file, post.person, post.entity);
        if (battle == null) {
            RESTING.put(player.getUUID(), now + RETRY_TICKS);
            back(post);
            return;
        }
        post.battle = battle;
        post.stage = Stage.BATTLE;
        post.timer = 0;
    }

    static void onBattleEnded(UUID battle, boolean playerWon) {
        for (Post post : POSTS.values()) {
            if (!battle.equals(post.battle)) continue;
            MinecraftServer server = post.entity.getServer();
            ServerPlayer player = post.player == null || server == null ? null : server.getPlayerList().getPlayer(post.player);
            if (player != null && playerWon) {
                BEATEN.computeIfAbsent(player.getUUID(), id -> new HashSet<>()).add(post.beatenKey());
                say(player, post, post.person.lines().defeat());
                if (post.person.reward() > 0) Money.give(player, post.person.reward());
            } else if (player != null && server != null) {
                RESTING.put(player.getUUID(), server.overworld().getGameTime() + RETRY_TICKS);
            }
            back(post);
        }
    }

    private static void back(Post post) {
        release(post);
        unmark(post);
        post.stage = Stage.RETURN;
    }

    private static void release(Post post) {
        if (post.player != null && ENGAGED.get(post.player) == post) ENGAGED.remove(post.player);
        post.player = null;
        post.lock = null;
        post.battle = null;
    }

    private static void unmark(Post post) {
        if (post.mark != null) post.mark.discard();
        post.mark = null;
    }

    private static void hold(ServerPlayer player, Post post) {
        if (post.lock == null) return;
        player.setDeltaMovement(Vec3.ZERO);
        if (player.position().distanceToSqr(post.lock) > 0.01) {
            player.connection.teleport(post.lock.x, post.lock.y, post.lock.z, player.getYRot(), player.getXRot());
        }
    }

    private static boolean walk(ServerLevel level, NPCEntity npc, Vec3 target) {
        Vec3 pos = npc.position();
        double dx = target.x - pos.x, dz = target.z - pos.z, distance = Math.sqrt(dx * dx + dz * dz);
        if (distance < 0.05) return true;
        double step = Math.min(STEP, distance), x = pos.x + dx / distance * step, z = pos.z + dz / distance * step;
        double y = standY(level, x, z, pos.y);
        if (y - pos.y > 1.05) return true;
        npc.setPos(x, y, z);
        face(npc, towards(pos, target), TURN * 2);
        return distance <= STEP;
    }

    static void onUse(ServerPlayer player, Entity entity) {
        Post post = of(entity);
        if (post == null) return;
        if (!post.person.battles()) {
            say(player, post, post.person.lines().talk());
            return;
        }
        if (BEATEN.getOrDefault(player.getUUID(), Set.of()).contains(post.beatenKey())) {
            say(player, post, post.person.lines().after());
            return;
        }
        MinecraftServer server = player.getServer();
        if (server == null || post.stage != Stage.WATCH || !ready(player, post, server.overworld().getGameTime())) return;
        engage(post, player);
        talk(post, player);
    }

    private static void say(ServerPlayer player, Post post, @Nullable String line) {
        if (line == null || line.isEmpty()) return;
        Component name = post.person.battles() ? post.person.trainer().getName().getComponent() : post.entity.getName();
        player.sendSystemMessage(Component.empty().append(name.copy().withStyle(ChatFormatting.GOLD)).append(": ")
                .append(line.replace("\n", " ")));
    }

    static boolean isPost(Entity entity) {
        return entity.getTags().contains(TAG) && of(entity) != null;
    }

    private static @Nullable Post of(Entity entity) {
        for (Post post : POSTS.values()) {
            if (post.entity == entity) return post;
        }
        return null;
    }

    static void onLoad(Entity entity, ServerLevel level) {
        if (!entity.getTags().contains(TAG)) return;
        for (Post post : POSTS.values()) {
            if (post.entity == entity || post.mark == entity) return;
        }
        entity.discard();
    }

    static void onLeave(ServerPlayer player, ServerLevel from) {
        Post post = ENGAGED.get(player.getUUID());
        if (post != null && post.stage != Stage.BATTLE) back(post);
        String prefix = from.dimension().location() + "|";
        Set<String> beaten = BEATEN.get(player.getUUID());
        if (beaten != null) {
            beaten.removeIf(key -> key.startsWith(prefix));
            if (beaten.isEmpty()) BEATEN.remove(player.getUUID());
        }
    }

    static void onDisconnect(ServerPlayer player) {
        Post post = ENGAGED.get(player.getUUID());
        if (post != null) back(post);
    }

    static void clear(boolean everything) {
        for (Post post : POSTS.values()) {
            unmark(post);
            post.entity.discard();
        }
        POSTS.clear();
        ENGAGED.clear();
        if (!everything) return;
        BEATEN.clear();
        RESTING.clear();
        MISSING.clear();
    }

    private static void face(NPCEntity npc, float yaw, float most) {
        float turned = Mth.approachDegrees(npc.getYRot(), yaw, most);
        npc.setYRot(turned);
        npc.setYHeadRot(turned);
        npc.setYBodyRot(turned);
    }

    private static float towards(Vec3 from, Vec3 to) {
        return (float) (Mth.atan2(to.z - from.z, to.x - from.x) * Mth.RAD_TO_DEG) - 90;
    }

    private static double flat(Vec3 a, Vec3 b) {
        return Math.sqrt((a.x - b.x) * (a.x - b.x) + (a.z - b.z) * (a.z - b.z));
    }

    /** The top of the highest ground at x, z that a person fits on, searched down from just above guess. */
    static double standY(Level level, double x, double z, double guess) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int top = Mth.floor(guess) + 3;
        for (int y = top; y >= top - 12; y--) {
            pos.set(Mth.floor(x), y, Mth.floor(z));
            VoxelShape shape = level.getBlockState(pos).getCollisionShape(level, pos);
            if (shape.isEmpty()) continue;
            if (open(level, pos.above()) && open(level, pos.above(2))) return y + shape.max(Direction.Axis.Y);
        }
        return guess;
    }

    private static boolean open(Level level, BlockPos pos) {
        return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }
}
