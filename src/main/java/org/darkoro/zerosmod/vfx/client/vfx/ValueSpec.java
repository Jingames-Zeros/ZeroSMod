package org.darkoro.zerosmod.vfx.client.vfx;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Universal animatable value (1-4 components) readable from JSON.
 * A single syntax accepted for any numeric/vector/colour parameter:
 *
 * <pre>
 *   2.5                                        scalar constant
 *   [1.0, 0.5, 0.2]                            vector constant (1-4 components)
 *   {"start": 0, "end": 5, "easing": "OUT_QUAD"}   start->end interpolation (also with arrays)
 *   {"keys": [[0, 0], [0.3, 1], [1, 0]], "easing": "IN_OUT_QUAD"}
 *                                              keyframes: [t, v1, v2, ...] with t in 0..1
 * </pre>
 * No client/OpenGL dependency: safe on the server too.
 */
public final class ValueSpec {

    private final int dim;
    private final float[] times;     // keyframe times, increasing (at least 1)
    private final float[][] values;  // values[i] has length dim
    private final Easing easing;
    private final Expression[] exprs; // if not null, the value is computed by expressions

    private ValueSpec(int dim, float[] times, float[][] values, Easing easing) {
        this.dim = dim;
        this.times = times;
        this.values = values;
        this.easing = easing;
        this.exprs = null;
    }

    private ValueSpec(Expression[] exprs) {
        this.dim = exprs.length;
        this.times = null;
        this.values = null;
        this.easing = Easing.LINEAR;
        this.exprs = exprs;
    }

    public static ValueSpec constant(float... v) {
        return new ValueSpec(v.length, new float[]{0f}, new float[][]{v.clone()}, Easing.LINEAR);
    }

    /** Scalar keyframe curve (increasing times in 0..1). */
    public static ValueSpec keys(Easing easing, float[] times, float[] values) {
        float[][] v = new float[values.length][];
        for (int i = 0; i < values.length; i++) v[i] = new float[]{values[i]};
        return new ValueSpec(1, times.clone(), v, easing);
    }

    /** Evaluates only the first component (handy for scalar curves, no allocations). */
    public float eval1(float p) {
        if (exprs != null) return exprs[0].eval(p);
        int n = times.length;
        if (n == 1 || p <= times[0]) return values[0][0];
        if (p >= times[n - 1]) return values[n - 1][0];
        int i = 0;
        while (i < n - 2 && p > times[i + 1]) i++;
        float span = times[i + 1] - times[i];
        float local = span <= 0f ? 1f : (p - times[i]) / span;
        return easing.interpolate(values[i][0], values[i + 1][0], local);
    }

    public int getDimension() {
        return dim;
    }

    /** Evaluates the value at progress p (0..1). Returns a new array of {@link #getDimension()} elements. */
    public float[] eval(float p) {
        float[] out = new float[dim];
        evalInto(p, out);
        return out;
    }

    public void evalInto(float p, float[] out) {
        if (exprs != null) {
            for (int c = 0; c < dim; c++) out[c] = exprs[c].eval(p);
            return;
        }
        int n = times.length;
        if (n == 1 || p <= times[0]) {
            System.arraycopy(values[0], 0, out, 0, dim);
            return;
        }
        if (p >= times[n - 1]) {
            System.arraycopy(values[n - 1], 0, out, 0, dim);
            return;
        }
        int i = 0;
        while (i < n - 2 && p > times[i + 1]) i++;
        float span = times[i + 1] - times[i];
        float local = span <= 0f ? 1f : (p - times[i]) / span;
        for (int c = 0; c < dim; c++) {
            out[c] = easing.interpolate(values[i][c], values[i + 1][c], local);
        }
    }

    /**
     * Parsing from JSON.
     * @throws IllegalArgumentException with a readable message if the format is invalid.
     */
    public static ValueSpec parse(JsonElement e) {
        if (e == null || e.isJsonNull()) throw new IllegalArgumentException("missing value");

        if (e.isJsonPrimitive()) {
            if (e.getAsJsonPrimitive().isString()) {
                return new ValueSpec(new Expression[]{Expression.compile(e.getAsString())});
            }
            return constant(num(e));
        }
        if (e.isJsonArray()) {
            return constant(vec(e.getAsJsonArray()));
        }
        if (!e.isJsonObject()) throw new IllegalArgumentException("unrecognised format");

        JsonObject o = e.getAsJsonObject();
        if (o.has("expr")) {
            JsonElement ex = o.get("expr");
            if (ex.isJsonPrimitive()) {
                return new ValueSpec(new Expression[]{Expression.compile(ex.getAsString())});
            }
            if (ex.isJsonArray() && ex.getAsJsonArray().size() >= 1 && ex.getAsJsonArray().size() <= 4) {
                JsonArray arr = ex.getAsJsonArray();
                Expression[] list = new Expression[arr.size()];
                for (int i = 0; i < list.length; i++) list[i] = Expression.compile(arr.get(i).getAsString());
                return new ValueSpec(list);
            }
            throw new IllegalArgumentException("'expr' must be a string or an array of 1-4 strings");
        }
        Easing easing = Easing.LINEAR;
        if (o.has("easing")) {
            String name = o.get("easing").getAsString();
            try {
                easing = Easing.valueOf(name.toUpperCase());
            } catch (IllegalArgumentException ex) {
                throw new IllegalArgumentException("unknown easing '" + name + "' (valid: " + easingNames() + ")");
            }
        }

        if (o.has("keys")) {
            if (!o.get("keys").isJsonArray()) throw new IllegalArgumentException("'keys' must be an array");
            JsonArray keys = o.getAsJsonArray("keys");
            if (keys.size() == 0) throw new IllegalArgumentException("'keys' is empty");
            List<float[]> rows = new ArrayList<>();
            for (int i = 0; i < keys.size(); i++) {
                if (!keys.get(i).isJsonArray()) throw new IllegalArgumentException("keys[" + i + "] must be [t, v1, ...]");
                float[] row = vec(keys.get(i).getAsJsonArray());
                if (row.length < 2) throw new IllegalArgumentException("keys[" + i + "] must have at least [t, value]");
                rows.add(row);
            }
            Collections.sort(rows, new Comparator<float[]>() {
                @Override public int compare(float[] a, float[] b) { return Float.compare(a[0], b[0]); }
            });
            int dim = rows.get(0).length - 1;
            float[] t = new float[rows.size()];
            float[][] v = new float[rows.size()][dim];
            for (int i = 0; i < rows.size(); i++) {
                float[] row = rows.get(i);
                if (row.length - 1 != dim) throw new IllegalArgumentException("keys: every row must have the same number of values");
                t[i] = row[0];
                System.arraycopy(row, 1, v[i], 0, dim);
            }
            return new ValueSpec(dim, t, v, easing);
        }

        if (o.has("start")) {
            float[] s = asVec(o.get("start"));
            float[] en = o.has("end") ? asVec(o.get("end")) : s;
            if (s.length != en.length) throw new IllegalArgumentException("'start' and 'end' must have the same dimension");
            return new ValueSpec(s.length, new float[]{0f, 1f}, new float[][]{s, en}, easing);
        }
        throw new IllegalArgumentException("object without 'start' or 'keys'");
    }

    private static float[] asVec(JsonElement e) {
        if (e.isJsonPrimitive()) return new float[]{num(e)};
        if (e.isJsonArray()) return vec(e.getAsJsonArray());
        throw new IllegalArgumentException("expected a number or an array");
    }

    private static float[] vec(JsonArray a) {
        if (a.size() < 1 || a.size() > 5) throw new IllegalArgumentException("array with " + a.size() + " elements not supported");
        float[] r = new float[a.size()];
        for (int i = 0; i < r.length; i++) r[i] = num(a.get(i));
        return r;
    }

    private static float num(JsonElement e) {
        if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException("expected a number, found " + e);
        }
        return e.getAsFloat();
    }

    private static String easingNames() {
        StringBuilder sb = new StringBuilder();
        for (Easing e : Easing.values()) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(e.name());
        }
        return sb.toString();
    }
}
