package dev.hyperspacewormholes.wormholes.boss;

import com.cobblemon.mod.common.battles.runner.ShowdownService;
import dev.hyperspacewormholes.wormholes.Wormholes;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.stream.Collectors;
import org.jetbrains.annotations.Nullable;

// Every trainer fights the boss in their own Showdown battle. This makes all of those share one HP bar and take turns
public final class ShowdownPool {
    private static final String SCRIPT_FILE = "/data/hyperspace_wormholes/showdown/boss.js";

    private static String script = "";
    private static @Nullable Object hookedContext;
    private static @Nullable Object hook;
    private static boolean hasWarned;

    private ShowdownPool() {}

    public record State(int hp, int max, int[] stages) {
        static final State NONE = new State(0, 0, new int[BossDef.STATS.size()]);

        float getFraction() {
            return hp / (float) Math.max(1, max);
        }

        Map<String, Integer> getChangedStages() {
            Map<String, Integer> changed = new LinkedHashMap<>();
            for (int i = 0; i < stages.length; i++) {
                if (stages[i] != 0) changed.put(BossDef.STATS.get(i), stages[i]);
            }
            return changed;
        }
    }

    static void loadScript() {
        try (InputStream in = ShowdownPool.class.getResourceAsStream(SCRIPT_FILE)) {
            if (in == null) throw new IOException("the mod's jar has no " + SCRIPT_FILE + ", boss battles need it");
            script = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static boolean isAvailable() {
        return getHook() != null;
    }

    // Cobblemon can restart Showdown. The hook and all pools are gone after that
    static boolean wasReinstalled() {
        Object before = hookedContext;
        getHook();
        return hookedContext != before;
    }

    static State readState(String id) {
        String[] parts = call("read", id).split("/");
        if (parts.length < 3) return State.NONE;
        int[] stages = Arrays.stream(parts[2].split(",")).mapToInt(Integer::parseInt).toArray();
        return new State(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), stages);
    }

    public static Map<String, String[]> getBattleStates(String id) {
        return Arrays.stream(call("status", id).split(";")).map(entry -> entry.split("=")).filter(parts -> parts.length >= 3)
                .collect(Collectors.toMap(parts -> parts[0], parts -> parts));
    }

    static double getDamageScore(String battleId, String moveId) {
        String score = call("score", battleId, moveId);
        return score.isEmpty() ? 0 : Double.parseDouble(score);
    }

    // Showdown runs in GraalVM. Reflection saves needing that to build the mod
    static String call(String function, Object... args) {
        Object target = getHook();
        if (target == null) return "";
        try {
            Object result = target.getClass().getMethod("invokeMember", String.class, Object[].class).invoke(target, function, args);
            return Objects.requireNonNullElse((String) result.getClass().getMethod("asString").invoke(result), "");
        } catch (ReflectiveOperationException | RuntimeException e) {
            Wormholes.LOGGER.error("Boss Showdown call {} failed", function, e);
            return "";
        }
    }

    private static @Nullable Object getHook() {
        ShowdownService service = ShowdownService.Companion.getService();
        try {
            Object context = service.getClass().getMethod("getContext").invoke(service);
            if (context != hookedContext) {
                hook = context.getClass().getMethod("eval", String.class, CharSequence.class).invoke(context, "js", script);
                hookedContext = context;
            }
            return hook;
        } catch (NoSuchMethodException e) {
            String runner = service.getClass().getName();
            if (!hasWarned) Wormholes.LOGGER.warn("Showdown runner {} has no script context, so boss battles can't be shared", runner);
        } catch (ReflectiveOperationException | RuntimeException e) {
            if (!hasWarned) Wormholes.LOGGER.error("Couldn't install the boss hook into Showdown", e);
        }
        hasWarned = true;
        return null;
    }
}
