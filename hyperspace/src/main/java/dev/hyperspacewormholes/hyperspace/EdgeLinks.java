package dev.hyperspacewormholes.hyperspace;

import java.util.*;

class EdgeLinks {
    private final Map<Long, List<Long>> links = new HashMap<>();

    void link(long a, long b) {
        links.computeIfAbsent(a, k -> new ArrayList<>()).add(b);
        links.computeIfAbsent(b, k -> new ArrayList<>()).add(a);
    }

    void joinSteps(int maxStep) {
        Map<Long, List<Long>> looseEnds = new HashMap<>();
        links.forEach((key, linked) -> {
            if (linked.size() == 1) looseEnds.computeIfAbsent(key >> 20, k -> new ArrayList<>()).add(key);
        });
        for (List<Long> ends : looseEnds.values()) {
            ends.sort(null);
            for (int i = 0; i + 1 < ends.size(); i++) {
                if (ends.get(i + 1) - ends.get(i) > maxStep) continue;
                link(ends.get(i), ends.get(i + 1));
                i++;
            }
        }
    }

    List<List<Long>> findPaths() {
        List<List<Long>> paths = new ArrayList<>();
        Set<Long> used = new HashSet<>();
        // Lines with loose ends have to start from one of them or you'd only get half
        List<Long> starts = new ArrayList<>(links.keySet());
        starts.sort(Comparator.comparing(key -> links.get(key).size() != 1));
        for (long start : starts) {
            if (used.contains(start)) continue;
            List<Long> path = new ArrayList<>();
            long previous = start;
            long corner = start;
            do {
                path.add(corner);
                used.add(corner);
                long next = findNext(links.get(corner), used, previous, start, path.size());
                previous = corner;
                corner = next;
            } while (corner != start);
            paths.add(path);
        }
        return paths;
    }

    private static long findNext(List<Long> links, Set<Long> used, long previous, long start, int length) {
        for (long next : links) {
            if (next == previous) continue;
            if (!used.contains(next) || next == start && length > 2) return next;
        }
        return start;
    }

    boolean isLoop(List<Long> path) {
        return links.get(path.getLast()).contains(path.getFirst());
    }
}
