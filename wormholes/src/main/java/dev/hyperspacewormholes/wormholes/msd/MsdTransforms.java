package dev.hyperspacewormholes.wormholes.msd;

import com.google.common.hash.Hashing;
import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.BiConsumer;
import org.jetbrains.annotations.Nullable;

public final class MsdTransforms {
    private static final String GRADIENT_PATH = "/particle_effect/components/minecraft:particle_appearance_tinting/color/gradient/";
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    private static @Nullable JsonObject manifest;

    // One changed file. With a sha256 it only counts if the source is still a file the patch was made for
    public record Output(String path, String source, @Nullable String sha256, JsonObject spec) {}
    public record Piece(String name, @Nullable String skipFile, @Nullable JsonElement skipJson, JsonObject text, List<Output> outputs) {}

    public static synchronized List<Piece> getPieces() throws IOException {
        if (manifest == null) manifest = parse(readPatch("manifest.json")).getAsJsonObject();
        List<Piece> pieces = new ArrayList<>();
        for (JsonElement entry : manifest.getAsJsonArray("pieces")) {
            JsonObject piece = entry.getAsJsonObject();
            List<Output> outputs = new ArrayList<>();
            for (JsonElement output : piece.getAsJsonArray("outputs")) {
                JsonObject spec = output.getAsJsonObject();
                outputs.add(new Output(getText(spec, "path"), getText(spec, "source"), getOptionalText(spec, "sha256"), spec));
            }
            JsonObject text = piece.has("text") ? piece.getAsJsonObject("text") : new JsonObject();
            pieces.add(new Piece(getText(piece, "name"), getOptionalText(piece, "skip_file"), piece.get("skip_json"), text, outputs));
        }
        return pieces;
    }

    public static boolean isUnchanged(@Nullable byte[] source, Output output) {
        if (source == null || output.sha256 == null) return source != null;
        String hash = Hashing.sha256().hashBytes(source).toString();
        return hash.equals(output.sha256) || getList(output.spec, "also_sha256").contains(new JsonPrimitive(hash));
    }

    public static byte[] build(Piece piece, Output output, byte[] source) throws IOException {
        return switch (getText(output.spec, "op")) {
            case "json" -> patchJson(piece, output.spec, source);
            case "overlay" -> MsdTextures.addOverlay(output.spec, source);
            case "dim" -> MsdTextures.dimGlow(manifest.getAsJsonObject("dim"), output.spec, source);
            case "motion" -> addPose(output.spec, source);
            case "recolour" -> MsdTextures.recolour(output.spec, source);
            default -> throw new IOException("unknown op in " + output.path);
        };
    }

    public static byte[] getSkipFile(Piece piece) {
        return toBytes(piece.skipJson);
    }

    private static JsonElement parse(byte[] json) {
        return JsonParser.parseString(new String(json, StandardCharsets.UTF_8));
    }

    private static byte[] toBytes(JsonElement json) {
        return GSON.toJson(json).getBytes(StandardCharsets.UTF_8);
    }

    static String getText(JsonObject json, String key) {
        return json.get(key).getAsString();
    }

    private static @Nullable String getOptionalText(JsonObject json, String key) {
        if (!json.has(key)) return null;
        return getText(json, key);
    }

    private static List<JsonElement> getList(JsonObject json, String key) {
        if (json.has(key)) return json.getAsJsonArray(key).asList();
        return List.of();
    }

    private static void forEach(JsonObject json, String key, BiConsumer<String, JsonElement> action) {
        if (json.has(key)) json.getAsJsonObject(key).asMap().forEach(action);
    }

    static byte[] readPatch(String name) throws IOException {
        try (InputStream in = MsdTransforms.class.getResourceAsStream("/msd_patches/" + name)) {
            if (in == null) throw new IOException("missing /msd_patches/" + name);
            return in.readAllBytes();
        }
    }

    private static byte[] patchJson(Piece piece, JsonObject spec, byte[] source) {
        JsonElement root = replaceText(parse(source), piece.text);
        for (JsonElement pointer : getList(spec, "remove")) remove(root, pointer.getAsString());
        forEach(spec, "set", (pointer, value) -> set(root, pointer, value));
        forEach(spec, "rename", (from, to) -> set(root, to.getAsString(), remove(root, from)));
        forEach(spec, "gradient", (stop, colour) -> set(root, GRADIENT_PATH + stop, colour));
        forEach(spec, "append", (pointer, value) -> findElement(root, pointer).getAsJsonArray().add(value));
        for (JsonElement insert : getList(spec, "insert_before")) insertBefore(root, insert.getAsJsonObject());
        if (spec.has("split_bones")) {
            JsonObject split = spec.getAsJsonObject("split_bones");
            List<JsonElement> bones = findElement(root, getText(split, "at")).getAsJsonArray().asList();
            for (JsonElement bone : split.getAsJsonArray("bones")) splitBone(bones, bone.getAsJsonObject());
        }
        return toBytes(root);
    }

    private static JsonElement replaceText(JsonElement element, JsonObject text) {
        if (element instanceof JsonObject object) {
            object.asMap().replaceAll((key, value) -> replaceText(value, text));
        } else if (element instanceof JsonArray array) {
            array.asList().replaceAll(value -> replaceText(value, text));
        } else if (element instanceof JsonPrimitive primitive && primitive.isString()) {
            String value = primitive.getAsString();
            for (Map.Entry<String, JsonElement> swap : text.entrySet()) {
                value = value.replace(swap.getKey(), swap.getValue().getAsString());
            }
            return new JsonPrimitive(value);
        }
        return element;
    }

    private static String getLastKey(String pointer) {
        return pointer.substring(pointer.lastIndexOf('/') + 1);
    }

    private static JsonElement findParent(JsonElement root, String pointer) {
        return findElement(root, pointer.substring(0, pointer.lastIndexOf('/')));
    }

    private static JsonElement remove(JsonElement root, String pointer) {
        return findParent(root, pointer).getAsJsonObject().remove(getLastKey(pointer));
    }

    private static void set(JsonElement root, String pointer, JsonElement value) {
        if (findParent(root, pointer) instanceof JsonArray array) array.set(Integer.parseInt(getLastKey(pointer)), value);
        else findParent(root, pointer).getAsJsonObject().add(getLastKey(pointer), value);
    }

    private static JsonElement findElement(JsonElement root, String pointer) {
        if (pointer.isEmpty()) return root;
        JsonElement element = root;
        for (String step : pointer.substring(1).split("/")) {
            if (element instanceof JsonArray array) element = array.get(Integer.parseInt(step));
            else element = element.getAsJsonObject().get(step);
        }
        return element;
    }

    // Json objects can only add to the end, so take everything out and put it back with the new one in between
    private static void insertBefore(JsonElement root, JsonObject insert) {
        Map<String, JsonElement> object = findElement(root, getText(insert, "at")).getAsJsonObject().asMap();
        Map<String, JsonElement> entries = new LinkedHashMap<>(object);
        object.clear();
        entries.forEach((name, element) -> {
            if (name.equals(getText(insert, "before"))) object.put(getText(insert, "key"), insert.get("value"));
            object.put(name, element);
        });
    }

    private static void splitBone(List<JsonElement> bones, JsonObject split) {
        for (int i = 0; i < bones.size(); i++) {
            JsonObject parent = bones.get(i).getAsJsonObject();
            if (!parent.get("name").equals(split.get("parent"))) continue;
            JsonObject bone = new JsonObject();
            bone.add("name", split.get("bone"));
            bone.add("parent", split.get("parent"));
            bone.add("pivot", split.get("pivot"));
            JsonArray cubes = new JsonArray();
            cubes.add(parent.getAsJsonArray("cubes").remove(split.get("cube").getAsInt()));
            bone.add("cubes", cubes);
            bones.add(i + 1, bone);
            return;
        }
        throw new IllegalStateException("no bone " + getText(split, "parent"));
    }

    // The motion starts from all zeros and needs Mega Showdown's pose added to it
    private static byte[] addPose(JsonObject spec, byte[] source) throws IOException {
        JsonElement root = parse(readPatch(getText(spec, "motion")));
        JsonObject bones = findElement(root, getText(spec, "at")).getAsJsonObject();
        findElement(parse(source), getText(spec, "pose")).getAsJsonObject().asMap().forEach((name, pose) -> {
            if (!pose.getAsJsonObject().has("rotation")) return;
            JsonArray first = getFirstRotation(pose.getAsJsonObject().get("rotation"));
            if (!bones.has(name)) {
                JsonObject held = new JsonObject();
                held.add("rotation", first);
                bones.add(name, held);
                return;
            }
            bones.getAsJsonObject(name).getAsJsonObject("rotation").asMap().replaceAll((time, rotation) -> {
                JsonArray sum = new JsonArray();
                for (int i = 0; i < 3; i++) {
                    double degrees = rotation.getAsJsonArray().get(i).getAsDouble() + first.get(i).getAsDouble();
                    sum.add(Math.round(degrees * 100) / 100.0);
                }
                return sum;
            });
        });
        return toBytes(root);
    }

    private static JsonArray getFirstRotation(JsonElement rotation) {
        if (rotation instanceof JsonArray array) return array;
        JsonElement key = rotation.getAsJsonObject().asMap().values().iterator().next();
        if (key instanceof JsonArray array) return array;
        return key.getAsJsonObject().getAsJsonArray("post");
    }
}
