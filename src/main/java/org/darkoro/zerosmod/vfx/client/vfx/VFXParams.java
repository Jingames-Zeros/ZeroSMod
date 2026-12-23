package org.darkoro.zerosmod.vfx.client.vfx;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Per-instance numeric inputs readable by expressions (for example {@code "0.14 * lenN"} or
 * {@code "0.9 * vis * (0.85 + 0.15 * sin(age * 0.9))"}).
 * <p>
 * A global registry maps variable names to slots. Every {@link VFXInstance} keeps a {@code float[]} of values
 * (zero by default) and makes it {@link #CURRENT} while its components tick or render, so a compiled
 * {@link Expression} reads the value of the instance being drawn without any extra argument.
 * Everything runs on the client thread; the server only compiles expressions to validate them.
 * <p>
 * Built-in variables (fixed slots): {@code len}, {@code lenN}, {@code size}, {@code charge}, {@code shrink},
 * {@code wave}, {@code age}, {@code speed}, {@code vis}, {@code destroyer}, {@code power}, {@code seed},
 * {@code capture}, {@code solid}, {@code life}.
 * Mods can {@link #register(String)} more names before their effects are compiled.
 */
public final class VFXParams {

    /** Length of a beam in blocks. */
    public static final int LEN = 0;
    /** Beam length divided by the instance size ({@code len / size}): lets a tube scaled by size cover the beam. */
    public static final int LEN_N = 1;
    /** Instance size (the scale modifier). */
    public static final int SIZE = 2;
    /** Charge progress 0..1. */
    public static final int CHARGE = 3;
    /** 1 while the source retracts or fades, else 0. */
    public static final int SHRINK = 4;
    /** Retraction factor 1..0 (1 = full length). */
    public static final int WAVE = 5;
    /** Age of the source in ticks (with partial ticks while rendering). */
    public static final int AGE = 6;
    /** Speed of the source in blocks per second. */
    public static final int SPEED = 7;
    /** Visibility multiplier chosen by the player for the source (0..1). */
    public static final int VIS = 8;
    /** 1 for destroyer (God of Destruction) sources, else 0. */
    public static final int DESTROYER = 9;
    /** Free value for the source's power. */
    public static final int POWER = 10;
    /** Stable random value 0..1 per source. */
    public static final int SEED = 11;
    /** Always 0: the glow capture it reported was removed (kept so effects that read it still load). */
    public static final int CAPTURE = 12;
    /**
     * 1 when the source draws itself as a solid model that hides what is inside it (DBC's 3D style), 0 for flat
     * drawings: lets an effect push its core toward the camera only when it would otherwise be hidden.
     */
    public static final int SOLID = 13;
    /** Expected life of the source in ticks (for example DBC's explosion technique), 0 when unknown. */
    public static final int LIFE = 14;
    /** Smooth fade-out multiplier (1 while alive, ramps 1..0 over blueprint.fadeOutTicks when finishing). */
    public static final int FADE = 15;

    private static final List<String> NAMES = new ArrayList<>(Arrays.asList(
        "len", "lenN", "size", "charge", "shrink", "wave", "age", "speed", "vis", "destroyer", "power", "seed",
        "capture", "solid", "life", "fade"));

    private static final float[] NONE = new float[0];

    /** Values of the instance currently ticking or rendering; never null. */
    private static float[] current = NONE;

    private VFXParams() {}

    /**
     * Registers an extra variable name (letters, digits and underscores, not {@code p}, {@code t} or {@code pi}).
     *
     * @return the slot of the name (the existing one if it was already registered)
     */
    public static synchronized int register(String name) {
        if (name == null || !name.matches("[A-Za-z_][A-Za-z0-9_]*")) {
            throw new IllegalArgumentException("invalid variable name '" + name + "'");
        }
        if (name.equals("p") || name.equals("t") || name.equals("pi")) {
            throw new IllegalArgumentException("'" + name + "' is reserved");
        }
        int existing = NAMES.indexOf(name);
        if (existing >= 0) return existing;
        NAMES.add(name);
        return NAMES.size() - 1;
    }

    /** Slot of a registered name, or -1. */
    public static synchronized int slot(String name) {
        return NAMES.indexOf(name);
    }

    public static synchronized int count() {
        return NAMES.size();
    }

    public static synchronized List<String> names() {
        return new ArrayList<>(NAMES);
    }

    /** Value of a slot for the current instance (1 for unset fade, 0 for other unset slots). */
    public static float read(int slot) {
        float[] c = current;
        if (slot < c.length) return c[slot];
        return slot == FADE ? 1f : 0f;
    }

    /**
     * Makes the given values current and returns the previous ones (restore them in a {@code finally}).
     * A null array means "every variable is 0".
     */
    public static float[] swap(float[] values) {
        float[] previous = current;
        current = values == null ? NONE : values;
        return previous;
    }
}
