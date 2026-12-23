package org.darkoro.zerosmod.vfx.client.vfx.particle;

import com.google.gson.JsonObject;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Registry of the particle modules declarable in JSON ("modules": [{"type": "vortex", ...}]).
 * Another mod can add its own behaviours:
 * <pre>
 *   ModuleRegistry.register("mymod_spiral", json -&gt; new MySpiralModule(json.get("turns").getAsFloat()));
 * </pre>
 */
public final class ModuleRegistry {

    public interface Parser {
        ParticleModule parse(JsonObject json) throws Exception;
    }

    private static final Map<String, Parser> PARSERS = new LinkedHashMap<>();

    static {
        Modules.registerBuiltins();
    }

    private ModuleRegistry() {}

    public static synchronized void register(String type, Parser parser) {
        PARSERS.put(type.toLowerCase(Locale.ROOT), parser);
    }

    static synchronized void registerBuiltin(String type, Parser parser) {
        String key = type.toLowerCase(Locale.ROOT);
        if (!PARSERS.containsKey(key)) PARSERS.put(key, parser);
    }

    public static synchronized Parser get(String type) {
        return type == null ? null : PARSERS.get(type.toLowerCase(Locale.ROOT));
    }

    public static synchronized Set<String> types() {
        return Collections.unmodifiableSet(new TreeSet<>(PARSERS.keySet()));
    }

    public static synchronized String suggest(String type) {
        if (type == null) return null;
        String t = type.toLowerCase(Locale.ROOT);
        String best = null;
        int bestDist = 4;
        for (String known : PARSERS.keySet()) {
            int d = org.darkoro.zerosmod.vfx.client.vfx.ComponentRegistry.editDistance(t, known);
            if (d < bestDist) {
                bestDist = d;
                best = known;
            }
        }
        return best;
    }
}
