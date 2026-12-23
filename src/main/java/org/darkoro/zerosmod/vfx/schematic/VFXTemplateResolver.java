package org.darkoro.zerosmod.vfx.schematic;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import org.darkoro.zerosmod.vfx.client.vfx.VFXDiagnostics;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Resolves inheritance, includes and parameters of effect files, producing a "flat" JSON
 * that the component compiler can read without knowing about these features.
 * 100% server-safe: works on JSON only.
 *
 * <pre>
 * {
 *   "id": "fire_big",
 *   "extends": "fire_base",                 // inherits fields, params and components from the base
 *   "params": { "size": 3, "tint": [1,0.4,0] },   // overridable defaults
 *   "components": [
 *     { "id": "core", "type": "mesh", "scale": "$size" },   // same "id" as the base: replaces it
 *     { "include": "common_sparks" }        // inserts the components of another effect
 *   ],
 *   "removeComponents": ["old_wave"]        // removes base components by "id"
 * }
 * </pre>
 * Parameters are used as a whole string ("$size", keeps the type: number, array...)
 * or inside a string/expression ("sin(p*$freq)").
 */
public final class VFXTemplateResolver {

    /** Provides the raw JSON of another effect given its id (or file name), or null. */
    public interface Lookup {
        JsonObject find(String id);
    }

    private static final Pattern PARAM_REF = Pattern.compile("\\$([A-Za-z_][A-Za-z0-9_]*)");

    private VFXTemplateResolver() {}

    /**
     * @return a new copy of the effect with extends/include/params resolved.
     * @throws IllegalArgumentException for missing bases or cycles.
     */
    public static JsonObject resolve(JsonObject raw, Lookup lookup) {
        String id = raw.has("id") ? raw.get("id").getAsString() : "?";
        JsonObject flat = flatten(raw, lookup, new HashSet<String>(), id);
        flat.remove("extends");
        flat.remove("removeComponents");

        JsonObject params = flat.has("params") && flat.get("params").isJsonObject()
            ? flat.getAsJsonObject("params") : new JsonObject();
        flat.remove("params");

        JsonObject out = new JsonObject();
        for (Map.Entry<String, JsonElement> e : flat.entrySet()) {
            out.add(e.getKey(), substitute(e.getValue(), params, id + "." + e.getKey()));
        }
        return out;
    }

    private static JsonObject flatten(JsonObject obj, Lookup lookup, Set<String> stack, String rootId) {
        String id = obj.has("id") ? obj.get("id").getAsString() : "?";
        if (!stack.add(id)) {
            throw new IllegalArgumentException("extends/include cycle involving '" + id + "'");
        }
        try {
            JsonObject result = new JsonObject();

            // 1. Inherited base
            if (obj.has("extends")) {
                String baseId = obj.get("extends").getAsString();
                JsonObject base = lookup.find(baseId);
                if (base == null) {
                    throw new IllegalArgumentException("extends: effect '" + baseId + "' not found");
                }
                result = flatten(base, lookup, stack, rootId);
            }

            // 2. Own fields override (except components/params, which are merged)
            for (Map.Entry<String, JsonElement> e : obj.entrySet()) {
                String k = e.getKey();
                if (k.equals("extends") || k.equals("components") || k.equals("params") || k.equals("removeComponents")) continue;
                result.add(k, deepCopy(e.getValue()));
            }

            // 3. Parameters: the child's win over the base
            JsonObject params = result.has("params") && result.get("params").isJsonObject()
                ? result.getAsJsonObject("params") : new JsonObject();
            if (obj.has("params") && obj.get("params").isJsonObject()) {
                for (Map.Entry<String, JsonElement> e : obj.getAsJsonObject("params").entrySet()) {
                    params.add(e.getKey(), deepCopy(e.getValue()));
                }
            }
            result.add("params", params);

            // 4. Components: base, minus removed ones, replaced by "id", then new/included ones
            JsonArray comps = result.has("components") && result.get("components").isJsonArray()
                ? result.getAsJsonArray("components") : new JsonArray();

            if (obj.has("removeComponents") && obj.get("removeComponents").isJsonArray()) {
                Set<String> toRemove = new HashSet<>();
                for (JsonElement r : obj.getAsJsonArray("removeComponents")) toRemove.add(r.getAsString());
                JsonArray kept = new JsonArray();
                for (JsonElement c : comps) {
                    String cid = componentId(c);
                    if (cid == null || !toRemove.contains(cid)) kept.add(c);
                }
                comps = kept;
            }

            if (obj.has("components") && obj.get("components").isJsonArray()) {
                for (JsonElement c : obj.getAsJsonArray("components")) {
                    if (c.isJsonObject() && c.getAsJsonObject().has("include")) {
                        String incId = c.getAsJsonObject().get("include").getAsString();
                        JsonObject inc = lookup.find(incId);
                        if (inc == null) {
                            throw new IllegalArgumentException("include: effect '" + incId + "' not found");
                        }
                        JsonObject flatInc = flatten(inc, lookup, stack, rootId);
                        // The included effect's params apply only if not already defined
                        JsonObject incParams = flatInc.getAsJsonObject("params");
                        for (Map.Entry<String, JsonElement> p : incParams.entrySet()) {
                            if (!params.has(p.getKey())) params.add(p.getKey(), p.getValue());
                        }
                        for (JsonElement ic : flatInc.getAsJsonArray("components")) comps.add(ic);
                        continue;
                    }
                    String cid = componentId(c);
                    int existing = cid == null ? -1 : indexOfComponent(comps, cid);
                    if (existing >= 0) {
                        JsonArray rebuilt = new JsonArray();
                        for (int i = 0; i < comps.size(); i++) {
                            rebuilt.add(i == existing ? deepCopy(c) : comps.get(i));
                        }
                        comps = rebuilt;
                    } else {
                        comps.add(deepCopy(c));
                    }
                }
            }
            result.add("components", comps);
            return result;
        } finally {
            stack.remove(id);
        }
    }

    private static String componentId(JsonElement c) {
        if (c.isJsonObject() && c.getAsJsonObject().has("id")) {
            return c.getAsJsonObject().get("id").getAsString();
        }
        return null;
    }

    private static int indexOfComponent(JsonArray comps, String id) {
        for (int i = 0; i < comps.size(); i++) {
            if (id.equals(componentId(comps.get(i)))) return i;
        }
        return -1;
    }

    private static JsonElement substitute(JsonElement e, JsonObject params, String path) {
        if (e.isJsonObject()) {
            JsonObject out = new JsonObject();
            for (Map.Entry<String, JsonElement> en : e.getAsJsonObject().entrySet()) {
                out.add(en.getKey(), substitute(en.getValue(), params, path + "." + en.getKey()));
            }
            return out;
        }
        if (e.isJsonArray()) {
            JsonArray out = new JsonArray();
            for (int i = 0; i < e.getAsJsonArray().size(); i++) {
                out.add(substitute(e.getAsJsonArray().get(i), params, path + "[" + i + "]"));
            }
            return out;
        }
        if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isString()) {
            String s = e.getAsString();
            if (s.indexOf('$') < 0) return e;

            Matcher whole = PARAM_REF.matcher(s);
            if (whole.matches()) {
                String name = whole.group(1);
                if (params.has(name)) return deepCopy(params.get(name));
                VFXDiagnostics.warn(path, "parameter '$" + name + "' not defined in \"params\"");
                return e;
            }

            Matcher m = PARAM_REF.matcher(s);
            StringBuffer sb = new StringBuffer();
            while (m.find()) {
                String name = m.group(1);
                if (params.has(name) && params.get(name).isJsonPrimitive()) {
                    m.appendReplacement(sb, Matcher.quoteReplacement(params.get(name).getAsString()));
                } else {
                    VFXDiagnostics.warn(path, "parameter '$" + name + "' not defined or not scalar");
                    m.appendReplacement(sb, Matcher.quoteReplacement(m.group()));
                }
            }
            m.appendTail(sb);
            return new JsonPrimitive(sb.toString());
        }
        return e;
    }

    private static JsonElement deepCopy(JsonElement e) {
        if (e.isJsonObject()) {
            JsonObject out = new JsonObject();
            for (Map.Entry<String, JsonElement> en : e.getAsJsonObject().entrySet()) {
                out.add(en.getKey(), deepCopy(en.getValue()));
            }
            return out;
        }
        if (e.isJsonArray()) {
            JsonArray out = new JsonArray();
            for (JsonElement i : e.getAsJsonArray()) out.add(deepCopy(i));
            return out;
        }
        return e; // primitives and null are immutable
    }
}
