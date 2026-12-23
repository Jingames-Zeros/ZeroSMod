package org.darkoro.zerosmod.dbcvfx;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Safety filter for effects used on DBC attacks. DBC visuals must stay visuals: no camera shake or other camera
 * and screen takeovers, nothing that moves entities, and no component type that recompiles the effect for every
 * instance (a CPU spike on barrages). Only an allowlist of drawing-only component types is kept; everything
 * else (including unknown or mod-registered types) is removed before the effect is compiled for a DBC attack.
 * <p>
 * Removed in particular: {@code camera_shake}, {@code impact_frame}, {@code speed_lines}, {@code zanzoken},
 * {@code gravitational_pull} (moves entities), and the stateful {@code light}, {@code lightning},
 * {@code particle}/{@code velocity_particle} and {@code floating_debris}.
 */
public final class DbcVfxSafety {

    /** Component types an effect bound to a DBC attack may use. */
    public static final Set<String> ALLOWED_TYPES = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
        "mesh", "beam", "shockwave", "distortion", "heat_distortion", "heat_wave",
        "emitter", "particles", "particle_system", "trail", "ribbon", "post", "post_volume",
        "decal", "ground_decal", "gravitational_lensing")));

    private DbcVfxSafety() {}

    public static boolean isAllowed(String type) {
        return type != null && ALLOWED_TYPES.contains(type.trim().toLowerCase(Locale.ROOT));
    }

    /**
     * Returns the effect JSON without the components DBC attacks must not use.
     *
     * @param removed receives a description of every removed component (may be null)
     * @return the filtered JSON, or the input unchanged when nothing was removed or it is not an effect object
     */
    public static String filter(String effectJson, List<String> removed) {
        if (effectJson == null) return null;
        JsonObject root;
        try {
            JsonElement parsed = new JsonParser().parse(effectJson);
            if (!parsed.isJsonObject()) return effectJson;
            root = parsed.getAsJsonObject();
        } catch (RuntimeException e) {
            return effectJson;
        }
        JsonElement comps = root.get("components");
        if (comps == null || !comps.isJsonArray()) return effectJson;
        JsonArray kept = new JsonArray();
        boolean changed = false;
        JsonArray arr = comps.getAsJsonArray();
        for (int i = 0; i < arr.size(); i++) {
            JsonElement c = arr.get(i);
            String type = null;
            if (c.isJsonObject() && c.getAsJsonObject().has("type") && c.getAsJsonObject().get("type").isJsonPrimitive()) {
                type = c.getAsJsonObject().get("type").getAsString();
            }
            if (isAllowed(type)) {
                kept.add(c);
            } else {
                changed = true;
                if (removed != null) removed.add("components[" + i + "] (" + (type == null ? "no type" : type) + ")");
            }
        }
        if (!changed) return effectJson;
        root.add("components", kept);
        return root.toString();
    }
}
