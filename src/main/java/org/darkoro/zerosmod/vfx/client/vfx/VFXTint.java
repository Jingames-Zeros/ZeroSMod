package org.darkoro.zerosmod.vfx.client.vfx;

import com.google.gson.JsonObject;

/**
 * Colour binding of a component to one of the instance tints ({@code "tint"} / {@code "tintMix"} in JSON).
 * <p>
 * An instance can carry up to three tints ({@link VFXInstance#setTint}): {@code primary}, {@code secondary} and
 * {@code accent}. A component with {@code "tint": "primary"} mixes its authored colour towards that tint:
 * {@code rgb = mix(authored, tint, tintMix)}. White-hot cores keep a white colour with a small {@code tintMix}.
 * Without the tint on the instance the authored colour is used unchanged.
 */
public final class VFXTint {

    public static final int NONE = -1;
    public static final int PRIMARY = 0;
    public static final int SECONDARY = 1;
    public static final int ACCENT = 2;
    public static final int COUNT = 3;

    /** Slot used by the component, or {@link #NONE}. */
    public final int slot;
    /** 0 = authored colour, 1 = instance tint. */
    public final float mix;

    public static final VFXTint OFF = new VFXTint(NONE, 1f);

    public VFXTint(int slot, float mix) {
        this.slot = slot;
        this.mix = Math.max(0f, Math.min(1f, mix));
    }

    /** Slot for a name ("primary", "secondary", "accent", "none"); unknown names throw. */
    public static int parseSlot(String name) {
        if (name == null) return NONE;
        switch (name.trim().toLowerCase()) {
            case "primary": return PRIMARY;
            case "secondary": return SECONDARY;
            case "accent": return ACCENT;
            case "none":
            case "": return NONE;
            default: throw new IllegalArgumentException("unknown tint '" + name + "' (primary, secondary, accent or none)");
        }
    }

    public static String slotName(int slot) {
        switch (slot) {
            case PRIMARY: return "primary";
            case SECONDARY: return "secondary";
            case ACCENT: return "accent";
            default: return "none";
        }
    }

    /** Reads {@code "tint"} and {@code "tintMix"} of a component; {@link #OFF} when absent. */
    public static VFXTint parse(JsonObject o) {
        if (o == null || !o.has("tint") || !o.get("tint").isJsonPrimitive()) return OFF;
        int slot = parseSlot(o.get("tint").getAsString());
        if (slot == NONE) return OFF;
        float mix = o.has("tintMix") ? o.get("tintMix").getAsFloat() : 1f;
        return new VFXTint(slot, mix);
    }

    public boolean isActive() {
        return slot != NONE && mix > 0f;
    }

    /**
     * Mixes {@code rgb} (in place, 3 components) towards the instance tint of this slot.
     * Does nothing when the component is not bound or the instance has no such tint.
     */
    public void apply(VFXInstance instance, float[] rgb) {
        if (slot == NONE || instance == null) return;
        float[] tint = instance.getTint(slot);
        if (tint == null) return;
        mixInto(rgb, tint, mix);
    }

    /** {@code rgb = rgb + (tint - rgb) * mix}, in place. */
    public static void mixInto(float[] rgb, float[] tint, float mix) {
        rgb[0] += (tint[0] - rgb[0]) * mix;
        rgb[1] += (tint[1] - rgb[1]) * mix;
        rgb[2] += (tint[2] - rgb[2]) * mix;
    }
}
