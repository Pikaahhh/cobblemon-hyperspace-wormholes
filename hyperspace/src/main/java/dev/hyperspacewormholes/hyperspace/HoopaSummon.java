package dev.hyperspacewormholes.hyperspace;

import com.cobblemon.mod.common.api.pokemon.PokemonProperties;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.mojang.math.Transformation;
import dev.hyperspacewormholes.hyperspace.mixin.DisplayAccessor;
import dev.hyperspacewormholes.hyperspace.mixin.ItemDisplayAccessor;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Brightness;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.DoubleFunction;

/** Runs the scene where Hoopa throws a ring and a Pokemon comes out of it. */
public class HoopaSummon {
    private static final String TAG = "hyperspace_wormholes_hoopa_summon";

    private record Thrower(String summon, String hold, String grab, int throwAt, int clipEnd, double[] ringFrom,
                           double[] ringTo, float ringPx, int catchAt, int catchEnd) {
    }

    private static final Thrower CONFINED = new Thrower("summon", null, null, 83, 99, HoopaFeed.RING_FROM, HoopaFeed.RING_FROM,
            HoopaFeed.RING_PX, 0, 0);
    private static final Thrower UNBOUND = new Thrower("hoopa_unbound_hyperspace/summon", "hoopa_unbound_hyperspace/hold",
            "hoopa_unbound_hyperspace/catch", 60, 90, new double[]{-15.45, 71.93, 49.17}, new double[]{-22.33, 79.85, 40.46},
            8, 10, 36);

    private static final int CHARGE = 4, HOLD_EARLY = 3;
    private static final int GROW = 8, SETTLE = 4, FILL = 13, OUT_AT = 22, CRY_AFTER = 2, CLOSE_AFTER = 16, SHRINK = 12;
    private static final int LAND_AFTER = 4, LAND = 30, MIN_EMERGE = 30, CLIP_OFF_AFTER = 3;
    private static final double HOOPA_REACH = 24, MIN_INSIDE = 1.8, ROOM = 1.4, PAD = 0.8, GROUND_GAP = 0.3;
    private static final double SPEED = 0.075, LEAP = 0.3, OUT_PAST = 0.9, FLY_PAST = 1.4, START_BEHIND = 0.3, DEPTH = 0.7;
    private static final double DROP_SPEED = 0.2, ABOVE_HEAD = 3, ABOVE_HEIGHT = 0.6;
    private static final double HOVER_DRIFT = 0.5, BOB = 0.1;
    private static final float INSIDE = 36.4f / 16f, BAR = 5.2f / 16f, RIM = 20.8f / 16f;
    private static final float WIDTH = 46.8f / 16f, HOOP = 0.45f / WIDTH;
    private static final float SPRING = 1.4f;
    private static final double EASE = 1.6;
    private static final double BACK_SPEED = 1.1;
    private static final int BACK_MIN = 6, BACK_MAX = 18;
    private static final double FLY_SPIN = 16, THROW_OUT = 0.42, THROW_LIFT = 0.12;
    static final int POSE = 8;
    static final Quaternionfc FLAT = new Quaternionf().rotationX((float) Math.PI / 2), UPRIGHT = new Quaternionf();

    private static final List<Run> runs = new ArrayList<>();
    private static final List<Resize> resizes = new ArrayList<>();
    private static final List<Flight> flights = new ArrayList<>();
    private static final Set<UUID> ours = new HashSet<>();

    public record Wrist(double[] at, double[] fore, float[] turn) {
    }

    public record Track(int entity, float[] poses) implements CustomPacketPayload {
        public static final Type<Track> TYPE = new Type<>(Hyperspace.id("hoopa_track"));
        public static final StreamCodec<FriendlyByteBuf, Track> CODEC = CustomPacketPayload.codec(Track::write, Track::read);

        private void write(FriendlyByteBuf buf) {
            buf.writeVarInt(entity);
            buf.writeVarInt(poses.length);
            for (float number : poses) buf.writeFloat(number);
        }

        private static Track read(FriendlyByteBuf buf) {
            int entity = buf.readVarInt();
            float[] poses = new float[buf.readVarInt()];
            for (int i = 0; i < poses.length; i++) poses[i] = buf.readFloat();
            return new Track(entity, poses);
        }

        @Override
        public Type<Track> type() {
            return TYPE;
        }
    }

    public record Clip(int entity, double x, double y, double z, float nx, float ny, float nz, boolean on) implements CustomPacketPayload {
        public static final Type<Clip> TYPE = new Type<>(Hyperspace.id("hoopa_clip"));
        public static final StreamCodec<FriendlyByteBuf, Clip> CODEC = CustomPacketPayload.codec(Clip::write, Clip::read);

        private void write(FriendlyByteBuf buf) {
            buf.writeVarInt(entity);
            buf.writeDouble(x);
            buf.writeDouble(y);
            buf.writeDouble(z);
            buf.writeFloat(nx);
            buf.writeFloat(ny);
            buf.writeFloat(nz);
            buf.writeBoolean(on);
        }

        private static Clip read(FriendlyByteBuf buf) {
            return new Clip(buf.readVarInt(), buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readFloat(),
                    buf.readFloat(), buf.readFloat(), buf.readBoolean());
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    private static class Run {
        ServerLevel level;
        ServerPlayer player;
        PokemonEntity hoopa, summoned;
        Thrower thrower = CONFINED;
        Vec3 centre, normal, hoopaSpot, ringFrom, bend, out, in, hovered, landFrom, landTo, backFrom, backTo;
        Wrist off, on;
        float hoopaYaw, ringSize, scale, facing, hoop = HOOP;
        int age = -1, arrive, emerge, done, closeAt, backAt = -1, backTicks, home = -1, landAt = -1, land = -1;
        boolean noGravity, flier, released, clipped, keep, above;
        Display.ItemDisplay thrown, portal;
    }

    private static class Resize {
        Display display;
        Quaternionfc turn;
        float to;
        int ticks, age = -1;
    }

    private static class Flight {
        ServerLevel level;
        Display.ItemDisplay ring;
        Vec3 from, to, bend;
        boolean homing;
        int ticks, age = -1;
        @Nullable Runnable done;
    }

    public static final class Summoning {
        private final Run run;

        private Summoning(Run run) {
            this.run = run;
        }

        public boolean out() {
            return run.age >= run.done;
        }

        public boolean over() {
            return !runs.contains(run);
        }

        public PokemonEntity summoned() {
            return run.summoned;
        }

        public int landing() {
            return run.closeAt + SHRINK + backTicks(run, hand(run, run.hoopaSpot, run.hoopa.yBodyRot, run.on.at()));
        }

        public void landAt(int age) {
            run.land = age;
        }
    }

    public static Summoning ringIn(PokemonEntity hoopa, PokemonEntity summoned, Vec3 ground, Vec3 toward, int throwAt,
                                   Wrist off, Wrist on, float ringPx, Vec3 thrownFrom, double ringY, double inside) {
        Run run = new Run();
        run.level = (ServerLevel) hoopa.level();
        run.summoned = summoned;
        run.keep = true;
        run.flier = false;
        run.above = true;
        run.scale = (float) (inside / INSIDE);
        Vec3 flat = new Vec3(toward.x - ground.x, 0, toward.z - ground.z);
        run.normal = flat.lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 1) : flat.normalize();
        run.facing = HoopaFeed.yawTo(Vec3.ZERO, run.normal);
        run.normal = new Vec3(0, -1, 0);
        run.centre = new Vec3(ground.x, ringY, ground.z);
        run.in = run.centre.add(0, START_BEHIND, 0);
        run.out = ground;
        run.hoopa = hoopa;
        run.thrower = new Thrower(null, null, null, throwAt, -1, off.at(), on.at(), ringPx, 0, 0);
        run.off = off;
        run.on = on;
        run.hoopaSpot = thrownFrom;
        run.hoopaYaw = HoopaFeed.yawTo(run.hoopaSpot, run.centre);
        run.ringSize = (float) (ringPx * hoopaScale(hoopa));
        run.hoop = hoopFor(run.ringSize);
        run.ringFrom = hand(run, run.hoopaSpot, hoopa.yBodyRot, off.at());
        int flight = Mth.clamp((int) Math.round(run.ringFrom.distanceTo(run.centre) / HoopaFeed.RING_SPEED), 5, 30);
        run.arrive = throwAt + flight;
        int emergeTicks = Math.max(MIN_EMERGE, (int) Math.round(run.in.distanceTo(run.out) / DROP_SPEED));
        run.emerge = run.arrive + GROW + SETTLE + OUT_AT;
        run.done = run.emerge + emergeTicks;
        run.closeAt = run.done + CLOSE_AFTER;
        runs.add(run);
        return new Summoning(run);
    }

    public static double insideFor(PokemonEntity summoned) {
        return Math.max(MIN_INSIDE, Math.max(summoned.getBbWidth(), summoned.getBbHeight() * ABOVE_HEIGHT) * ROOM + PAD);
    }

    public static double outsideFor(double inside) {
        return inside / INSIDE * WIDTH;
    }

    public static double aboveFor(double height) {
        return height + ABOVE_HEAD;
    }

    public static void register() {
        PayloadTypeRegistry.playS2C().register(Clip.TYPE, Clip.CODEC);
        PayloadTypeRegistry.playS2C().register(Track.TYPE, Track.CODEC);
        ServerTickEvents.END_SERVER_TICK.register(HoopaSummon::tick);
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (entity.getTags().contains(TAG) && !ours.contains(entity.getUUID())) entity.discard();
        });
    }

    public static String start(ServerPlayer player, String properties, double distance) {
        ServerLevel level = player.serverLevel();
        PokemonEntity summoned;
        try {
            summoned = PokemonProperties.Companion.parse(properties).createEntity(level, null);
        } catch (RuntimeException e) {
            return "Couldn't make that Pokemon: " + e.getMessage();
        }
        Vec3 look = player.getLookAngle();
        Vec3 ahead = new Vec3(look.x, 0, look.z);
        ahead = ahead.lengthSqr() < 1.0E-4 ? Vec3.directionFromRotation(0, player.getYRot()) : ahead.normalize();
        Vec3 spot = player.position().add(ahead.scale(distance));
        Vec3 ground = ground(level, spot);
        if (ground == null) ground = new Vec3(spot.x, player.getY(), spot.z);

        Run run = new Run();
        run.level = level;
        run.player = player;
        run.summoned = summoned;
        run.flier = summoned.getBehaviour().getMoving().getFly().getCanFly();
        double inside = Math.max(MIN_INSIDE, Math.max(summoned.getBbHeight(), summoned.getBbWidth()) * ROOM + PAD);
        run.scale = (float) (inside / INSIDE);
        run.normal = ahead.scale(-1);
        run.facing = HoopaFeed.yawTo(Vec3.ZERO, run.normal);
        run.centre = ground.add(0, inside / 2 + run.scale * BAR + GROUND_GAP, 0);
        double depth = Math.max(summoned.getBbWidth(), summoned.getBbHeight()) * DEPTH;
        double feet = run.centre.y - summoned.getBbHeight() / 2;
        run.in = new Vec3(run.centre.x, feet, run.centre.z).subtract(run.normal.scale(depth + START_BEHIND));
        run.out = run.flier ? new Vec3(run.centre.x, feet, run.centre.z).add(run.normal.scale(depth + FLY_PAST))
                : new Vec3(run.centre.x, ground.y, run.centre.z).add(run.normal.scale(depth + OUT_PAST));
        run.hoopa = nearestHoopa(player);
        if (run.hoopa != null) {
            run.thrower = run.hoopa.getAspects().contains("unbound") ? UNBOUND : CONFINED;
            run.hoopaSpot = run.hoopa.position();
            run.hoopaYaw = HoopaFeed.yawTo(run.hoopaSpot, run.centre);
            run.ringSize = (float) (run.thrower.ringPx * hoopaScale(run.hoopa));
            run.hoop = hoopFor(run.ringSize);
            run.ringFrom = hand(run, run.hoopaSpot, run.hoopaYaw, run.thrower.ringFrom);
            int flight = Mth.clamp((int) Math.round(run.ringFrom.distanceTo(run.centre) / HoopaFeed.RING_SPEED), 5, 30);
            run.arrive = run.thrower.throwAt + flight;
        } else {
            run.arrive = 5;
        }
        int emergeTicks = Math.max(MIN_EMERGE, (int) Math.round(run.in.distanceTo(run.out) / SPEED));
        run.emerge = run.arrive + GROW + SETTLE + OUT_AT;
        run.done = run.emerge + emergeTicks;
        run.closeAt = run.done + CLOSE_AFTER;
        runs.add(run);
        return null;
    }

    static float hoopFor(float ringSize) {
        return ringSize / WIDTH;
    }

    static double hoopaScale(PokemonEntity hoopa) {
        return hoopa.getPokemon().getForm().getBaseScale() * hoopa.getPokemon().getEffectiveScale() / 16;
    }

    static DustParticleOptions dust(int rgb, float size) {
        return new DustParticleOptions(Vec3.fromRGB24(rgb).toVector3f(), size);
    }

    private static Vec3 hand(Run run, Vec3 spot, float yaw, double[] from) {
        return spot.add(handWay(yaw, from).scale(hoopaScale(run.hoopa)));
    }

    private static Vec3 handWay(float yaw, double[] way) {
        Vec3 ahead = Vec3.directionFromRotation(0, yaw);
        Vec3 left = new Vec3(ahead.z, 0, -ahead.x);
        return left.scale(way[0]).add(0, way[1], 0).add(ahead.scale(way[2]));
    }

    private static Quaternionf turnOf(float yaw, Wrist wrist) {
        float[] t = wrist.turn();
        return turned(yaw, new Quaternionf(t[0], t[1], t[2], t[3]));
    }

    private static int backTicks(Run run, Vec3 to) {
        return Mth.clamp((int) Math.round(run.centre.distanceTo(to) / BACK_SPEED), BACK_MIN, BACK_MAX);
    }

    private static PokemonEntity nearestHoopa(ServerPlayer player) {
        PokemonEntity best = null;
        double bestScore = Double.MAX_VALUE;
        for (PokemonEntity hoopa : player.level().getEntitiesOfClass(PokemonEntity.class, player.getBoundingBox().inflate(HOOPA_REACH),
                pokemon -> pokemon.getPokemon().getSpecies().getResourceIdentifier().getPath().equals("hoopa"))) {
            if (busy(hoopa)) continue;
            double score = hoopa.distanceToSqr(player) - (player.getUUID().equals(hoopa.getOwnerUUID()) ? 1.0E6 : 0);
            if (score < bestScore) {
                best = hoopa;
                bestScore = score;
            }
        }
        return best;
    }

    private static boolean busy(PokemonEntity hoopa) {
        for (Run run : runs) if (run.hoopa == hoopa) return true;
        return false;
    }

    static Vec3 ground(ServerLevel level, Vec3 at) {
        BlockPos.MutableBlockPos block = new BlockPos.MutableBlockPos();
        for (int dy = 3; dy >= -6; dy--) {
            block.set(Mth.floor(at.x), Mth.floor(at.y) + dy - 1, Mth.floor(at.z));
            var shape = level.getBlockState(block).getCollisionShape(level, block);
            if (shape.isEmpty()) continue;
            BlockPos above = block.above();
            if (!level.getBlockState(above).getCollisionShape(level, above).isEmpty()) continue;
            return new Vec3(at.x, block.getY() + shape.max(Direction.Axis.Y), at.z);
        }
        return null;
    }

    private static void tick(MinecraftServer server) {
        flights.removeIf(HoopaSummon::flying);
        resizes.removeIf(HoopaSummon::resizing);
        for (Iterator<Run> it = runs.iterator(); it.hasNext(); ) {
            Run run = it.next();
            if (!step(run)) {
                finish(run);
                it.remove();
            }
        }
    }

    private static boolean step(Run run) {
        run.age++;
        int age = run.age;
        ServerLevel level = run.level;
        if (run.hoopa != null && (run.hoopa.isRemoved() || run.hoopa.level() != level)) run.hoopa = null;
        Thrower thrower = run.thrower;
        if (run.hoopa != null) {
            if (age == 0 && thrower.summon != null) HoopaFeed.send(run.hoopa, thrower.summon, run.hoopaYaw);
            if (thrower.hold != null && age == thrower.clipEnd - HOLD_EARLY) HoopaFeed.send(run.hoopa, thrower.hold, run.hoopaYaw);
            if (age <= thrower.clipEnd || thrower.hold != null) hold(run);
            if (age < thrower.throwAt && !run.keep) charge(run, age);
            if (age == thrower.throwAt) throwRing(run);
        }
        if (run.thrown != null && run.backAt < 0) flyRing(run);

        int since = age - run.arrive;
        if (since == 0) openRing(run);
        if (since == 1) resize(run.portal, run.hoop, run.scale, GROW + SETTLE, true, run.above ? FLAT : UPRIGHT);
        if (since > 0 && since < GROW + SETTLE) rimSparkle(run, 2);
        if (since == GROW + SETTLE + FILL - 6) {
            level.playSound(null, run.centre.x, run.centre.y, run.centre.z, SoundEvents.PORTAL_TRIGGER, SoundSource.NEUTRAL, 0.35f, 1.9f);
        }
        if (since == GROW + SETTLE + FILL) fill(run);

        PokemonEntity summoned = run.summoned;
        if (age == run.emerge) bringOut(run);
        boolean here = summoned != null && !summoned.isRemoved() && age >= run.emerge;
        if (here && age > run.emerge && age <= run.done) carry(run, (age - run.emerge) / (float) (run.done - run.emerge));
        if (age > run.emerge && age < run.done && age % 2 == 0) rimSparkle(run, 3);
        if (age == run.done) {
            if (run.flier) run.hovered = here ? summoned.position() : run.out;
            else if (run.keep) run.released = true;
            else release(run);
            if (here) {
                level.sendParticles(ParticleTypes.END_ROD, summoned.getX(), summoned.getY() + summoned.getBbHeight() / 2, summoned.getZ(),
                        8, 0.4, 0.4, 0.4, 0.05);
            }
            level.playSound(null, run.centre.x, run.centre.y, run.centre.z, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.NEUTRAL, 1f, 1.2f);
        }
        if (age == run.done + CRY_AFTER && here) summoned.cry();
        if (!run.flier && age == run.done + CLIP_OFF_AFTER) clip(run, false);
        if (run.flier && here && run.hovered != null && run.landAt < 0) hover(run);

        int close = age - run.closeAt;
        if (close == 0) {
            if (run.flier) clip(run, false);
            item(run.portal, ModItems.HOOPA_PORTAL_CLOSED);
            resize(run.portal, run.scale, run.hoop, SHRINK, false, run.above ? FLAT : UPRIGHT);
            level.playSound(null, run.centre.x, run.centre.y, run.centre.z, SoundEvents.BEACON_DEACTIVATE, SoundSource.NEUTRAL, 0.6f, 1.6f);
        }
        if (close == SHRINK) goHome(run);
        if (run.backAt >= 0 && run.home < 0) flyHome(run);

        if (run.flier && run.home >= 0 && run.landAt < 0 && age >= run.home + LAND_AFTER) startLanding(run);
        if (run.landAt >= 0 && !run.released) land(run, (age - run.landAt) / (float) LAND);

        boolean caught = run.home >= 0 && age >= run.home + Math.max(0, thrower.catchEnd - thrower.catchAt);
        boolean settled = run.released || summoned == null || summoned.isRemoved();
        return !(caught && settled);
    }

    private static void charge(Run run, int age) {
        Thrower thrower = run.thrower;
        int sparkA = thrower.throwAt * 23 / 83, sparkB = thrower.throwAt * 58 / 83;
        ServerLevel level = run.level;
        PokemonEntity hoopa = run.hoopa;
        Vec3 middle = hoopa.position().add(0, hoopa.getBbHeight() / 2, 0);
        if (age == CHARGE) {
            level.sendParticles(dust(0xFFE145, 1f), middle.x, middle.y, middle.z, 16,
                    hoopa.getBbWidth() * 0.6, hoopa.getBbHeight() * 0.5, hoopa.getBbWidth() * 0.6, 0);
            level.playSound(null, middle.x, middle.y, middle.z, SoundEvents.BEACON_POWER_SELECT, SoundSource.NEUTRAL, 0.8f, 1.5f);
        }
        if (age > CHARGE && age < sparkA && age % 3 == 0) {
            level.sendParticles(dust(age % 6 == 0 ? 0xFFF3B0 : 0xF9C539, 1f), middle.x, middle.y, middle.z, 6,
                    hoopa.getBbWidth() * 0.5, hoopa.getBbHeight() * 0.45, hoopa.getBbWidth() * 0.5, 0);
        }
        if (age == sparkA || age == sparkB) {
            Vec3 head = hoopa.position().add(0, hoopa.getBbHeight() * 0.85, 0);
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, head.x, head.y, head.z, 6, 0.35, 0.2, 0.35, 0.05);
            level.playSound(null, head.x, head.y, head.z, SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.NEUTRAL, 0.7f, age == sparkB ? 1.6f : 1.2f);
        }
    }

    private static void hold(Run run) {
        PokemonEntity hoopa = run.hoopa;
        hoopa.getNavigation().stop();
        hoopa.setDeltaMovement(Vec3.ZERO);
        hoopa.setPos(run.hoopaSpot);
        hoopa.getBrain().eraseMemory(MemoryModuleType.LOOK_TARGET);
        hoopa.setYRot(run.hoopaYaw);
        hoopa.setYBodyRot(run.hoopaYaw);
        hoopa.setYHeadRot(run.hoopaYaw);
        hoopa.yRotO = run.hoopaYaw;
        hoopa.yBodyRotO = run.hoopaYaw;
        hoopa.yHeadRotO = run.hoopaYaw;
        hoopa.setXRot(0);
    }

    private static Display.ItemDisplay ringDisplay(ServerLevel level, Vec3 at, Quaternionfc turn, float size) {
        Display.ItemDisplay ring = EntityType.ITEM_DISPLAY.create(level);
        if (ring == null) return null;
        ring.setPos(at.x, at.y, at.z);
        ((ItemDisplayAccessor) ring).hyperspace_wormholes$setItem(new ItemStack(ModItems.HOOPA_THROWN_RING));
        ((DisplayAccessor) ring).hyperspace_wormholes$setBrightness(new Brightness(15, 15));
        ((DisplayAccessor) ring).hyperspace_wormholes$setTransformation(pose(turn, size));
        add(level, ring);
        return ring;
    }

    private static void throwRing(Run run) {
        Quaternionf held;
        if (run.off != null) {
            float yaw = run.hoopa.yBodyRot;
            held = turnOf(yaw, run.off);
            run.bend = run.ringFrom.add(handWay(yaw, run.off.fore()).scale(run.ringFrom.distanceTo(run.centre) * THROW_OUT));
        } else {
            held = turned(run.hoopaYaw, HoopaFeed.RING_TURN);
            run.bend = bend(run, run.ringFrom, run.centre);
        }
        run.thrown = ringDisplay(run.level, run.ringFrom, held, run.ringSize);
        int flight = run.arrive - run.thrower.throwAt;
        track(run.thrown, flightPoses(s -> curve(run.ringFrom, run.bend, run.centre, s), flight, false, held, portalTurn(run), run.ringSize));
        run.level.playSound(null, run.ringFrom.x, run.ringFrom.y, run.ringFrom.z, SoundEvents.TRIDENT_THROW.value(), SoundSource.NEUTRAL, 1f, 1.3f);
        run.level.playSound(null, run.ringFrom.x, run.ringFrom.y, run.ringFrom.z, SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.NEUTRAL, 0.6f, 1.6f);
    }

    private static void flyRing(Run run) {
        int age = run.age - run.thrower.throwAt, flight = run.arrive - run.thrower.throwAt;
        Display.ItemDisplay ring = run.thrown;
        if (age >= flight || ring.isRemoved()) {
            remove(ring);
            run.thrown = null;
            return;
        }
        trail(run.level, s -> curve(run.ringFrom, run.bend, run.centre, s), along((double) age / flight, false), along((age + 0.5) / flight, false));
    }

    private static void trail(ServerLevel level, DoubleFunction<Vec3> way, double a, double b) {
        for (int half = 0; half < 2; half++) {
            Vec3 here = way.apply(half == 0 ? a : b);
            level.sendParticles(dust(half == 0 ? 0xFFE145 : 0xF9C539, 1.3f), here.x, here.y, here.z, 2, 0.08, 0.08, 0.08, 0);
            level.sendParticles(ParticleTypes.END_ROD, here.x, here.y, here.z, 1, 0.05, 0.05, 0.05, 0.005);
        }
    }

    private static double along(double t, boolean homing) {
        return homing ? Math.pow(t, EASE) : 1 - Math.pow(1 - t, EASE);
    }

    private static float[] flightPoses(DoubleFunction<Vec3> way, int ticks, boolean homing, Quaternionfc from, Quaternionfc to, float size) {
        float[] poses = new float[ticks * POSE];
        Vec3 start = way.apply(0);
        double turns = Math.toRadians(Math.max(1, Math.round(ticks * FLY_SPIN / 90)) * 90);
        for (int i = 1; i <= ticks; i++) {
            double t = (double) i / ticks, s = along(t, homing);
            Quaternionf turn = new Quaternionf(from).slerp(to, (float) (t * t * (3 - 2 * t))).rotateZ((float) (turns * (homing ? -s : s)));
            pose(poses, i - 1, way.apply(s).subtract(start), turn, size);
        }
        return poses;
    }

    private static void pose(float[] poses, int tick, Vec3 at, Quaternionfc turn, float size) {
        int i = tick * POSE;
        poses[i] = (float) at.x;
        poses[i + 1] = (float) at.y;
        poses[i + 2] = (float) at.z;
        poses[i + 3] = turn.x();
        poses[i + 4] = turn.y();
        poses[i + 5] = turn.z();
        poses[i + 6] = turn.w();
        poses[i + 7] = size;
    }

    private static Transformation pose(Quaternionfc turn, float size) {
        return new Transformation(new Vector3f(), new Quaternionf(turn), new Vector3f(size, size, size), new Quaternionf());
    }

    private static Quaternionf turned(float yaw, Quaternionfc turn) {
        return new Quaternionf().rotationY((float) Math.toRadians(-yaw)).mul(turn);
    }

    private static Quaternionf portalTurn(Run run) {
        return turned(run.facing, run.above ? FLAT : UPRIGHT);
    }

    private static void track(@Nullable Display display, float[] poses) {
        if (display == null) return;
        Track track = new Track(display.getId(), poses);
        for (ServerPlayer player : ((ServerLevel) display.level()).players()) {
            if (player.distanceToSqr(display) < 160 * 160) ServerPlayNetworking.send(player, track);
        }
    }

    private static Vec3 bend(Run run, Vec3 hand, Vec3 far) {
        Vec3 side = new Vec3(hand.x - run.hoopaSpot.x, 0, hand.z - run.hoopaSpot.z);
        Vec3 out = Vec3.directionFromRotation(0, run.hoopaYaw).add(side.lengthSqr() < 1.0E-4 ? Vec3.ZERO : side.normalize()).normalize();
        double blocks = hand.distanceTo(far);
        return hand.add(out.scale(blocks * THROW_OUT)).add(0, blocks * THROW_LIFT, 0);
    }

    private static Vec3 curve(Vec3 from, Vec3 bend, Vec3 to, double s) {
        double r = 1 - s;
        return from.scale(r * r).add(bend.scale(2 * r * s)).add(to.scale(s * s));
    }

    static void fly(ServerLevel level, Vec3 from, Vec3 to, float yaw, Wrist wrist, float size, int ticks, boolean homing, @Nullable Runnable done) {
        Quaternionf held = turnOf(yaw, wrist), lying = turned(yaw, FLAT);
        Display.ItemDisplay ring = ringDisplay(level, from, homing ? lying : held, size);
        if (ring == null) {
            if (done != null) done.run();
            return;
        }
        Vec3 bend = (homing ? to : from).add(handWay(yaw, wrist.fore()).scale(from.distanceTo(to) * THROW_OUT));
        track(ring, flightPoses(s -> curve(from, bend, to, s), ticks, homing, homing ? lying : held, homing ? held : lying, size));
        Flight flight = new Flight();
        flight.level = level;
        flight.ring = ring;
        flight.from = from;
        flight.to = to;
        flight.bend = bend;
        flight.homing = homing;
        flight.ticks = ticks;
        flight.done = done;
        flights.add(flight);
        SoundEvent sound = homing ? SoundEvents.TRIDENT_RETURN : SoundEvents.TRIDENT_THROW.value();
        level.playSound(null, from.x, from.y, from.z, sound, SoundSource.NEUTRAL, 1f, 1.3f);
    }

    private static boolean flying(Flight flight) {
        flight.age++;
        int age = flight.age;
        if (age >= flight.ticks || flight.ring.isRemoved()) {
            remove(flight.ring);
            if (flight.homing) flight.level.sendParticles(dust(0xFFE145, 1.1f), flight.to.x, flight.to.y, flight.to.z, 10, 0.12, 0.12, 0.12, 0);
            if (flight.done != null) flight.done.run();
            return true;
        }
        double now = along((double) age / flight.ticks, flight.homing), halfTickOn = along((age + 0.5) / flight.ticks, flight.homing);
        trail(flight.level, s -> curve(flight.from, flight.bend, flight.to, s), now, halfTickOn);
        return false;
    }

    static void resize(@Nullable Display display, float from, float to, int ticks, boolean opening, Quaternionfc turn) {
        if (display == null) return;
        float[] poses = new float[ticks * POSE];
        for (int i = 1; i <= ticks; i++) {
            float t = i / (float) ticks, u = t - 1;
            float eased = opening ? 1 + (SPRING + 1) * u * u * u + SPRING * u * u : (SPRING + 1) * t * t * t - SPRING * t * t;
            pose(poses, i - 1, Vec3.ZERO, turn, from + (to - from) * eased);
        }
        track(display, poses);
        Resize resize = new Resize();
        resize.display = display;
        resize.turn = turn;
        resize.to = to;
        resize.ticks = ticks;
        resizes.add(resize);
    }

    private static boolean resizing(Resize resize) {
        resize.age++;
        if (resize.display.isRemoved()) return true;
        if (resize.age < resize.ticks) return false;
        HoopaFeed.pose(resize.display, pose(resize.turn, resize.to), 1);
        return true;
    }

    private static void goHome(Run run) {
        Vec3 centre = run.centre;
        remove(run.portal);
        run.portal = null;
        run.backAt = run.age;
        if (run.hoopa == null) {
            run.level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, new ItemStack(ModItems.HOOPA_PORTAL_CLOSED)),
                    centre.x, centre.y, centre.z, 30, 0.3, 0.3, 0.3, 0.12);
            run.level.sendParticles(dust(0xF3FF00, 1.2f), centre.x, centre.y, centre.z, 12, 0.35, 0.35, 0.35, 0);
            run.level.playSound(null, centre.x, centre.y, centre.z, SoundEvents.ITEM_BREAK, SoundSource.NEUTRAL, 0.8f, 1.2f);
            run.home = run.age;
            return;
        }
        run.backFrom = centre;
        float yaw = homeYaw(run);
        run.backTo = hand(run, run.hoopa.position(), yaw, run.thrower.ringTo);
        run.backTicks = run.land > run.age ? run.land - run.age : backTicks(run, run.backTo);
        Quaternionf lying = portalTurn(run), held;
        if (run.on != null) {
            held = turnOf(yaw, run.on);
            run.bend = run.backTo.add(handWay(yaw, run.on.fore()).scale(centre.distanceTo(run.backTo) * THROW_OUT));
        } else {
            held = turned(yaw, HoopaFeed.RING_TURN);
            run.bend = bend(run, run.backTo, centre);
        }
        run.thrown = ringDisplay(run.level, centre, lying, run.ringSize);
        track(run.thrown, flightPoses(s -> curve(run.backFrom, run.bend, run.backTo, s), run.backTicks, true, lying, held, run.ringSize));
        run.level.playSound(null, centre.x, centre.y, centre.z, SoundEvents.TRIDENT_RETURN, SoundSource.NEUTRAL, 1f, 1.4f);
        if (run.thrower.grab != null && run.thrower.catchAt >= run.backTicks) HoopaFeed.send(run.hoopa, run.thrower.grab, run.hoopaYaw);
    }

    private static float homeYaw(Run run) {
        return run.thrower.hold != null ? run.hoopaYaw : run.hoopa.yBodyRot;
    }

    private static void flyHome(Run run) {
        int age = run.age - run.backAt, flight = run.backTicks;
        if (run.hoopa == null || run.thrown == null || run.thrown.isRemoved()) {
            remove(run.thrown);
            run.thrown = null;
            run.home = run.age;
            return;
        }
        Thrower thrower = run.thrower;
        if (thrower.grab != null && thrower.catchAt < flight && age == flight - thrower.catchAt) HoopaFeed.send(run.hoopa, thrower.grab, run.hoopaYaw);
        Vec3 to = run.backTo;
        if (age >= flight) {
            remove(run.thrown);
            run.thrown = null;
            run.home = run.age;
            run.level.sendParticles(dust(0xFFE145, 1.1f), to.x, to.y, to.z, 10, 0.12, 0.12, 0.12, 0);
            run.level.sendParticles(ParticleTypes.END_ROD, to.x, to.y, to.z, 4, 0.08, 0.08, 0.08, 0.02);
            run.level.playSound(null, to.x, to.y, to.z, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.NEUTRAL, 0.9f, 1.6f);
            return;
        }
        trail(run.level, s -> curve(run.backFrom, run.bend, to, s), along((double) age / flight, true), along((age + 0.5) / flight, true));
    }

    private static void openRing(Run run) {
        Display.ItemDisplay portal = EntityType.ITEM_DISPLAY.create(run.level);
        if (portal == null) return;
        portal.setPos(run.centre.x, run.centre.y, run.centre.z);
        portal.setYRot(run.facing);
        ((ItemDisplayAccessor) portal).hyperspace_wormholes$setItem(new ItemStack(ModItems.HOOPA_PORTAL_CLOSED));
        ((DisplayAccessor) portal).hyperspace_wormholes$setBrightness(new Brightness(15, 15));
        ((DisplayAccessor) portal).hyperspace_wormholes$setViewRange(4f);
        ((DisplayAccessor) portal).hyperspace_wormholes$setTransformation(pose(run.above ? FLAT : UPRIGHT, run.hoop));
        add(run.level, portal);
        run.portal = portal;
        Vec3 centre = run.centre;
        run.level.sendParticles(ParticleTypes.END_ROD, centre.x, centre.y, centre.z, 14, 0.25, 0.25, 0.25, 0.1);
        run.level.sendParticles(dust(0xF3FF00, 1.2f), centre.x, centre.y, centre.z, 12, 0.3, 0.3, 0.3, 0);
        run.level.playSound(null, centre.x, centre.y, centre.z, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.NEUTRAL, 1f, 1.4f);
        run.level.playSound(null, centre.x, centre.y, centre.z, SoundEvents.BEACON_ACTIVATE, SoundSource.NEUTRAL, 0.7f, 1.8f);
    }

    private static void fill(Run run) {
        item(run.portal, ModItems.HOOPA_PORTAL);
        Vec3 centre = run.centre;
        double r = run.scale * INSIDE / 2;
        run.level.sendParticles(ParticleTypes.END_ROD, centre.x, centre.y, centre.z, 24, r * 0.5, r * 0.5, r * 0.5, 0.06);
        run.level.sendParticles(ParticleTypes.REVERSE_PORTAL, centre.x, centre.y, centre.z, 40, r * 0.4, r * 0.4, r * 0.4, 0.2);
        run.level.playSound(null, centre.x, centre.y, centre.z, SoundEvents.BEACON_POWER_SELECT, SoundSource.NEUTRAL, 1f, 1.2f);
    }

    private static void rimSparkle(Run run, int count) {
        if (run.portal == null) return;
        Vec3 side = run.above ? new Vec3(1, 0, 0) : new Vec3(-run.normal.z, 0, run.normal.x);
        Vec3 up = run.above ? new Vec3(0, 0, 1) : new Vec3(0, 1, 0);
        double r = run.scale * RIM;
        for (int i = 0; i < count; i++) {
            double along = (run.level.getRandom().nextDouble() * 2 - 1) * r;
            boolean flat = run.level.getRandom().nextBoolean();
            double sign = run.level.getRandom().nextBoolean() ? r : -r;
            Vec3 at = run.centre.add(side.scale(flat ? along : sign)).add(up.scale(flat ? sign : along)).add(run.normal.scale(0.1));
            run.level.sendParticles(i % 2 == 0 ? ParticleTypes.WAX_ON : ParticleTypes.END_ROD, at.x, at.y, at.z, 1, 0.02, 0.02, 0.02, 0.01);
        }
    }

    private static void bringOut(Run run) {
        PokemonEntity summoned = run.summoned;
        summoned.moveTo(run.in.x, run.in.y, run.in.z, run.facing, 0f);
        run.noGravity = summoned.isNoGravity();
        summoned.setNoGravity(true);
        summoned.setNoAi(true);
        if (run.flier) summoned.setFlying(true);
        run.level.addFreshEntity(summoned);
        clip(run, true);
        run.level.playSound(null, run.centre.x, run.centre.y, run.centre.z, SoundEvents.PORTAL_TRAVEL, SoundSource.NEUTRAL, 0.25f, 1.8f);
    }

    private static void carry(Run run, float t) {
        Vec3 at;
        if (run.flier || run.above) {
            float eased = t * t * (3 - 2 * t);
            at = run.in.lerp(run.out, eased);
        } else {
            float eased = 1 - (1 - t) * (1 - t);
            at = run.in.lerp(run.out, eased).add(0, Math.sin(Math.PI * eased) * LEAP * run.scale * INSIDE, 0);
        }
        place(run, at);
    }

    private static void hover(Run run) {
        int t = run.age - run.done;
        double drift = HOVER_DRIFT * (1 - Math.exp(-t / 25.0));
        place(run, run.hovered.add(run.normal.scale(drift)).add(0, Math.sin(t / 9.0) * BOB, 0));
    }

    private static void startLanding(Run run) {
        PokemonEntity summoned = run.summoned;
        if (summoned == null || summoned.isRemoved()) return;
        run.landAt = run.age;
        run.landFrom = summoned.position();
        Vec3 ground = null;
        for (int down = 0; ground == null && down <= 24; down += 4) ground = ground(run.level, run.landFrom.add(0, -down, 0));
        run.landTo = ground != null ? ground : new Vec3(run.landFrom.x, run.landFrom.y - 2, run.landFrom.z);
    }

    private static void land(Run run, float t) {
        PokemonEntity summoned = run.summoned;
        if (summoned == null || summoned.isRemoved()) return;
        if (t >= 1) {
            place(run, run.landTo);
            summoned.setFlying(false);
            release(run);
            return;
        }
        float eased = t * t * (3 - 2 * t);
        place(run, run.landFrom.lerp(run.landTo, eased));
    }

    private static void place(Run run, Vec3 at) {
        PokemonEntity summoned = run.summoned;
        if (summoned == null || summoned.isRemoved()) return;
        summoned.setPos(at);
        summoned.setDeltaMovement(Vec3.ZERO);
        summoned.setYRot(run.facing);
        summoned.setYBodyRot(run.facing);
        summoned.setYHeadRot(run.facing);
        summoned.fallDistance = 0;
    }

    private static void release(Run run) {
        PokemonEntity summoned = run.summoned;
        run.released = true;
        if (summoned == null || summoned.isRemoved()) return;
        summoned.setNoGravity(run.noGravity);
        summoned.setNoAi(false);
    }

    private static void clip(Run run, boolean on) {
        if (run.clipped == on || run.summoned == null) return;
        run.clipped = on;
        sendClip(run.level, run.summoned, run.centre, run.normal, on);
    }

    static void sendClip(ServerLevel level, Entity entity, Vec3 point, Vec3 normal, boolean on) {
        Clip clip = new Clip(entity.getId(), point.x, point.y, point.z, (float) normal.x, (float) normal.y, (float) normal.z, on);
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(point) < 160 * 160) ServerPlayNetworking.send(player, clip);
        }
    }

    private static void item(Display.ItemDisplay display, Item item) {
        if (display != null) ((ItemDisplayAccessor) display).hyperspace_wormholes$setItem(new ItemStack(item));
    }

    static Transformation flat(float scale) {
        return pose(FLAT, scale);
    }

    private static void add(ServerLevel level, Display display) {
        display.addTag(TAG);
        ours.add(display.getUUID());
        level.addFreshEntity(display);
    }

    private static void remove(Display display) {
        if (display == null) return;
        ours.remove(display.getUUID());
        display.discard();
    }

    private static void finish(Run run) {
        remove(run.thrown);
        remove(run.portal);
        clip(run, false);
        PokemonEntity summoned = run.summoned;
        if (summoned != null && !summoned.isRemoved() && run.age >= run.emerge && !run.released) {
            if (run.flier) summoned.setFlying(false);
            release(run);
        }
        if (run.hoopa == null || run.hoopa.isRemoved() || run.keep) return;
        if (run.age < run.thrower.clipEnd || run.thrower.hold != null && run.home < 0) HoopaFeed.send(run.hoopa, "", run.hoopaYaw);
    }
}
