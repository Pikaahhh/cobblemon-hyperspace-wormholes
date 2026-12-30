package dev.hyperspacewormholes.wormholes.client.battlecamera;

import com.cobblemon.mod.common.client.CobblemonClient;
import com.cobblemon.mod.common.client.battle.*;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.hyperspacewormholes.wormholes.client.*;
import dev.hyperspacewormholes.wormholes.client.burnssky.BurnsSkyRun;
import dev.hyperspacewormholes.wormholes.client.cinematic.UltraBurstCinematic;
import dev.hyperspacewormholes.wormholes.modes.Progression;
import dev.hyperspacewormholes.wormholes.zmove.BurnsSkyTimeline;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.phys.*;
import org.jetbrains.annotations.Nullable;

public final class BattleCamera {
    private static final double MAX_PITCH = 89;
    private static final double CULL_FOV = 70;
    private static final double CULL_GROW = 2.5;
    private static final double CULL_RADIUS = 3.5;
    private static final double CULL_KEEP_RADIUS = 4.0;
    private static final Map<UUID, Entity> BATTLERS = new HashMap<>();
    private static final Set<Integer> BATTLER_IDS = new HashSet<>();
    private static final List<Entity> BOSSES = new ArrayList<>();
    private static final List<Vec3> SUBJECTS = new ArrayList<>();
    private static final List<UUID> NEAR_IDS = new ArrayList<>(), FAR_IDS = new ArrayList<>();

    private static Set<Integer> hiddenBefore = new HashSet<>();
    private static Set<Integer> hiddenNow = new HashSet<>();
    private static double clock;
    private static long lastNanos;
    private static @Nullable UUID battleId;
    private static boolean active;
    private static @Nullable ArenaShot arenaShot;
    private static float lastYaw;
    private static @Nullable Shot lastShot;

    public record Shot(Vec3 position, float yaw, float pitch, float roll, float fov) {}

    record Pose(Vec3 pos, Vec3 look, Vec3 up, double fov) {}

    public static boolean isActive() {
        return active;
    }

    public static @Nullable Shot lastShot() {
        return lastShot;
    }

    private static double updateClock() {
        long nanos = System.nanoTime();
        if (lastNanos != 0 && active && !Minecraft.getInstance().isPaused()) {
            clock += Math.min((nanos - lastNanos) / 5.0e7, 5);
        }
        lastNanos = nanos;
        return clock;
    }

    static void tick(Minecraft mc) {
        ClientBattle battle = CobblemonClient.INSTANCE.getBattle();
        double now = updateClock();
        if (battle == null || mc.player == null) {
            reset();
            active = false;
            return;
        }
        if (!battle.getBattleId().equals(battleId)) {
            reset();
            battleId = battle.getBattleId();
        }
        findBattlerIds(mc, battle);
        findBattlers(mc);

        Map<Integer, BurnsSkyRun> runs = BurnsSkyClient.runs();
        List<Entity> nearEntities = NEAR_IDS.stream().map(BATTLERS::get).filter(Objects::nonNull).toList();
        updateArenaShot(mc, nearEntities, !runs.isEmpty(), getBallBox(mc, runs), now);
        active = BattleCameraClient.isEnabled() && arenaShot != null && !battle.getMinimised()
                && mc.getCameraEntity() == mc.player && !mc.player.isPassenger() && !UltraBurstCinematic.isPlaying();
    }

    private static void updateArenaShot(Minecraft mc, List<Entity> allies, boolean burns, @Nullable AABB ball, double now) {
        if (arenaShot != null && arenaShot.staysPut(BOSSES)) return;
        if (BOSSES.isEmpty()) {
            arenaShot = null;
            return;
        }
        if (arenaShot == null || !arenaShot.isFor(BOSSES)) arenaShot = new ArenaShot(BOSSES);
        arenaShot.tick(mc, BOSSES, allies, burns, ball, now);
    }

    private static void reset() {
        battleId = null;
        NEAR_IDS.clear();
        FAR_IDS.clear();
        BATTLERS.clear();
        BATTLER_IDS.clear();
        BOSSES.clear();
        arenaShot = null;
    }

    private static void findBattlerIds(Minecraft mc, ClientBattle battle) {
        ClientBattleActor own = battle.getParticipatingActor(mc.player.getUUID());
        ClientBattleSide nearSide = own != null ? own.getSide() : battle.getSide1();
        NEAR_IDS.clear();
        FAR_IDS.clear();
        for (ClientBattleSide side : battle.getSides()) {
            List<UUID> ids = side == nearSide ? NEAR_IDS : FAR_IDS;
            for (ClientBattleActor actor : side.getActors()) {
                for (ActiveClientBattlePokemon slot : actor.getActivePokemon()) {
                    ClientBattlePokemon pokemon = slot.getBattlePokemon();
                    if (pokemon != null) ids.add(pokemon.getUuid());
                }
            }
        }
    }

    private static void findBattlers(Minecraft mc) {
        BATTLERS.clear();
        BATTLER_IDS.clear();
        BOSSES.clear();
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof PokemonEntity pokemon) || entity.isRemoved()) continue;
            UUID id = pokemon.getPokemon().getUuid();
            if (!NEAR_IDS.contains(id) && !FAR_IDS.contains(id)) continue;
            BATTLERS.put(id, entity);
            BATTLER_IDS.add(entity.getId());
        }
        // You fight a copy of the boss and the copy has its own id
        for (UUID id : FAR_IDS) {
            if (BATTLERS.containsKey(id)) continue;
            Entity boss = BossClient.getEntity(id);
            if (boss == null || boss.isRemoved()) continue;
            BATTLERS.put(id, boss);
            BATTLER_IDS.add(boss.getId());
            if (BossClient.getCamera(boss) == null && isMiniboss(boss)) continue;
            if (!BOSSES.contains(boss)) BOSSES.add(boss);
        }
    }

    private static boolean isMiniboss(Entity boss) {
        return boss instanceof PokemonEntity pokemon
                && pokemon.getEntityData().get(PokemonEntity.getASPECTS()).contains(Progression.MINIBOSS_ASPECT);
    }

    private static @Nullable AABB getBallBox(Minecraft mc, Map<Integer, BurnsSkyRun> runs) {
        for (BurnsSkyRun run : List.copyOf(runs.values())) {
            if (!BOSSES.contains(mc.level.getEntity(run.payload.userId()))) continue;
            double age = mc.level.getGameTime() - run.start;
            Vec3 centre = run.getBallPos(mc, age, 1.0f);
            double radius = BurnsSkyTimeline.getBallRadius(age) * BurnsSkyTimeline.BALL_OUTER;
            if (radius > 0) return new AABB(centre, centre).inflate(radius);
        }
        return null;
    }

    public static @Nullable Shot updateShot(float partialTick) {
        Set<Integer> old = hiddenBefore;
        hiddenBefore = hiddenNow;
        hiddenNow = old;
        hiddenNow.clear();

        boolean playing = active && !UltraBurstCinematic.isPlaying();
        lastShot = playing ? toShot(arenaShot.getPose(updateClock())) : null;
        return lastShot;
    }

    private static Shot toShot(Pose pose) {
        Vec3 forward = pose.look.subtract(pose.pos).normalize();
        SUBJECTS.clear();
        SUBJECTS.add(pose.look);
        for (Entity entity : BATTLERS.values()) SUBJECTS.add(entity.getBoundingBox().getCenter());
        if (forward.horizontalDistance() >= 1e-4) lastYaw = (float) Math.toDegrees(Mth.atan2(-forward.x, forward.z));
        float pitch = (float) Mth.clamp(-Math.toDegrees(Math.asin(Mth.clamp(forward.y, -1, 1))), -MAX_PITCH, MAX_PITCH);
        return new Shot(pose.pos, lastYaw, pitch, 0, (float) Mth.clamp(pose.fov, 5, 110));
    }

    public static boolean isHidden(Entity entity) {
        if (lastShot == null || !active || BATTLER_IDS.contains(entity.getId())) return false;
        if (!(entity instanceof LivingEntity || entity instanceof ItemEntity || entity instanceof VehicleEntity)) return false;
        AABB box = entity.getBoundingBox();
        double radius = hiddenBefore.contains(entity.getId()) ? CULL_KEEP_RADIUS : CULL_RADIUS;
        radius *= Mth.clamp(CULL_FOV / Math.max(1, lastShot.fov), 1, CULL_GROW);
        boolean hide = box.distanceToSqr(lastShot.position) < radius * radius
                || !(entity instanceof PokemonEntity) && blocksView(box.inflate(0.1));
        if (hide) hiddenNow.add(entity.getId());
        return hide;
    }

    private static boolean blocksView(AABB box) {
        for (Vec3 subject : SUBJECTS) {
            if (box.clip(lastShot.position, subject).isPresent()) return true;
        }
        return false;
    }

    public static boolean isBattler(Entity entity) {
        return active && lastShot != null && BATTLER_IDS.contains(entity.getId());
    }
}
