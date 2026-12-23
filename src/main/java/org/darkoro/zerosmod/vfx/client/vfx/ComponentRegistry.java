package org.darkoro.zerosmod.vfx.client.vfx;

import com.google.gson.JsonObject;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Registry of the VFX component types declarable from JSON.
 * Lets external mods (or new code) add components without changing the compiler:
 * <pre>
 *   ComponentRegistry.register("my_ring", obj -&gt; new MyRingComponent(obj.get("radius").getAsFloat()));
 * </pre>
 */
public final class ComponentRegistry {

    /** Converts a component's JSON object into the rendering component. */
    public interface Parser {
        VFXComponent parse(JsonObject json) throws Exception;
    }

    private static final Map<String, Parser> PARSERS = new LinkedHashMap<>();

    private ComponentRegistry() {}

    /** Registers (or replaces) a component type. */
    public static synchronized void register(String type, Parser parser) {
        PARSERS.put(type.toLowerCase(Locale.ROOT), parser);
    }

    /** Registers a type only if nobody else has registered it already (used for the built-ins). */
    public static synchronized void registerBuiltin(String type, Parser parser) {
        String key = type.toLowerCase(Locale.ROOT);
        if (!PARSERS.containsKey(key)) PARSERS.put(key, parser);
    }

    public static synchronized Parser get(String type) {
        return type == null ? null : PARSERS.get(type.toLowerCase(Locale.ROOT));
    }

    public static synchronized Set<String> types() {
        return Collections.unmodifiableSet(new java.util.TreeSet<>(PARSERS.keySet()));
    }

    /** Registered type closest to the given one (edit distance <= 3), or null. */
    public static synchronized String suggest(String type) {
        if (type == null) return null;
        String t = type.toLowerCase(Locale.ROOT);
        String best = null;
        int bestDist = 4;
        for (String known : PARSERS.keySet()) {
            int d = distance(t, known);
            if (d < bestDist) {
                bestDist = d;
                best = known;
            }
        }
        return best;
    }

    /** Levenshtein distance. */
    public static int editDistance(String a, String b) {
        return distance(a, b);
    }

    static int distance(String a, String b) {
        int[] prev = new int[b.length() + 1];
        int[] cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) prev[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);
            }
            int[] tmp = prev;
            prev = cur;
            cur = tmp;
        }
        return prev[b.length()];
    }
}
