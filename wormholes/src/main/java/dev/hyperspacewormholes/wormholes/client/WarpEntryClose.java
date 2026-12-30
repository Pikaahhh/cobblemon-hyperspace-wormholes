package dev.hyperspacewormholes.wormholes.client;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.hyperspacewormholes.wormholes.ride.RideLegend;
import net.minecraft.client.Minecraft;
import org.jetbrains.annotations.Nullable;

// The Wormhole closing around you after you fly into it.
// Only the server knows when the screen goes white. The frames slow down after HOLD_FROM to wait for that, and if it never
// comes the entry is let go and fades out.
public final class WarpEntryClose {
    private static final float FRAMES_PER_TICK = RideOpening.FRAMES_PER_TICK;
    private static final float HOLD_FROM = 8f;
    private static final float HOLD_FRAMES = 3.5f;
    private static final float WHITE_FRAME = 51f;
    private static final float RATE_EASE_TICKS = 3f;
    private static final float MAX_SPEED_UP = 1.5f;
    private static final float FADE_TICKS = 8f;

    private static final SmoothCurve LEGEND = new SmoothCurve(0, 1, 8, 1, 12, 0.8f, 14, 0.4f, 16, 0.16f, 20, 0);
    private static final SmoothCurve HOLE = new SmoothCurve(0, 1, 4, 0.95f, 10, 0.75f, 14, 0.4f);
    private static final SmoothCurve HOLE_LIGHT = new SmoothCurve(11, 1, 14, 0);
    private static final SmoothCurve TRAIL = new SmoothCurve(0, 1, 10, 0);
    private static final SmoothCurve WHITE = new SmoothCurve(50, 0, 50.8f, 1);
    private static final SmoothCurve HUSH = new SmoothCurve(31, 0, 36, 0.25f, 46, 0.75f, 51, 1);

    private record Whitening(float startedAt, float startFrame, float startRate, float rate) {
        float getFrame(float time) {
            float t = time - startedAt;
            float eased = (startRate - rate) * RATE_EASE_TICKS * (1 - WarpEntry.exp(-t / RATE_EASE_TICKS));
            return startFrame + rate * t + eased;
        }
    }

    private static @Nullable WarpEntryClose current;

    private final WarpEntry entry;
    private @Nullable Whitening whitening;
    private boolean isLetGo;
    private float letGoAt;

    private WarpEntryClose(WarpEntry entry) {
        this.entry = entry;
    }

    static void reset() {
        current = null;
    }

    static void start(WarpEntry entry) {
        if (!isPlaying()) current = new WarpEntryClose(entry);
    }

    static void tick(float time, float ticksUntilWhite) {
        if (current == null || current.whitening != null || time < current.entry.time()) return;
        if (current.isLetGo) {
            if (time - current.letGoAt > FADE_TICKS) reset();
        } else if (ticksUntilWhite >= 0) {
            current.startWhitening(time, ticksUntilWhite);
        } else if (time - current.entry.time() > WarpEntry.LET_GO_TICKS) {
            current.isLetGo = true;
            current.letGoAt = time;
        }
    }

    private void startWhitening(float time, float ticksUntilWhite) {
        float frame = getWaitingFrame(time);
        float overHold = Math.max(0, entry.getTicksSince(time) * FRAMES_PER_TICK - HOLD_FROM);
        float waitingRate = FRAMES_PER_TICK * WarpEntry.exp(-overHold / HOLD_FRAMES);
        float framesUntilWhite = Math.max(1, ticksUntilWhite) * FRAMES_PER_TICK;
        float speedUp = Math.max(1, Math.min(MAX_SPEED_UP, (WHITE_FRAME - frame) / framesUntilWhite));
        whitening = new Whitening(time, frame, waitingRate, FRAMES_PER_TICK * speedUp);
    }

    private float getWaitingFrame(float time) {
        float frame = entry.getTicksSince(time) * FRAMES_PER_TICK;
        float over = frame - HOLD_FROM;
        if (over <= 0) return frame;
        return HOLD_FROM + HOLD_FRAMES * (1 - WarpEntry.exp(-over / HOLD_FRAMES));
    }

    public static boolean isPlaying() {
        return getEntry() != null;
    }

    static @Nullable WarpEntry getEntry() {
        if (current == null || current.isLetGo) return null;
        return current.entry;
    }

    static @Nullable WarpEntry getEntryAt(float time) {
        WarpEntry entry = getEntry();
        if (entry == null || time < entry.time()) return null;
        return entry;
    }

    public static boolean isFor(int hole) {
        return current != null && current.entry.hole() == hole;
    }

    public static boolean isBeforeHole(double distance) {
        return current != null && distance < current.entry.progress();
    }

    public static float getFrame(float partialTick) {
        if (current == null) return -1;
        float time = RideClient.getTime(partialTick);
        Whitening whitening = current.whitening;
        if (whitening == null || time <= whitening.startedAt) return current.getWaitingFrame(time);
        return whitening.getFrame(time);
    }

    public static float getStrength(float partialTick) {
        if (current == null) return 0;
        if (!current.isLetGo) return 1;
        return 1 - SmoothCurve.ease((RideClient.getTime(partialTick) - current.letGoAt) / FADE_TICKS);
    }

    public static boolean isSolgaleo() {
        if (RideClient.getMount() == RideLegend.SOLGALEO) return true;
        return Minecraft.getInstance().player.getVehicle() instanceof PokemonEntity legend
                && legend.getPokemon().getAspects().contains("dusk-fusion");
    }

    public static float getLegendScale(float partialTick) {
        return 1 - getStrength(partialTick) * (1 - LEGEND.at(getFrame(partialTick)));
    }

    public static float getTrailAmount(float partialTick) {
        return 1 - getStrength(partialTick) * (1 - TRAIL.at(getFrame(partialTick)));
    }

    public static float getHoleScale(float partialTick) {
        return HOLE.at(getFrame(partialTick));
    }

    public static float getHoleLight(float partialTick) {
        return getStrength(partialTick) * HOLE_LIGHT.at(getFrame(partialTick));
    }

    public static boolean isWhitening() {
        return current != null && current.whitening != null;
    }

    static float getHush(float partialTick) {
        if (!isWhitening()) return 0;
        return HUSH.at(getFrame(partialTick));
    }

    static float getWhiteness(float partialTick) {
        if (!isWhitening()) return 0;
        return WHITE.at(getFrame(partialTick));
    }
}
