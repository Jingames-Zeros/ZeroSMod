package org.darkoro.zerosmod.vfx.client.vfx;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * Tolerant reading of effect JSON fields: numbers, vectors and [min, max] ranges,
 * with defaults and readable error messages when the type is wrong.
 */
public final class JsonFields {

    private JsonFields() {}

    public static boolean has(JsonObject o, String name) {
        return o != null && o.has(name) && !o.get(name).isJsonNull();
    }

    public static float f(JsonObject o, String name, float def) {
        if (!has(o, name)) return def;
        JsonElement e = o.get(name);
        if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber()) return e.getAsFloat();
        if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isBoolean()) return e.getAsBoolean() ? 1f : 0f;
        throw new IllegalArgumentException("'" + name + "' must be a number");
    }

    public static int i(JsonObject o, String name, int def) {
        return Math.round(f(o, name, def));
    }

    public static boolean b(JsonObject o, String name, boolean def) {
        if (!has(o, name)) return def;
        JsonElement e = o.get(name);
        if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isBoolean()) return e.getAsBoolean();
        if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber()) return e.getAsFloat() != 0f;
        throw new IllegalArgumentException("'" + name + "' must be true or false");
    }

    public static String s(JsonObject o, String name, String def) {
        if (!has(o, name)) return def;
        return o.get(name).getAsString();
    }

    /** 3-component vector; a single number applies to all three. */
    public static float[] vec3(JsonObject o, String name, float[] def) {
        if (!has(o, name)) return def;
        return vec3(o.get(name), name);
    }

    public static float[] vec3(JsonElement e, String name) {
        if (e.isJsonPrimitive()) {
            float v = e.getAsFloat();
            return new float[]{v, v, v};
        }
        if (e.isJsonArray()) {
            JsonArray a = e.getAsJsonArray();
            if (a.size() < 3) throw new IllegalArgumentException("'" + name + "' must have 3 components");
            return new float[]{a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat()};
        }
        throw new IllegalArgumentException("'" + name + "' must be a number or [x, y, z]");
    }

    /** Random range: a number (min = max) or [min, max]. Returns {min, max}. */
    public static float[] range(JsonObject o, String name, float defMin, float defMax) {
        if (!has(o, name)) return new float[]{defMin, defMax};
        JsonElement e = o.get(name);
        if (e.isJsonPrimitive()) {
            float v = e.getAsFloat();
            return new float[]{v, v};
        }
        if (e.isJsonArray() && e.getAsJsonArray().size() >= 2) {
            JsonArray a = e.getAsJsonArray();
            float x = a.get(0).getAsFloat(), y = a.get(1).getAsFloat();
            return new float[]{Math.min(x, y), Math.max(x, y)};
        }
        throw new IllegalArgumentException("'" + name + "' must be a number or [min, max]");
    }

    public static JsonObject obj(JsonObject o, String name) {
        if (!has(o, name)) return null;
        JsonElement e = o.get(name);
        if (!e.isJsonObject()) throw new IllegalArgumentException("'" + name + "' must be an object");
        return e.getAsJsonObject();
    }

    /** Normalises a vector (returns y-up if null). */
    public static float[] normalize(float[] v) {
        float len = (float) Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
        if (len < 1e-6f) return new float[]{0f, 1f, 0f};
        return new float[]{v[0] / len, v[1] / len, v[2] / len};
    }
}
