package dev.hyperspacewormholes.hyperspace;

import com.cobblemon.mod.common.Cobblemon;
import com.cobblemon.mod.common.CobblemonEntities;
import com.cobblemon.mod.common.api.drop.DropTable;
import com.cobblemon.mod.common.api.pokemon.PokemonProperties;
import com.cobblemon.mod.common.battles.BattleRegistry;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.net.messages.client.battle.BattleMusicPacket;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.cobblemon.mod.common.util.PlayerExtensionsKt;
import dev.hyperspacewormholes.hyperspace.mixin.DisplayAccessor;
import dev.hyperspacewormholes.hyperspace.mixin.ItemDisplayAccessor;
import dev.hyperspacewormholes.wormholes.GameplayConfig;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.boss.Boss;
import dev.hyperspacewormholes.wormholes.boss.BossConfig;
import dev.hyperspacewormholes.wormholes.boss.BossDef;
import dev.hyperspacewormholes.wormholes.boss.BossDefs;
import dev.hyperspacewormholes.wormholes.boss.Bosses;
import dev.hyperspacewormholes.wormholes.boss.LegendWave;
import dev.hyperspacewormholes.wormholes.modes.HwModes;
import dev.hyperspacewormholes.wormholes.network.BossTransitionPayload;
import dev.hyperspacewormholes.wormholes.ride.NecrozmaFight;
import dev.hyperspacewormholes.wormholes.ride.UltraWarpRules;
import dev.hyperspacewormholes.wormholes.ride.WormholeDestinations;
import io.netty.buffer.ByteBuf;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Brightness;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Runs the Hoopa Unbound boss event, from the glitching clock to the Prison Bottles. */
public final class HoopaEvent {
    private static final ResourceLocation DEF = Wormholes.id("hoopa_unbound");
    private static final ResourceLocation BOTTLE = ResourceLocation.fromNamespaceAndPath("mega_showdown", "prison_bottle");
    private static final String TAG = "hyperspace_wormholes_hoopa_event";
    private static final String CLIPS = "hoopa_unbound_hyperspace/";

    private static final int NORMAL = 200, GLITCH = 60, BLANK = 60, ARRIVE = NORMAL + GLITCH + BLANK;
    private static final int RING_AT = 12, GROW = 30, DESCEND_AT = RING_AT + GROW + 12, REVEAL = 4;
    private static final int DESCEND = 80, ASCEND = 58, ASCEND_HIDE = 54, ASCEND_CUT = 21, CATCH = 20, HOLD_EARLY = 3;
    private static final double RING_UP = 160, RING_INSIDE = 96, RING_INNER_UNITS = 36.4 / 16;
    private static final int RING_CLOSE = 8, RING_HOME = 12, RING_CAUGHT = 70, RING_LEAVES = RING_CAUGHT - RING_HOME - RING_CLOSE,
            RING_TOSS = 9, RING_THROW = 9, RING_OPEN = 9;
    private static final HoopaSummon.Wrist TOSSED = new HoopaSummon.Wrist(new double[]{-45.99, 43.85, 12.40},
            new double[]{-0.555, 0.790, 0.262}, new float[]{-0.5443f, -0.2700f, 0.1202f, 0.7851f});
    private static final HoopaSummon.Wrist CAUGHT = new HoopaSummon.Wrist(new double[]{-44.67, 36.53, 19.12},
            new double[]{-0.559, 0.532, 0.636}, new float[]{-0.3438f, -0.2524f, 0.1597f, 0.8903f});
    private static final float THROWN_RING_PX = 8;
    private static final double UNSEEN_UP = 100;
    private static final int UNSEEN_AGAIN = 400;
    private static final double LEGEND_FRONT = 7, RING_GAP = 2, MOVE_BACK = 6, MOVE_UP = 4, HOOPA_BACK = 14;
    private static final int MOVE_TICKS = 36;
    private static final double TRAINER_OUT = 21, POKEMON_OUT = 15, POKEMON_SPREAD = 1.25;
    private static final double[][] SEATS = {{0}, {-3, 3}, {-5.4, 0, 5.4}, {-7.5, -2.5, 2.5, 7.5}};
    private static final float FACE_STEP = 12;
    private static final int JOIN_EVERY = 40, FAIL_TICKS = 200, WAIT_TICKS = 20 * 120, CATCH_LIMIT = 20 * 180, SPARKLE_EVERY = 4;
    private static final float FOE_STEP = 12;
    private static final double PULL_START = 0.02, PULL_RAMP = 0.005, PULL_FASTEST = 0.8, PULL_AIM = 1.2, PULL_LIFT = 0.25;
    private static final double SHAKE_RAMP = 0.06, SHAKE_MOST = 0.6;
    private static final int BOTTLE_AT = 20, FORM_AT = 40, SETTLE_LIMIT = 100;
    private static final UUID NOBODY = new UUID(0, 0);
    private static final String MSD_EFFECT = "com.github.yajatkaul.mega_showdown.api.codec.Effect", BOTTLE_EFFECT = "mega_showdown:prison_bottle";
    private static final int FLASH = 8, CLOSE = 12, OPEN = 12;
    private static final int CATCH_POP = 4;

    private record Call(String summon, String hold, String grab, int length, int[] at, HoopaSummon.Wrist[] off, HoopaSummon.Wrist[] on,
                        String[] legends) {
    }

    private static final Call[] CALLS = {
            new Call("summon2", "hold2", "catch2", 80, new int[]{44, 52},
                    new HoopaSummon.Wrist[]{new HoopaSummon.Wrist(new double[]{-21.20, 75.43, 45.22}, new double[]{0.093, -0.006, 0.996},
                                    new float[]{0.0039f, 0.0464f, 0.0175f, 0.9988f}),
                            new HoopaSummon.Wrist(new double[]{21.01, 74.33, 46.40}, new double[]{-0.094, -0.034, 0.995},
                                    new float[]{0.0178f, -0.0466f, -0.0162f, 0.9986f})},
                    new HoopaSummon.Wrist[]{new HoopaSummon.Wrist(new double[]{-31.80, 83.07, 24.46}, new double[]{-0.290, 0.439, 0.851},
                                    new float[]{-0.2221f, -0.1591f, -0.0368f, 0.9612f}),
                            new HoopaSummon.Wrist(new double[]{31.80, 83.07, 24.46}, new double[]{0.290, 0.439, 0.851},
                                    new float[]{-0.2221f, 0.1591f, 0.0368f, 0.9612f})},
                    new String[]{"volcanion level=60", "zygarde level=60"}),
            new Call("summon3", "hold3", "catch3", 90, new int[]{44, 52, 60},
                    new HoopaSummon.Wrist[]{new HoopaSummon.Wrist(new double[]{-41.35, 50.09, 36.19}, new double[]{-0.084, -0.049, 0.995},
                                    new float[]{0.0245f, -0.0424f, 0.0050f, 0.9988f}),
                            new HoopaSummon.Wrist(new double[]{11.90, 80.04, 59.60}, new double[]{-0.052, 0.032, 0.998},
                                    new float[]{-0.0156f, -0.0261f, -0.0095f, 0.9995f}),
                            new HoopaSummon.Wrist(new double[]{41.18, 48.54, 37.18}, new double[]{0.083, -0.103, 0.991},
                                    new float[]{0.0519f, 0.0416f, 0.0000f, 0.9978f})},
                    new HoopaSummon.Wrist[]{new HoopaSummon.Wrist(new double[]{-44.29, 57.50, 24.29}, new double[]{-0.403, 0.300, 0.864},
                                    new float[]{-0.1482f, -0.2141f, -0.0329f, 0.9650f}),
                            new HoopaSummon.Wrist(new double[]{31.80, 83.07, 24.46}, new double[]{0.290, 0.439, 0.851},
                                    new float[]{-0.2221f, 0.1591f, 0.0368f, 0.9612f}),
                            new HoopaSummon.Wrist(new double[]{44.29, 57.50, 24.29}, new double[]{0.403, 0.300, 0.864},
                                    new float[]{-0.1482f, 0.2141f, 0.0329f, 0.9650f})},
                    new String[]{"dialga level=80", "giratina orb_forme=origin level=80", "palkia level=80"})};

    private enum Stage { ARRIVE, DESCEND, WAITING, FIGHT, CALL, WAVE, CATCH, OPEN }

    public record Glitch(int ticks) implements CustomPacketPayload {
        public static final Type<Glitch> TYPE = new Type<>(Hyperspace.id("hoopa_glitch"));
        public static final StreamCodec<ByteBuf, Glitch> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Glitch::ticks, Glitch::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    private static final class Event {
        final int island;
        final ServerLevel level;
        final UUID trigger;
        final Vec3 ground, toward;
        final float yaw;
        Stage stage = Stage.ARRIVE;
        int ticks = -1;
        @Nullable PokemonEntity hoopa;
        @Nullable Display.ItemDisplay ring;
        Vec3 ringAt;
        boolean returning, boostDue, hidden, beaten, unseen, spliced;
        float landYaw;
        long joinAt = -1, callAt = -1, holdAt = -1, landAt = -1, catchAt = -1, ascendAt = -1;
        Vec3 away;
        int wave = -1, failing;
        @Nullable Call call;
        final List<PokemonEntity> legends = new ArrayList<>();
        final List<HoopaSummon.Summoning> summons = new ArrayList<>();
        @Nullable LegendWave fight;
        final Map<UUID, ItemEntity> bottles = new LinkedHashMap<>();
        final Map<PokemonEntity, UUID> prizes = new LinkedHashMap<>();
        int settled = -1;
        final List<UUID> ready = new ArrayList<>(), seated = new ArrayList<>();
        final Set<UUID> entered = new HashSet<>();

        Event(ServerLevel level, int island, UUID trigger) {
            this.level = level;
            this.island = island;
            this.trigger = trigger;
            entered.add(trigger);
            BlockPos middle = Zones.middle(island);
            Vec3 centre = new Vec3(middle.getX() + 0.5, middle.getY(), middle.getZ() + 0.5);
            Zones.Zone zone = Zones.get(island);
            this.toward = new Vec3(zone.ax, centre.y, zone.az);
            this.ground = centre.subtract(toward.subtract(centre).normalize().scale(HOOPA_BACK));
            this.yaw = HoopaFeed.yawTo(ground, toward);
            this.ringAt = ground;
        }

        long now() {
            return level.getGameTime();
        }
    }

    private record Delayed(ServerLevel level, long at, Runnable run) {
    }

    private static final Map<Integer, Event> events = new HashMap<>();
    private static final List<Delayed> delayed = new ArrayList<>();
    private static final Set<UUID> ours = new HashSet<>();
    private static double summonInside, summonHeight;

    private HoopaEvent() {
    }

    public static void register() {
        PayloadTypeRegistry.playS2C().register(Glitch.TYPE, Glitch.CODEC);
        ServerTickEvents.END_SERVER_TICK.register(server -> delayed.removeIf(task -> {
            if (task.level.getGameTime() < task.at) return false;
            task.run.run();
            return true;
        }));
        ServerTickEvents.END_SERVER_TICK.register(HoopaEvent::tick);
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (entity.getTags().contains(TAG) && !ours.contains(entity.getUUID())) entity.discard();
        });
        UseEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (world.isClientSide() || !(player instanceof ServerPlayer clicker)) return InteractionResult.PASS;
            for (Event event : events.values()) {
                if (event.hoopa != entity) continue;
                if (hand == InteractionHand.MAIN_HAND && event.stage == Stage.WAITING) ready(event, clicker);
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.PASS;
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            for (Event event : new ArrayList<>(events.values())) clear(event);
            events.clear();
            delayed.clear();
        });
    }

    public static void enter(ServerPlayer player, int island) {
        Event already = events.get(island);
        if (already != null && (already.stage != Stage.ARRIVE || already.ticks >= NORMAL)) {
            ServerPlayNetworking.send(player, new Glitch(1));
        }
        if (already != null) {
            already.entered.add(player.getUUID());
            return;
        }
        events.put(island, new Event(player.serverLevel(), island, player.getUUID()));
        Hyperspace.LOGGER.debug("[hoopa] {} started the Hoopa Unbound event on island {}", player.getName().getString(), island);
    }

    static boolean splice(ServerPlayer player) {
        WorldData.Trip trip = WorldData.get(player.level().getServer()).trips.get(player.getUUID());
        Event event = trip == null ? null : events.get(trip.island);
        if (event == null || event.spliced || event.stage == Stage.CATCH || event.stage == Stage.OPEN) return false;
        event.spliced = true;
        Hyperspace.LOGGER.debug("[hoopa] island {}: {} spliced out", event.island, player.getName().getString());
        open(event);
        return true;
    }

    private static void pull(Event event) {
        Zones.Zone zone = Zones.get(event.island);
        Vec3 mouth = new Vec3(zone.rx, zone.ry + PULL_AIM, zone.rz);
        float seconds = event.ticks / 20f;
        double pull = Math.min(PULL_FASTEST, PULL_START + PULL_RAMP * seconds * seconds);
        double shake = Math.min(SHAKE_MOST, SHAKE_RAMP * seconds);
        for (ServerPlayer player : present(event)) {
            Vec3 way = mouth.subtract(player.position());
            if (way.lengthSqr() < 0.01) continue;
            var random = player.getRandom();
            Vec3 speed = way.normalize().scale(pull)
                    .add((random.nextDouble() - 0.5) * shake, (random.nextDouble() - 0.5) * shake, (random.nextDouble() - 0.5) * shake);
            player.setDeltaMovement(player.horizontalCollision ? speed.add(0, PULL_LIFT, 0) : speed);
            player.hurtMarked = true;
            player.resetFallDistance();
            UltraWarpRules.notFloating(player);
            event.level.sendParticles(ParticleTypes.REVERSE_PORTAL, player.getX(), player.getY() + 1, player.getZ(),
                    2 + (int) seconds, 0.4, 0.6, 0.4, 0.05);
        }
        if (event.ticks % 20 == 0) {
            float volume = Math.min(2f, 0.5f + seconds * 0.1f), pitch = Math.min(1.6f, 0.6f + seconds * 0.06f);
            event.level.playSound(null, mouth.x, mouth.y, mouth.z, SoundEvents.PORTAL_TRIGGER, SoundSource.AMBIENT, volume, pitch);
        }
    }

    public static boolean locked(int island) {
        Event event = events.get(island);
        return event != null && event.stage != Stage.OPEN;
    }

    public static boolean held(int island) {
        return events.containsKey(island);
    }

    public static boolean counting(int island) {
        Event event = events.get(island);
        return event != null && event.stage == Stage.ARRIVE && event.ticks < NORMAL;
    }

    public static @Nullable Component clock(int island, String time) {
        Event event = events.get(island);
        if (event == null || event.stage != Stage.ARRIVE || event.ticks >= NORMAL + GLITCH) return null;
        return scrambled(time, Math.max(0, (event.ticks - NORMAL) * time.length() / GLITCH));
    }

    public static MutableComponent scrambled(String text, int chars) {
        return Component.empty().append(Component.literal(text.substring(0, chars)).withStyle(ChatFormatting.OBFUSCATED))
                .append(Component.literal(text.substring(chars)));
    }

    public static boolean inEvent(ServerPlayer player) {
        WorldData.Trip trip = WorldData.get(player.server).trips.get(player.getUUID());
        return trip != null && events.containsKey(trip.island);
    }

    static boolean ours(Entity entity) {
        return entity.getTags().contains(TAG) || entity.getTags().contains(Boss.TAG) || ours.contains(entity.getUUID());
    }

    public static void ended(int island) {
        Event event = events.remove(island);
        if (event != null) clear(event);
    }

    private static void tick(MinecraftServer server) {
        for (Iterator<Event> it = events.values().iterator(); it.hasNext(); ) {
            Event event = it.next();
            try {
                step(event);
            } catch (RuntimeException ex) {
                Hyperspace.LOGGER.error("[hoopa] the event on island {} failed", event.island, ex);
                clear(event);
                it.remove();
            }
        }
    }

    private static void enter(Event event, Stage stage) {
        event.stage = stage;
        event.ticks = 0;
        Hyperspace.LOGGER.debug("[hoopa] island {}: {}", event.island, stage);
    }

    private static void step(Event event) {
        event.ticks++;
        bottles(event);
        if (event.hoopa != null && event.hoopa.isRemoved() && event.stage.ordinal() < Stage.OPEN.ordinal()) {
            fail(event, "Hoopa Unbound is gone.");
            return;
        }
        if (event.hoopa != null && event.unseen && event.ticks % UNSEEN_AGAIN == 0) hide(event);
        switch (event.stage) {
            case ARRIVE -> arrive(event);
            case DESCEND -> {
                face(event.hoopa, event.landYaw);
                if (event.ticks == REVEAL) event.hoopa.setInvisible(false);
                if (event.ticks == RING_LEAVES) closeRing(event);
                if (event.ticks == DESCEND) landed(event);
            }
            case WAITING -> waiting(event);
            case FIGHT -> fight(event);
            case CALL, WAVE -> wave(event);
            case CATCH -> catching(event);
            case OPEN -> {
                if (event.spliced) pull(event);
            }
        }
    }

    private static void arrive(Event event) {
        if (event.ticks == NORMAL) {
            for (ServerPlayer player : present(event)) ServerPlayNetworking.send(player, new Glitch(GLITCH));
        }
        if (event.ticks == NORMAL + GLITCH) {
            for (ServerPlayer player : present(event)) player.displayClientMessage(Component.empty(), true);
        }
        int sinceArrival = event.ticks - ARRIVE;
        if (sinceArrival == 0) {
            for (ServerPlayer player : present(event)) {
                double x = player.getX(), y = player.getY(), z = player.getZ();
                player.level().playSound(null, x, y, z, SoundEvents.PORTAL_TRIGGER, SoundSource.HOSTILE, 0.8f, 0.5f);
                player.level().playSound(null, x, y, z, SoundEvents.BEACON_DEACTIVATE, SoundSource.HOSTILE, 1f, 0.6f);
            }
            if (!spawnHoopa(event)) {
                fail(event, null);
                return;
            }
        }
        if (sinceArrival == RING_AT) openRing(event);
        if (sinceArrival == RING_AT + 1) HoopaSummon.resize(event.ring, wristScale(event), ringScale(event), GROW, true, HoopaSummon.FLAT);
        if (sinceArrival == RING_AT + GROW) {
            item(event.ring, ModItems.HOOPA_PORTAL);
            Vec3 centre = event.ringAt;
            event.level.sendParticles(ParticleTypes.REVERSE_PORTAL, centre.x, centre.y, centre.z, 120, 4, 0.5, 4, 0.3);
            event.level.playSound(null, centre.x, centre.y, centre.z, SoundEvents.BEACON_POWER_SELECT, SoundSource.HOSTILE, 3f, 0.8f);
        }
        if (sinceArrival == DESCEND_AT) descend(event);
        if (sinceArrival == DESCEND_AT + 1) enter(event, Stage.DESCEND);
    }

    private static boolean spawnHoopa(Event event) {
        BossDef def = def();
        double perTrainer = def.hpPerTrainer > 0 ? def.hpPerTrainer : BossConfig.get().hpPerTrainer;
        float scale = def.scale > 0 ? def.scale : 1f;
        PokemonEntity hoopa = Bosses.spawn(event.level, def, null, event.ground, event.yaw, perTrainer, scale, new Rules(event));
        if (hoopa == null) return false;
        hoopa.addTag(WormholeDestinations.STAYS_PUT);
        hoopa.addTag(TAG);
        ours.add(hoopa.getUUID());
        event.hoopa = hoopa;
        event.ringAt = event.ground.add(0, RING_UP * HoopaSummon.hoopaScale(hoopa), 0);
        hide(event);
        Boss boss = Bosses.of(hoopa);
        MinecraftServer server = event.level.getServer();
        ServerPlayer trigger = server.getPlayerList().getPlayer(event.trigger);
        boolean beatenBefore = trigger != null && trigger.getAttachedOrElse(Wormholes.HOOPA_BEATEN, false);
        boolean hard = server.getGameRules().getBoolean(Wormholes.ENABLE_HARD_BOSS_MODE) || beatenBefore;
        if (boss != null && hard) Bosses.harden(boss);
        return true;
    }

    private static void hide(Event event) {
        event.unseen = true;
        HoopaSummon.sendClip(event.level, event.hoopa, event.ringAt.add(0, UNSEEN_UP, 0), new Vec3(0, 1, 0), true);
    }

    private static float ringScale(Event event) {
        return (float) (RING_INSIDE * HoopaSummon.hoopaScale(event.hoopa) / RING_INNER_UNITS);
    }

    private static void openRing(Event event) {
        Display.ItemDisplay ring = EntityType.ITEM_DISPLAY.create(event.level);
        if (ring == null) return;
        ring.setPos(event.ringAt.x, event.ringAt.y, event.ringAt.z);
        ring.setYRot(event.yaw);
        ((ItemDisplayAccessor) ring).hyperspace_wormholes$setItem(new ItemStack(ModItems.HOOPA_PORTAL_CLOSED));
        ((DisplayAccessor) ring).hyperspace_wormholes$setBrightness(new Brightness(15, 15));
        ((DisplayAccessor) ring).hyperspace_wormholes$setViewRange(8f);
        ((DisplayAccessor) ring).hyperspace_wormholes$setTransformation(HoopaSummon.flat(wristScale(event)));
        add(event.level, ring);
        event.ring = ring;
        Vec3 centre = event.ringAt;
        event.level.sendParticles(ParticleTypes.END_ROD, centre.x, centre.y, centre.z, 40, 1.5, 0.3, 1.5, 0.15);
        event.level.sendParticles(HoopaSummon.dust(0xF3FF00, 2f), centre.x, centre.y, centre.z, 40, 2, 0.3, 2, 0);
        event.level.playSound(null, centre.x, centre.y, centre.z, SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 3f, 0.7f);
        event.level.playSound(null, centre.x, centre.y, centre.z, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.HOSTILE, 3f, 0.6f);
    }

    private static void closeRing(Event event) {
        Display.ItemDisplay ring = event.ring;
        if (ring == null) return;
        HoopaSummon.sendClip(event.level, event.hoopa, event.ringAt, new Vec3(0, -1, 0), false);
        item(ring, ModItems.HOOPA_PORTAL_CLOSED);
        HoopaSummon.resize(ring, ringScale(event), wristScale(event), RING_CLOSE, false, HoopaSummon.FLAT);
        event.ring = null;
        Vec3 wrist = wrist(event, event.ground, CAUGHT);
        float yaw = event.hoopa.getYRot();
        float size = thrownSize(event);
        later(event.level, RING_CLOSE, () -> {
            remove(ring);
            HoopaSummon.fly(event.level, event.ringAt, wrist, yaw, CAUGHT, size, RING_HOME, true, null);
        });
        event.level.playSound(null, event.ringAt.x, event.ringAt.y, event.ringAt.z, SoundEvents.BEACON_DEACTIVATE, SoundSource.HOSTILE, 3f, 0.8f);
    }

    private static void throwRing(Event event) {
        Vec3 wrist = wrist(event, event.hoopa.position(), TOSSED);
        HoopaSummon.fly(event.level, wrist, event.ringAt, event.hoopa.getYRot(), TOSSED, thrownSize(event), RING_THROW, false, () -> {
            if (event.hoopa == null || event.stage == Stage.OPEN) return;
            openRing(event);
            Display.ItemDisplay ring = event.ring;
            HoopaSummon.resize(ring, wristScale(event), ringScale(event), RING_OPEN, true, HoopaSummon.FLAT);
            later(event.level, RING_OPEN, () -> item(ring, ModItems.HOOPA_PORTAL));
        });
    }

    private static float thrownSize(Event event) {
        return (float) (THROWN_RING_PX * HoopaSummon.hoopaScale(event.hoopa));
    }

    private static float wristScale(Event event) {
        return HoopaSummon.hoopFor(thrownSize(event));
    }

    private static Vec3 wrist(Event event, Vec3 standing, HoopaSummon.Wrist wrist) {
        double scale = HoopaSummon.hoopaScale(event.hoopa);
        Vec3 ahead = Vec3.directionFromRotation(0, event.hoopa.getYRot());
        Vec3 left = new Vec3(ahead.z, 0, -ahead.x);
        double[] at = wrist.at();
        return standing.add(left.scale(at[0] * scale)).add(0, at[1] * scale, 0).add(ahead.scale(at[2] * scale));
    }

    private static void item(@Nullable Display.ItemDisplay display, Item item) {
        if (display != null) ((ItemDisplayAccessor) display).hyperspace_wormholes$setItem(new ItemStack(item));
    }

    private static void descend(Event event) {
        PokemonEntity hoopa = event.hoopa;
        ServerPlayer near = event.returning ? null : nearest(event);
        event.landYaw = near != null ? HoopaFeed.yawTo(event.ground, near.position()) : event.yaw;
        hoopa.moveTo(event.ground.x, event.ground.y, event.ground.z, event.landYaw, 0f);
        face(hoopa, event.landYaw);
        event.unseen = false;
        HoopaSummon.sendClip(event.level, hoopa, event.ringAt, new Vec3(0, -1, 0), true);
        HoopaFeed.send(hoopa, CLIPS + "descend", event.landYaw);
        event.level.playSound(null, event.ringAt.x, event.ringAt.y, event.ringAt.z, SoundEvents.PORTAL_TRAVEL, SoundSource.HOSTILE, 0.6f, 1.6f);
        event.hidden = false;
    }

    private static void landed(Event event) {
        PokemonEntity hoopa = event.hoopa;
        HoopaSummon.sendClip(event.level, hoopa, event.ringAt, new Vec3(0, -1, 0), false);
        hoopa.setNoGravity(false);
        event.level.sendParticles(ParticleTypes.END_ROD, hoopa.getX(), hoopa.getY() + 0.5, hoopa.getZ(), 30, 2, 0.3, 2, 0.08);
        event.level.playSound(null, hoopa.getX(), hoopa.getY(), hoopa.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.HOSTILE, 2f, 0.7f);
        event.failing = 0;
        if (event.returning) {
            Boss boss = Bosses.of(hoopa);
            if (boss != null) boss.nextTurns();
            event.returning = false;
            event.boostDue = true;
            enter(event, Stage.FIGHT);
            return;
        }
        hoopa.cry();
        tell(event, Component.literal("Hoopa is waiting for you. Right-click it when you're ready.").withStyle(ChatFormatting.GOLD));
        enter(event, Stage.WAITING);
    }

    private static void transition(Event event, BossTransitionPayload transition, @Nullable ResourceLocation music) {
        for (ServerPlayer player : present(event)) {
            if (music != null) new BattleMusicPacket(music, 1f, 1f, true).sendToPlayer(player);
            ServerPlayNetworking.send(player, transition);
        }
        event.joinAt = event.now() + transition.black();
    }

    private static void waiting(Event event) {
        List<ServerPlayer> here = present(event);
        ServerPlayer near = nearest(event);
        if (near != null) turn(event.hoopa, near.position(), FACE_STEP);
        List<ServerPlayer> able = here.stream().filter(HoopaEvent::canBattle).toList();
        event.ready.removeIf(id -> able.stream().noneMatch(player -> player.getUUID().equals(id)));
        if (able.isEmpty()) {
            if (++event.failing >= WAIT_TICKS) fail(event, "Nobody left can battle.");
            return;
        }
        event.failing = 0;
        if (!event.ready.isEmpty() && able.stream().allMatch(player -> event.ready.contains(player.getUUID()))) {
            event.seated.clear();
            event.seated.addAll(event.ready);
            transition(event, opening(def()), def().music);
            Hyperspace.LOGGER.debug("[hoopa] island {}: opening for {} trainers", event.island, event.seated.size());
            enter(event, Stage.FIGHT);
        }
    }

    static boolean ready(ServerPlayer player) {
        WorldData.Trip trip = WorldData.get(player.server).trips.get(player.getUUID());
        Event event = trip == null ? null : events.get(trip.island);
        if (event == null || event.stage != Stage.WAITING) return false;
        ready(event, player);
        return true;
    }

    private static void ready(Event event, ServerPlayer player) {
        if (player.isSpectator() || !player.isAlive() || BattleRegistry.getBattleByParticipatingPlayer(player) != null) return;
        if (!canBattle(player)) {
            player.sendSystemMessage(Component.translatable("hyperspace_wormholes.boss.no_pokemon").withStyle(ChatFormatting.RED));
            return;
        }
        if (event.ready.contains(player.getUUID())) return;
        event.ready.add(player.getUUID());
        List<ServerPlayer> able = present(event).stream().filter(HoopaEvent::canBattle).toList();
        if (event.ready.size() >= able.size()) return;
        tell(event, Component.translatable("hyperspace_wormholes.boss.ready", player.getName(), event.ready.size(), able.size())
                .withStyle(ChatFormatting.GOLD));
    }

    private static void arena(Event event, Boss boss, Vec3 facing) {
        List<ServerPlayer> here = present(event);
        face(event.hoopa, event.yaw);
        for (ServerPlayer player : here) if (!event.seated.contains(player.getUUID())) event.seated.add(player.getUUID());
        Vec3 ahead = new Vec3(event.toward.x - event.ground.x, 0, event.toward.z - event.ground.z).normalize();
        Vec3 across = new Vec3(-ahead.z, 0, ahead.x);
        double[] seats = SEATS[Math.clamp(event.seated.size(), 1, SEATS.length) - 1];
        for (ServerPlayer player : here) {
            int index = Math.min(event.seated.indexOf(player.getUUID()), seats.length - 1);
            Vec3 trainer = seat(event, ahead, across, TRAINER_OUT, seats[index]);
            player.teleportTo(event.level, trainer.x, trainer.y, trainer.z, Set.of(), HoopaFeed.yawTo(trainer, facing), 0f);
            boss.reserve(player.getUUID(), seat(event, ahead, across, POKEMON_OUT, seats[index] * POKEMON_SPREAD), trainer);
        }
    }

    private static Vec3 seat(Event event, Vec3 ahead, Vec3 across, double out, double side) {
        Vec3 spot = event.ground.add(ahead.scale(out)).add(across.scale(side));
        Vec3 ground = HoopaSummon.ground(event.level, spot.add(0, 6, 0));
        return ground != null ? ground : spot;
    }

    private static BossTransitionPayload opening(BossDef def) {
        int total = (int) Math.round(def.openingSeconds * 20);
        int hold = Math.max(1, total - FLASH - CLOSE - OPEN);
        return new BossTransitionPayload(false, FLASH, CLOSE, hold, OPEN, 0);
    }

    private static void fight(Event event) {
        Boss boss = Bosses.of(event.hoopa);
        if (boss == null) {
            fail(event, null);
            return;
        }
        long now = event.now();
        if (event.joinAt >= 0 && now >= event.joinAt) {
            event.joinAt = -1;
            arena(event, boss, event.ground);
            joinAll(event, boss);
        } else if (event.joinAt < 0 && event.ticks % JOIN_EVERY == 0) {
            joinAll(event, boss);
        }
        if (boss.phase() == Boss.Phase.CATCH) {
            beaten(event, boss);
            return;
        }
        if (event.boostDue && !boss.battles().isEmpty() && boss.battles().stream().allMatch(b -> b.getTurn() >= 1)) {
            event.boostDue = false;
            boss.powerUp(Map.of("second_lowest", 1));
        }
        Entity aim = boss.aimedAt();
        ServerPlayer near = event.joinAt >= 0 ? nearest(event) : null;
        if (near != null) turn(event.hoopa, near.position(), FACE_STEP);
        else turn(event.hoopa, aim != null ? aim.position() : event.toward, 6);
        faceFoes(event, boss);
        if (event.joinAt < 0 && boss.battles().isEmpty() && present(event).stream().noneMatch(HoopaEvent::canBattle)) {
            if (++event.failing >= FAIL_TICKS) fail(event, "Nobody left can battle.");
        } else {
            event.failing = 0;
        }
    }

    private static void faceFoes(Event event, Boss boss) {
        List<PokemonEntity> ours = new ArrayList<>();
        for (Boss.Facing each : boss.facing()) {
            PokemonEntity pokemon = each.pokemon();
            ours.add(pokemon);
            PokemonEntity foe = event.legends.isEmpty() ? event.hoopa : targeted(event.legends, each, pokemon);
            turn(pokemon, foe.position(), FOE_STEP);
            pokemon.getLookControl().setLookAt(foe);
        }
        for (PokemonEntity legend : event.legends) {
            if (ours.isEmpty()) break;
            turn(legend, closest(ours, legend).position(), FOE_STEP);
        }
    }

    private static PokemonEntity targeted(List<PokemonEntity> legends, Boss.Facing each, PokemonEntity from) {
        for (PokemonEntity legend : legends) {
            if (each.target() != null && each.target().getSpecies() == legend.getPokemon().getSpecies()) return legend;
        }
        return closest(legends, from);
    }

    private static PokemonEntity closest(List<PokemonEntity> from, Entity to) {
        PokemonEntity best = from.get(0);
        for (PokemonEntity each : from) if (each.distanceToSqr(to) < best.distanceToSqr(to)) best = each;
        return best;
    }

    private static void joinAll(Event event, Boss boss) {
        for (ServerPlayer player : present(event)) {
            if (boss.fighting(player) || !canBattle(player)) continue;
            boss.join(player, null);
        }
    }

    private static void call(Event event, int wave) {
        event.wave = wave;
        event.call = CALLS[wave];
        enter(event, Stage.CALL);
        event.ticks = -1;
    }

    private static void wave(Event event) {
        Call call = event.call;
        Boss boss = Bosses.of(event.hoopa);
        if (call == null || boss == null) {
            fail(event, null);
            return;
        }
        long now = event.now();
        if (event.stage == Stage.CALL && event.ticks == 0) ringIn(event, call);
        hoopaAway(event, call, now);
        if (event.stage == Stage.CALL) {
            if (event.hidden && !event.summons.isEmpty() && event.summons.stream().allMatch(HoopaSummon.Summoning::out)) {
                event.fight = new LegendWave(boss, event.legends, Math.max(1, boss.battles().size()));
                enter(event, Stage.WAVE);
            }
            return;
        }
        LegendWave fight = event.fight;
        fight.tick();
        faceFoes(event, boss);
        if (fight.cleared()) {
            if (!event.legends.isEmpty() && fight.settled()) {
                fight.finish();
                for (PokemonEntity legend : event.legends) vanish(event, legend);
                event.legends.clear();
            }
            if (event.legends.isEmpty() && event.hidden) comeBack(event);
            return;
        }
        if (event.ticks % JOIN_EVERY == 0) joinAll(event, boss);
        if (boss.battles().isEmpty() && present(event).stream().noneMatch(HoopaEvent::canBattle)) {
            if (++event.failing >= FAIL_TICKS) fail(event, "Nobody left can battle.");
        } else {
            event.failing = 0;
        }
    }

    private static void ringIn(Event event, Call call) {
        PokemonEntity hoopa = event.hoopa;
        face(hoopa, event.yaw);
        HoopaFeed.send(hoopa, CLIPS + call.summon, event.yaw);
        event.holdAt = event.now() + call.length - HOLD_EARLY;
        event.catchAt = -1;
        event.ascendAt = -1;
        event.summons.clear();
        event.legends.clear();
        Vec3 ahead = new Vec3(event.toward.x - event.ground.x, 0, event.toward.z - event.ground.z).normalize();
        Vec3 viewersLeft = new Vec3(-ahead.z, 0, ahead.x);
        event.callAt = event.now();
        event.away = event.ground.subtract(ahead.scale(MOVE_BACK)).add(0, MOVE_UP, 0);
        hoopa.setNoGravity(true);
        int n = call.legends.length;
        for (int i = 0; i < n; i++) {
            PokemonEntity legend;
            try {
                legend = PokemonProperties.Companion.parse(call.legends[i] + " uncatchable").createEntity(event.level, null);
            } catch (RuntimeException ex) {
                Hyperspace.LOGGER.error("[hoopa] couldn't make {}", call.legends[i], ex);
                continue;
            }
            legend.setInvulnerable(true);
            legend.setPersistenceRequired();
            legend.getEntityData().set(PokemonEntity.getUNBATTLEABLE(), true);
            legend.addTag(TAG);
            legend.addTag(WormholeDestinations.STAYS_PUT);
            legend.setDrops(new DropTable());
            ours.add(legend.getUUID());
            double across = ((n - 1) / 2.0 - i) * (HoopaSummon.outsideFor(summonInside(event)) + RING_GAP);
            Vec3 spot = event.ground.add(ahead.scale(LEGEND_FRONT)).add(viewersLeft.scale(across));
            Vec3 ground = HoopaSummon.ground(event.level, spot.add(0, 4, 0));
            if (ground == null) ground = spot;
            event.legends.add(legend);
            event.summons.add(HoopaSummon.ringIn(hoopa, legend, ground, ground.add(ahead), call.at[i], call.off[i], call.on[i], THROWN_RING_PX, event.away,
                    event.ground.y + HoopaSummon.aboveFor(summonHeight), summonInside(event)));
        }
        int land = 0;
        for (HoopaSummon.Summoning summon : event.summons) land = Math.max(land, summon.landing());
        for (HoopaSummon.Summoning summon : event.summons) summon.landAt(land);
        event.landAt = Math.max(event.holdAt + 1, event.callAt + 1 + land);
    }

    private static double summonInside(Event event) {
        if (summonInside > 0) return summonInside;
        for (Call call : CALLS) {
            for (String legend : call.legends) {
                PokemonEntity sized = PokemonProperties.Companion.parse(legend).createEntity(event.level, null);
                summonInside = Math.max(summonInside, HoopaSummon.insideFor(sized));
                summonHeight = Math.max(summonHeight, sized.getBbHeight());
            }
        }
        return summonInside;
    }

    private static void hoopaAway(Event event, Call call, long now) {
        PokemonEntity hoopa = event.hoopa;
        if (!event.hidden) face(hoopa, event.yaw);
        if (!event.hidden && event.ascendAt < 0 && now <= event.callAt + MOVE_TICKS) {
            glide(hoopa, event.ground, event.away, (now - event.callAt) / (float) MOVE_TICKS);
        } else if (!event.hidden && event.ascendAt >= 0) {
            glide(hoopa, event.away, new Vec3(event.ground.x, event.away.y, event.ground.z), (now - event.ascendAt) / (float) MOVE_TICKS);
        }
        if (now == event.holdAt) HoopaFeed.send(hoopa, CLIPS + call.hold, event.yaw);
        if (event.catchAt < 0 && now > event.holdAt && now >= event.landAt - CATCH_POP) {
            event.catchAt = now;
            HoopaFeed.send(hoopa, CLIPS + call.grab, event.yaw);
        }
        if (event.catchAt >= 0 && event.ascendAt < 0 && now >= event.catchAt + CATCH) {
            event.ascendAt = now;
            HoopaFeed.send(hoopa, CLIPS + "ascend", event.yaw);
            event.level.playSound(null, hoopa.getX(), hoopa.getY(), hoopa.getZ(), SoundEvents.PHANTOM_FLAP, SoundSource.HOSTILE, 2f, 0.5f);
        }
        if (event.ascendAt >= 0 && now == event.ascendAt + ASCEND_CUT) HoopaSummon.sendClip(event.level, hoopa, event.ringAt, new Vec3(0, -1, 0), true);
        if (event.ascendAt >= 0 && now == event.ascendAt + RING_TOSS) throwRing(event);
        if (event.ascendAt >= 0 && !event.hidden && now >= event.ascendAt + ASCEND_HIDE) {
            hoopa.setInvisible(true);
            hide(event);
            event.hidden = true;
        }
    }

    private static void glide(PokemonEntity hoopa, Vec3 from, Vec3 to, float t) {
        float eased = Mth.clamp(t, 0f, 1f);
        eased = eased * eased * (3 - 2 * eased);
        hoopa.setPos(from.lerp(to, eased));
        hoopa.setDeltaMovement(Vec3.ZERO);
    }

    private static void comeBack(Event event) {
        event.returning = true;
        descend(event);
        event.fight = null;
        event.summons.clear();
        enter(event, Stage.DESCEND);
    }

    private static void vanish(Event event, PokemonEntity legend) {
        if (legend.isRemoved()) return;
        double h = legend.getBbHeight() / 2;
        event.level.sendParticles(ParticleTypes.REVERSE_PORTAL, legend.getX(), legend.getY() + h, legend.getZ(), 60, 0.6, h, 0.6, 0.2);
        event.level.sendParticles(HoopaSummon.dust(0xF3FF00, 1.4f), legend.getX(), legend.getY() + h, legend.getZ(), 20, 0.6, h, 0.6, 0);
        event.level.playSound(null, legend.getX(), legend.getY(), legend.getZ(), SoundEvents.PORTAL_TRAVEL, SoundSource.HOSTILE, 0.3f, 1.8f);
        ours.remove(legend.getUUID());
        legend.discard();
    }

    private static void beaten(Event event, Boss boss) {
        event.beaten = true;
        List<ServerPlayer> here = present(event);
        for (ServerPlayer player : here) {
            player.setAttached(Wormholes.HOOPA_BEATEN, true);
            HyperspaceAdvancements.hoopa(player);
        }
        for (ServerPlayer player : boss.players()) player.setAttached(Wormholes.HOOPA_BEATEN, true);
        for (ServerPlayer player : boss.players()) HwModes.beatHoopa(player);
        placeBottles(event, here);
        enter(event, Stage.CATCH);
    }

    private static void catching(Event event) {
        PokemonEntity hoopa = event.hoopa;
        if (event.settled < 0) {
            Boss boss = Bosses.of(hoopa);
            if (boss != null && !boss.battles().isEmpty() && event.ticks < SETTLE_LIMIT) return;
            event.settled = event.ticks;
            recall(event);
            if (hoopa != null) Bosses.release(hoopa);
        }
        int since = event.ticks - event.settled;
        if (hoopa != null && since == BOTTLE_AT) bottleEffect(hoopa);
        if (hoopa != null && since == BOTTLE_AT + FORM_AT && GameplayConfig.get().bossCatches) prizes(event, hoopa);
        if (since <= BOTTLE_AT + FORM_AT) return;
        for (Iterator<Map.Entry<PokemonEntity, UUID>> it = event.prizes.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<PokemonEntity, UUID> prize = it.next();
            PokemonEntity copy = prize.getKey();
            ServerPlayer owner = event.level.getServer().getPlayerList().getPlayer(prize.getValue());
            if (!copy.isRemoved() && (owner == null || owner.level() != event.level)) copy.discard();
            if (copy.isRemoved()) {
                NecrozmaFight.forgetPrize(copy);
                it.remove();
            } else {
                turn(copy, owner.position(), FACE_STEP);
            }
        }
        if (event.prizes.isEmpty() || event.ticks >= CATCH_LIMIT) open(event);
    }

    private static void recall(Event event) {
        for (ServerPlayer player : present(event)) {
            for (Pokemon pokemon : PlayerExtensionsKt.party(player)) {
                PokemonEntity out = pokemon.getEntity();
                if (out != null && !out.isRemoved()) out.recallWithAnimation();
            }
        }
    }

    private static void bottleEffect(PokemonEntity hoopa) {
        try {
            Class<?> type = Class.forName(MSD_EFFECT);
            Object found = type.getMethod("getEffect", String.class).invoke(null, BOTTLE_EFFECT);
            if (found == null) throw new IllegalStateException("no effect " + BOTTLE_EFFECT);
            type.getMethod("revertEffects", Pokemon.class, List.class, Optional.class, PokemonEntity.class)
                    .invoke(found, hoopa.getPokemon(), List.of("djinn_state=confined"), Optional.empty(), null);
            Hyperspace.LOGGER.debug("[hoopa] Prison Bottle effect, on its entity {}: {}", hoopa.getPokemon().getEntity() == hoopa,
                    hoopa.getPokemon().getAspects());
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ex) {
            Hyperspace.LOGGER.warn("[hoopa] couldn't play the Prison Bottle effect", ex);
        }
    }

    private static void prizes(Event event, PokemonEntity hoopa) {
        BossDef def = BossDefs.get(DEF);
        String form = def != null && def.defeatedProperties != null ? def.defeatedProperties : "djinn_state=confined";
        String properties = form + " uncatchable=false";
        Vec3 at = HoopaSummon.ground(event.level, hoopa.position().add(0, 4, 0));
        if (at == null) at = hoopa.position();
        for (ServerPlayer player : present(event)) {
            try {
                Pokemon pokemon = hoopa.getPokemon().clone(true, event.level.registryAccess());
                pokemon.getPersistentData().remove(Boss.DATA);
                pokemon.heal();
                PokemonEntity copy = new PokemonEntity(event.level, pokemon, CobblemonEntities.POKEMON);
                copy.moveTo(at.x, at.y, at.z, hoopa.getYRot(), 0f);
                copy.setNoAi(true);
                copy.setInvulnerable(true);
                copy.addTag(TAG);
                copy.addTag(WormholeDestinations.STAYS_PUT);
                copy.getEntityData().set(PokemonEntity.getUNBATTLEABLE(), true);
                PokemonProperties.Companion.parse(properties).apply(copy);
                ours.add(copy.getUUID());
                NecrozmaFight.prize(copy, player.getUUID());
                event.prizes.put(copy, player.getUUID());
                event.level.addFreshEntity(copy);
                Hyperspace.LOGGER.debug("[hoopa] little Hoopa for {}: {}", player.getName().getString(), copy.getUUID());
            } catch (RuntimeException ex) {
                Hyperspace.LOGGER.error("[hoopa] couldn't make the Hoopa of {}", player.getName().getString(), ex);
            }
        }
        hoopa.setInvisible(true);
        hide(event);
        NecrozmaFight.prize(hoopa, NOBODY);
    }

    private static void forgetPrizes(Event event) {
        if (event.hoopa != null) NecrozmaFight.forgetPrize(event.hoopa);
        for (PokemonEntity copy : event.prizes.keySet()) {
            NecrozmaFight.forgetPrize(copy);
            remove(copy);
        }
        event.prizes.clear();
    }

    private static void fail(Event event, @Nullable String why) {
        if (event.stage == Stage.OPEN) return;
        Hyperspace.LOGGER.debug("[hoopa] island {}: the event fails ({})", event.island, why);
        open(event);
    }

    private static void open(Event event) {
        float full = event.hoopa != null ? ringScale(event) : 1;
        float hoop = event.hoopa != null ? wristScale(event) : 1;
        if (event.fight != null) event.fight.close();
        event.fight = null;
        for (PokemonEntity legend : event.legends) vanish(event, legend);
        event.legends.clear();
        forgetPrizes(event);
        if (event.hoopa != null) {
            Bosses.release(event.hoopa);
            if (!event.hoopa.isRemoved()) vanish(event, event.hoopa);
            event.hoopa = null;
        }
        if (event.ring != null) {
            Display.ItemDisplay ring = event.ring;
            item(ring, ModItems.HOOPA_PORTAL_CLOSED);
            HoopaSummon.resize(ring, full, hoop, RING_CLOSE, false, HoopaSummon.FLAT);
            event.ring = null;
            later(event.level, RING_CLOSE, () -> remove(ring));
        }
        enter(event, Stage.OPEN);
    }

    private static void placeBottles(Event event, List<ServerPlayer> players) {
        Item bottle = BuiltInRegistries.ITEM.get(BOTTLE);
        if (bottle == null || bottle == Items.AIR) {
            Hyperspace.LOGGER.warn("[hoopa] no {} item, so no Prison Bottles", BOTTLE);
            return;
        }
        Vec3 ahead = new Vec3(event.toward.x - event.ground.x, 0, event.toward.z - event.ground.z).normalize();
        Vec3 side = new Vec3(-ahead.z, 0, ahead.x);
        int placed = 0;
        for (ServerPlayer player : players) {
            if (player.getAttachedOrElse(Wormholes.PRISON_BOTTLE_TAKEN, false)) continue;
            Vec3 spot = event.ground.add(ahead.scale(5)).add(side.scale((placed - (players.size() - 1) / 2.0) * 1.5));
            placed++;
            Vec3 ground = HoopaSummon.ground(event.level, spot.add(0, 4, 0));
            if (ground == null) ground = spot;
            ItemEntity item = new ItemEntity(event.level, ground.x, ground.y + 0.1, ground.z, new ItemStack(bottle));
            item.setDeltaMovement(Vec3.ZERO);
            item.setTarget(player.getUUID());
            item.setUnlimitedLifetime();
            item.setGlowingTag(true);
            event.level.addFreshEntity(item);
            event.bottles.put(player.getUUID(), item);
            Hyperspace.LOGGER.debug("[hoopa] a Prison Bottle for {}", player.getName().getString());
        }
    }

    private static void bottles(Event event) {
        if (event.bottles.isEmpty()) return;
        Item bottle = BuiltInRegistries.ITEM.get(BOTTLE);
        for (Iterator<Map.Entry<UUID, ItemEntity>> it = event.bottles.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, ItemEntity> entry = it.next();
            ItemEntity item = entry.getValue();
            if (item.isRemoved()) {
                ServerPlayer player = event.level.getServer().getPlayerList().getPlayer(entry.getKey());
                if (player != null && player.getInventory().hasAnyMatching(stack -> stack.is(bottle))) {
                    player.setAttached(Wormholes.PRISON_BOTTLE_TAKEN, true);
                    Hyperspace.LOGGER.debug("[hoopa] {} took their Prison Bottle", player.getName().getString());
                }
                it.remove();
                continue;
            }
            if (event.ticks % SPARKLE_EVERY == 0) {
                event.level.sendParticles(event.ticks % (SPARKLE_EVERY * 2) == 0 ? ParticleTypes.WAX_ON : ParticleTypes.END_ROD,
                        item.getX(), item.getY() + 0.4, item.getZ(), 2, 0.2, 0.25, 0.2, 0.01);
            }
        }
    }

    private static BossDef def() {
        BossDef def = BossDefs.get(DEF);
        if (def == null) {
            Hyperspace.LOGGER.error("[hoopa] no boss data {}; Hoopa fights with the defaults", DEF);
            def = BossDef.empty(DEF);
        }
        return def;
    }

    private static List<ServerPlayer> present(Event event) {
        Map<UUID, WorldData.Trip> trips = WorldData.get(event.level.getServer()).trips;
        List<ServerPlayer> out = new ArrayList<>();
        for (ServerPlayer player : event.level.players()) {
            WorldData.Trip trip = trips.get(player.getUUID());
            if (trip != null && trip.island == event.island && player.isAlive() && !player.isSpectator()) out.add(player);
        }
        return out;
    }

    private static @Nullable ServerPlayer nearest(Event event) {
        ServerPlayer near = null;
        Vec3 from = event.hoopa != null ? event.hoopa.position() : event.ground;
        for (ServerPlayer player : present(event)) {
            if (near == null || player.position().distanceToSqr(from) < near.position().distanceToSqr(from)) near = player;
        }
        return near;
    }

    private static boolean canBattle(ServerPlayer player) {
        if (BattleRegistry.getBattleByParticipatingPlayer(player) != null) return false;
        for (Pokemon mon : Cobblemon.INSTANCE.getStorage().getParty(player)) if (!mon.isFainted()) return true;
        return false;
    }

    private static void tell(Event event, Component line) {
        for (ServerPlayer player : present(event)) player.sendSystemMessage(line);
    }

    private static void face(PokemonEntity entity, float yaw) {
        entity.setYRot(yaw);
        entity.setYBodyRot(yaw);
        entity.setYHeadRot(yaw);
        entity.yRotO = yaw;
        entity.yBodyRotO = yaw;
        entity.yHeadRotO = yaw;
    }

    private static void turn(PokemonEntity entity, Vec3 at, float step) {
        float want = HoopaFeed.yawTo(entity.position(), at);
        face(entity, Mth.approachDegrees(entity.getYRot(), want, step));
    }

    private static void add(ServerLevel level, Display display) {
        display.addTag(TAG);
        ours.add(display.getUUID());
        level.addFreshEntity(display);
    }

    private static void remove(@Nullable Entity entity) {
        if (entity == null) return;
        ours.remove(entity.getUUID());
        entity.discard();
    }

    private static void later(ServerLevel level, int ticks, Runnable run) {
        delayed.add(new Delayed(level, level.getGameTime() + ticks, run));
    }

    private static void clear(Event event) {
        if (event.fight != null) event.fight.close();
        for (PokemonEntity legend : event.legends) remove(legend);
        forgetPrizes(event);
        if (event.hoopa != null) {
            Bosses.release(event.hoopa);
            remove(event.hoopa);
        }
        remove(event.ring);
        for (ItemEntity item : event.bottles.values()) item.discard();
        event.bottles.clear();
    }

    private static final class Rules implements Boss.Rules {
        private final Event event;

        Rules(Event event) {
            this.event = event;
        }

        @Override
        public boolean defeated(Boss boss) {
            for (ServerPlayer player : boss.players()) player.setAttached(Wormholes.HOOPA_BEATEN, true);
            for (ServerPlayer player : boss.players()) HwModes.beatHoopa(player);
            boss.endAllAsWins();
            return true;
        }

        @Override
        public boolean saved() {
            return false;
        }

        @Override
        public float fleeDistance(float usual) {
            return -1;
        }

        @Override
        public boolean formChange(Boss boss, BossDef.Form form) {
            int wave = def().forms.indexOf(form);
            if (event.stage != Stage.FIGHT || wave < 0 || wave >= CALLS.length) return false;
            call(event, wave);
            return true;
        }

        @Override
        public boolean passesForms() {
            return true;
        }

        @Override
        public boolean lopsided() {
            return true;
        }

        @Override
        public int trainerSlots(ServerPlayer player) {
            return event.entered.size() == 1 && event.entered.contains(player.getUUID()) ? 2 : 1;
        }

        @Override
        public boolean startsHidden() {
            return true;
        }
    }
}
