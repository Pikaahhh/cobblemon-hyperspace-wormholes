package dev.hyperspacewormholes.hyperspace;

import static dev.hyperspacewormholes.hyperspace.HoopaRings.HELD_RING_ROTATION;
import static dev.hyperspacewormholes.hyperspace.HoopaRings.RING_YELLOW;
import static dev.hyperspacewormholes.hyperspace.HoopaRings.UPRIGHT;
import static dev.hyperspacewormholes.hyperspace.HoopaRings.createDisplay;
import static dev.hyperspacewormholes.hyperspace.HoopaRings.createDust;
import static dev.hyperspacewormholes.hyperspace.HoopaRings.createPose;
import static dev.hyperspacewormholes.hyperspace.HoopaRings.moveDisplay;
import static dev.hyperspacewormholes.hyperspace.HoopaRings.playSound;
import static dev.hyperspacewormholes.hyperspace.HoopaRings.spawnParticles;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.pokemon.Pokemon;
import dev.hyperspacewormholes.Packets;
import io.netty.buffer.ByteBuf;
import java.util.*;
import net.minecraft.core.particles.*;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.*;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;

public final class HoopaFeed {
    public static final String GROUP = "hoopa_confined_hyperspace";
    private static final String FEED_ANIMATION = "feed";
    private static final String DONUT_TAG = "hyperspace_wormholes_hoopa_donut";

    // These are all ticks into the feed animation. Change one and it won't line up anymore
    private static final int CATCH_DONUT = 10;
    private static final List<Integer> BITE_TICKS = List.of(21, 31, 41, 52);
    private static final int LAST_BITE = BITE_TICKS.getLast();
    private static final int BURP = 68;
    private static final int FACE_DISTORTION = 72;
    private static final int GLOW_START = 84, GLOW_END = 107;
    private static final int FIRST_SPARK = 103, LAST_SPARK = 138;
    private static final int THROW_RING = 163;
    private static final int ANIMATION_END = 180;
    private static final int RECALL_HOOPA = 196;

    private static final int CRUMB_TICKS = 4;
    private static final int TURN_TICKS = 8;
    private static final int RING_MOVE_TICKS = 2, RING_FLARE_TICKS = 3;

    private static final double DISTORTION_HEIGHT = 1.5;
    private static final double RING_ARC = 0.7, RING_ARC_PER_BLOCK = 0.05, RING_ARC_MAX = 2.5;
    private static final float RING_FLARE_SIZE = 4;
    private static final float RING_SPIN = 40;
    private static final float MIN_TURN = 0.5f;
    private static final double DONUT_ARC = 0.3;
    private static final float BITE_SIZE = 0.15f;
    private static final int PINK = 0xFF47CA, PALE_PINK = 0xFFD5FF;

    // Pixels of Confined's model (left, up, forward), HoopaBody turns them into blocks
    private static final float DONUT_PIXELS = 5.6f;
    private static final float RING_PIXELS = 5;
    private static final Vec3 DONUT_IN_HANDS = new Vec3(0, 8.93, 6.43);
    private static final Vec3 RING_IN_HAND = new Vec3(13.9, 7.78, -0.24);

    private static final Map<UUID, HoopaFeed> SCENES = new HashMap<>();

    public enum Action { PLAY, STOP, TURN, SHRINK }

    public record HoopaAnimationPacket(int entityId, Action action, String animation, float yaw) implements CustomPacketPayload {
        public static final Type<HoopaAnimationPacket> TYPE = new Type<>(Hyperspace.id("hoopa_feed"));
        public static final StreamCodec<ByteBuf, HoopaAnimationPacket> CODEC =
                StreamCodec.composite(ByteBufCodecs.VAR_INT, HoopaAnimationPacket::entityId,
                        ByteBufCodecs.idMapper(id -> Action.values()[id], Action::ordinal), HoopaAnimationPacket::action,
                        ByteBufCodecs.STRING_UTF8, HoopaAnimationPacket::animation,
                        ByteBufCodecs.FLOAT, HoopaAnimationPacket::yaw, HoopaAnimationPacket::new);

        @Override
        public Type<HoopaAnimationPacket> type() { return TYPE; }
    }

    private final ServerPlayer player;
    private final ServerLevel level;
    private final Distortions.Distortion distortion;
    private final HoopaSendOut sendOut;
    private ItemStack donut;
    private int age = -1;
    private boolean portalOpened;

    private PokemonEntity hoopa;
    private Vec3 hoopaPos;
    private float yaw;
    private float lastSentYaw;

    private Vec3 donutStart;
    private Vec3 ringStart;
    private Vec3 ringTarget;
    private float ringSize;
    private int openPortalAt = Integer.MAX_VALUE;
    private @Nullable Display.ItemDisplay donutDisplay;
    private @Nullable Display.ItemDisplay ringDisplay;

    private HoopaFeed(ServerPlayer player, Distortions.Distortion distortion, ItemStack donut, HoopaSendOut sendOut) {
        this.player = player;
        level = player.serverLevel();
        this.distortion = distortion;
        this.donut = donut;
        this.sendOut = sendOut;
        hoopaPos = sendOut.pos;
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent event) -> SCENES.values().forEach(HoopaFeed::returnUnusedDonut));
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> SCENES.clear());
        Packets.toClient(HoopaAnimationPacket.TYPE, HoopaAnimationPacket.CODEC);
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> SCENES.values().removeIf(HoopaFeed::tickUntilOver));
        Scenes.removeLeftovers(DONUT_TAG);
    }

    static boolean isGone(ServerPlayer player) {
        return player.isRemoved() || player.hasDisconnected();
    }

    public static boolean isBusy(ServerPlayer player, Distortions.Distortion distortion, @Nullable PokemonEntity hoopa) {
        if (SCENES.containsKey(player.getUUID())) return true;
        for (HoopaFeed scene : SCENES.values()) {
            if (scene.distortion == distortion || hoopa != null && scene.sendOut.getHoopa() == hoopa) return true;
        }
        return false;
    }

    public static void start(ServerPlayer player, Distortions.Distortion distortion, ItemStack donut,
                             @Nullable PokemonEntity existingHoopa, Pokemon pokemon) {
        HoopaSendOut sendOut = new HoopaSendOut(player, pokemon, existingHoopa, distortion.base());
        SCENES.put(player.getUUID(), new HoopaFeed(player, distortion, donut, sendOut));
        sendOut.start();
    }

    private boolean tickUntilOver() {
        if (tickScene()) return false;
        end();
        return true;
    }

    private boolean tickScene() {
        if (!sendOut.isReady()) {
            if (sendOut.waitForHoopa()) return true;
            returnUnusedDonut();
            return false;
        }
        hoopa = sendOut.getHoopa();
        if (hoopa.isRemoved() || isGone(player) || hoopa.level() != player.level()) {
            returnUnusedDonut();
            return false;
        }

        age++;
        if (age == 0) startEating();
        boolean turned = turnHoopa();
        if (age <= LAST_BITE + CRUMB_TICKS || age == BURP) eatDonut(turned);
        if (age == GLOW_START) distortion.rift.stir(level);
        spawnGlow();
        if (age == THROW_RING) throwRing();
        if (age >= THROW_RING && !ringDisplay.isRemoved()) flyRing();
        if (age == openPortalAt) openPortal();

        if (age >= ANIMATION_END && sendOut.wasOut && ringDisplay.isRemoved()) return false;
        if (age < RECALL_HOOPA) return true;
        sendOut.recall(yaw);
        return false;
    }

    private void startEating() {
        if (!sendOut.wasOut) hoopaPos = hoopa.position();
        yaw = getYawTo(hoopaPos, player.position());
        HoopaBody.holdInPlace(hoopa, hoopaPos, yaw);
        sendAnimation(hoopa, Action.PLAY, FEED_ANIMATION, yaw);
        lastSentYaw = yaw;

        Vec3 playerHand = player.getHandHoldingItemAngle(donut.getItem());
        donutStart = player.getEyePosition().add(playerHand).add(0, -0.4, 0);
        Display.ItemDisplay display = createDisplay(level, donutStart, donut.copyWithCount(1),
                HoopaBody.rotateByYaw(yaw, UPRIGHT), getDonutSize());
        donutDisplay = Scenes.spawn(level, display, DONUT_TAG);
    }

    private boolean turnHoopa() {
        boolean facesPlayer = age < FACE_DISTORTION;
        Vec3 target = facesPlayer ? player.position() : distortion.base();
        float targetYaw = getYawTo(hoopaPos, target);
        if (age < FACE_DISTORTION + TURN_TICKS) {
            float maxTurn = facesPlayer ? 6 : 180f / TURN_TICKS;
            yaw = Mth.approachDegrees(yaw, targetYaw, maxTurn);
        } else {
            yaw = targetYaw;
        }
        HoopaBody.holdInPlace(hoopa, hoopaPos, yaw);

        if (Math.abs(Mth.wrapDegrees(yaw - lastSentYaw)) <= MIN_TURN) return false;
        sendAnimation(hoopa, Action.TURN, "", yaw);
        lastSentYaw = yaw;
        return true;
    }

    private void eatDonut(boolean turned) {
        int bitesTaken = 0;
        Vec3 donutPos = HoopaBody.getHandPos(hoopa, hoopaPos, yaw, DONUT_IN_HANDS);
        for (int bite : BITE_TICKS) {
            if (age < bite) break;
            if (age == bite) playSound(level, donutPos, SoundEvents.GENERIC_EAT, 0.8f, 1.1f + 0.1f * bitesTaken);
            if (age <= bite + CRUMB_TICKS && age % 3 == 0) {
                ItemParticleOption crumb = new ItemParticleOption(ParticleTypes.ITEM, donut);
                level.sendParticles(crumb, donutPos.x, donutPos.y, donutPos.z, 1, 0.04, 0.03, 0.04, 0.02);
            }
            bitesTaken++;
        }

        boolean moves = age <= CATCH_DONUT || turned && age < LAST_BITE || BITE_TICKS.contains(age);
        if (age == LAST_BITE) Scenes.remove(donutDisplay);
        else if (moves) moveDonut(donutPos, bitesTaken);
        if (age == BURP) playSound(level, donutPos, SoundEvents.PLAYER_BURP, 0.5f, 1.6f);
    }

    private void moveDonut(Vec3 donutPos, int bitesTaken) {
        double progress = Math.min(1, age / (double) CATCH_DONUT);
        double arc = DONUT_ARC * 4 * progress * (1 - progress);
        Vec3 offset = donutPos.subtract(donutStart).scale(progress).add(0, arc, 0);
        float size = getDonutSize() * (1 - BITE_SIZE * bitesTaken);
        moveDisplay(donutDisplay, createPose(offset, HoopaBody.rotateByYaw(yaw, UPRIGHT), size), 1);
    }

    private float getDonutSize() {
        return (float) (DONUT_PIXELS * HoopaBody.getScale(hoopa));
    }

    private void spawnGlow() {
        double width = hoopa.getBbWidth(), height = hoopa.getBbHeight();
        Vec3 centre = hoopa.position().add(0, height / 2, 0);
        if (age == GLOW_START) {
            level.sendParticles(ParticleTypes.END_ROD, centre.x, centre.y, centre.z, 3, 0.3, 0.4, 0.3, 0.04);
            DustParticleOptions dust = createDust(PINK, 1f);
            level.sendParticles(dust, centre.x, centre.y, centre.z, 16, width * 0.6, height * 0.5, width * 0.6, 0);
            playSound(level, centre, SoundEvents.BEACON_POWER_SELECT, 0.8f, 1.5f);
        }
        if (age > GLOW_START && age < GLOW_END && age % 3 == 0) {
            DustParticleOptions dust = createDust(age % 6 == 0 ? PALE_PINK : PINK, 1f);
            level.sendParticles(dust, centre.x, centre.y, centre.z, 6, width * 0.5, height * 0.45, width * 0.5, 0);
        }
        if (age != FIRST_SPARK && age != LAST_SPARK) return;
        Vec3 head = hoopa.position().add(0, height * 0.85, 0);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, head.x, head.y, head.z, 6, 0.35, 0.2, 0.35, 0.05);
        playSound(level, head, SoundEvents.AMETHYST_CLUSTER_BREAK, 0.7f, age == LAST_SPARK ? 1.6f : 1.2f);
    }

    private void throwRing() {
        ringSize = (float) (RING_PIXELS * HoopaBody.getScale(hoopa));
        ringStart = HoopaBody.getHandPos(hoopa, hoopa.position(), yaw, RING_IN_HAND);
        ringTarget = distortion.base().add(distortion.normal().scale(0.1)).add(0, DISTORTION_HEIGHT, 0);
        openPortalAt = THROW_RING + HoopaSummon.getFlightTicks(ringStart, ringTarget);

        ItemStack ring = new ItemStack(ModItems.HOOPA_THROWN_RING.get());
        ringDisplay = Scenes.spawn(level, createDisplay(level, ringStart, ring,
                HoopaBody.rotateByYaw(yaw, HELD_RING_ROTATION), ringSize), DONUT_TAG);
        playSound(level, ringStart, SoundEvents.TRIDENT_THROW.value(), 1f, 1.3f);
        playSound(level, ringStart, SoundEvents.PLAYER_ATTACK_SWEEP, 0.6f, 1.6f);
    }

    private void flyRing() {
        int ringAge = age - THROW_RING;
        int flightTicks = openPortalAt - THROW_RING;
        Quaternionf flatOnWall = HoopaBody.rotateByYaw(getYawTo(Vec3.ZERO, distortion.normal()), UPRIGHT);
        if (ringAge >= flightTicks + RING_FLARE_TICKS) Scenes.remove(ringDisplay);
        if (ringAge == flightTicks) {
            Vec3 offset = ringTarget.subtract(ringStart);
            float flareSize = ringSize * RING_FLARE_SIZE;
            moveDisplay(ringDisplay, createPose(offset, flatOnWall, flareSize), RING_FLARE_TICKS);
            spawnParticles(level, ParticleTypes.END_ROD, ringTarget, 16, 0.3, 0.12);
            spawnParticles(level, createDust(RING_YELLOW, 1.2f), ringTarget, 14, 0.4, 0);
        }
        if (ringAge >= flightTicks) return;

        for (int half = 0; half < 2; half++) {
            Vec3 ringPos = getRingPos((ringAge + half * 0.5) / flightTicks);
            RingFlight.spawnTrail(level, ringPos, half == 0);
            if (ringAge % 2 == half) spawnParticles(level, ParticleTypes.WAX_ON, ringPos, 1, 0.1, 0);
        }

        if (ringAge % RING_MOVE_TICKS != 0) return;
        int nextAge = Math.min(ringAge + RING_MOVE_TICKS, flightTicks);
        Vec3 offset = getRingPos((double) nextAge / flightTicks).subtract(ringStart);
        Quaternionf rotation = flatOnWall;
        if (nextAge < flightTicks) rotation = HoopaBody.rotateByYaw(yaw + RING_SPIN * nextAge, HELD_RING_ROTATION);
        moveDisplay(ringDisplay, createPose(offset, rotation, ringSize), nextAge - ringAge);
    }

    private Vec3 getRingPos(double progress) {
        double arc = Math.min(RING_ARC + RING_ARC_PER_BLOCK * ringStart.distanceTo(ringTarget), RING_ARC_MAX);
        return ringStart.lerp(ringTarget, progress).add(0, arc * 4 * progress * (1 - progress), 0);
    }

    private void openPortal() {
        portalOpened = true;
        boolean stillExists = WorldData.get(level.getServer()).distortions.contains(distortion);
        if (!stillExists || !Distortions.open(player, distortion, donut)) returnDonut();
        if (!stillExists) Distortions.sendNoneNearby(player);
    }

    private void returnUnusedDonut() {
        if (!portalOpened) returnDonut();
    }

    private void returnDonut() {
        if (donut.isEmpty()) return;
        ItemStack returned = donut;
        donut = ItemStack.EMPTY;
        if (isGone(player)) {
            level.addFreshEntity(new ItemEntity(level, hoopaPos.x, hoopaPos.y + 0.5, hoopaPos.z, returned));
        } else if (!player.getInventory().add(returned)) {
            player.drop(returned, false);
        }
    }

    private void end() {
        Scenes.remove(donutDisplay);
        Scenes.remove(ringDisplay);
        PokemonEntity sentOut = sendOut.getHoopa();
        if (sentOut == null || sentOut.isRemoved()) return;
        if (age >= 0 && age < ANIMATION_END) sendAnimation(sentOut, Action.STOP, "", yaw);
        if (age < RECALL_HOOPA) sendOut.recall(yaw);
    }

    static float getYawTo(Vec3 from, Vec3 to) {
        return (float) Math.toDegrees(Math.atan2(-(to.x - from.x), to.z - from.z));
    }

    static void sendAnimation(PokemonEntity hoopa, Action action, String animation, float yaw) {
        ServerLevel level = (ServerLevel) hoopa.level();
        Set<ServerPlayer> players = new HashSet<>(level.getChunkSource().chunkMap.getPlayersWatching(hoopa));
        players.addAll(level.getPlayers(player -> player.distanceToSqr(hoopa) < 64 * 64));
        for (ServerPlayer player : players) {
            PacketDistributor.sendToPlayer(player, new HoopaAnimationPacket(hoopa.getId(), action, animation, yaw));
        }
    }
}
