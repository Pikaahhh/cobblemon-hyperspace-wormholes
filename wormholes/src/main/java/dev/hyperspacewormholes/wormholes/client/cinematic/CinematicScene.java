package dev.hyperspacewormholes.wormholes.client.cinematic;

import com.google.gson.*;
import dev.hyperspacewormholes.wormholes.Wormholes;
import it.unimi.dsi.fastutil.ints.*;
import java.io.Reader;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

final class CinematicScene {
    private record Shot(int from, boolean onPlayer, float scale) {}

    // The camera and Necrozma on one frame, in the same order as a row in the file
    record Sample(float[] values) {
        private static final int YAW = 3;
        private static final int ROLL = 5;
        private static final int NECROZMA_YAW = 7;
        private static final int HOVER = 10;

        static Sample read(JsonArray row) {
            float[] values = new float[Math.max(HOVER + 1, row.size())];
            for (int i = 0; i < row.size(); i++) {
                values[i] = row.get(i).getAsFloat();
            }
            return new Sample(values);
        }

        float x() {
            return values[0];
        }

        float y() {
            return values[1];
        }

        float z() {
            return values[2];
        }

        float yaw() {
            return values[YAW];
        }

        float pitch() {
            return values[4];
        }

        float roll() {
            return values[ROLL];
        }

        float fov() {
            return values[6];
        }

        float necrozmaYaw() {
            return values[NECROZMA_YAW];
        }

        float hover() {
            return values[HOVER];
        }

        private static boolean isAngle(int index) {
            return index >= YAW && index <= ROLL || index == NECROZMA_YAW;
        }
    }

    final int frames;
    private final List<Sample> samples = new ArrayList<>();
    private final List<Shot> shots = new ArrayList<>();
    private final IntSet cuts = new IntOpenHashSet();

    private CinematicScene(JsonObject json) {
        frames = json.get("frames").getAsInt();
        for (JsonElement row : json.getAsJsonArray("samples")) samples.add(Sample.read(row.getAsJsonArray()));
        for (JsonElement frame : json.getAsJsonArray("cuts")) cuts.add(frame.getAsInt());
        for (JsonElement element : json.getAsJsonArray("shots")) {
            JsonObject shot = element.getAsJsonObject();
            boolean onPlayer = shot.get("anchor").getAsString().equals("player");
            shots.add(new Shot(shot.get("from").getAsInt(), onPlayer, shot.get("scale").getAsFloat()));
        }
    }

    static @Nullable CinematicScene load(String name) {
        ResourceLocation file = Wormholes.id("cinematics/" + name + ".json");
        Optional<Resource> resource = Minecraft.getInstance().getResourceManager().getResource(file);
        if (resource.isEmpty()) {
            Wormholes.LOGGER.warn("No cinematic {}", name);
            return null;
        }
        try (Reader reader = resource.get().openAsReader()) {
            return new CinematicScene(JsonParser.parseReader(reader).getAsJsonObject());
        } catch (Exception e) {
            Wormholes.LOGGER.error("Couldn't read cinematic {}", name, e);
            return null;
        }
    }

    int getShot(double frame) {
        int shot = 0;
        for (int i = 0; i < shots.size(); i++) {
            if (frame >= shots.get(i).from) shot = i;
        }
        return shot;
    }

    int shotStart(int shot) {
        return shots.get(shot).from;
    }

    int shotEnd(int shot) {
        if (shot + 1 < shots.size()) return shotStart(shot + 1);
        return frames + 1;
    }

    boolean onPlayer(double frame) {
        return shots.get(getShot(frame)).onPlayer;
    }

    float scale(double frame) {
        return shots.get(getShot(frame)).scale;
    }

    private double clamp(double frame) {
        return Mth.clamp(frame, 0, samples.size() - 1);
    }

    private boolean jumpsAfter(int i) {
        return i >= samples.size() - 1 || cuts.contains(i + 1);
    }

    float getHover(double frame) {
        int i = (int) clamp(frame);
        float hover = samples.get(i).hover();
        if (jumpsAfter(i)) return hover;
        return Mth.lerp((float) (clamp(frame) - i), hover, samples.get(i + 1).hover());
    }

    Sample getSample(double frame, boolean smooth) {
        int i = (int) clamp(frame);
        if (jumpsAfter(i)) return samples.get(i);
        float[] from = samples.get(i).values;
        float[] to = samples.get(i + 1).values;
        float[] before = from;
        float[] after = to;
        if (i > 0 && !cuts.contains(i)) before = samples.get(i - 1).values;
        if (!jumpsAfter(i + 1)) after = samples.get(i + 2).values;

        float t = (float) (clamp(frame) - i);
        float[] values = new float[from.length];
        for (int k = 0; k < from.length; k++) {
            float start = from[k];
            float end = to[k];
            float earlier = before[k];
            float later = after[k];
            if (Sample.isAngle(k)) {
                end = start + Mth.wrapDegrees(to[k] - start);
                earlier = start + Mth.wrapDegrees(before[k] - start);
                later = end + Mth.wrapDegrees(after[k] - to[k]);
            }
            if (smooth) values[k] = Mth.catmullrom(t, earlier, start, end, later);
            else values[k] = Mth.lerp(t, start, end);
        }
        return new Sample(values);
    }
}
