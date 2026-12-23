package org.darkoro.zerosmod.vfx.client.render.pipeline;

import org.darkoro.zerosmod.vfx.client.VFXSettings;

import java.util.ArrayList;
import java.util.List;

/**
 * Volume-based post-processing: every effect can request, for the current frame, a screen "look"
 * (exposure flash, saturation, tint, contrast, chromatic aberration, vignette) with a weight and,
 * optionally, a world position with a radius of influence. Contributions are summed and
 * applied in the final composite, in a single pass, scaled by the "flashes" comfort setting.
 */
public final class VFXPostStack {

    private static final VFXPostStack INSTANCE = new VFXPostStack();

    public static VFXPostStack get() {
        return INSTANCE;
    }

    /** The resulting look of the frame, read by the composite shader. */
    public static final class Settings {
        public boolean active;
        public float exposure = 1f;
        public float saturation = 1f;
        public float tintR = 1f, tintG = 1f, tintB = 1f;
        public float vignette;
        public float chromatic;
        public float contrast;
        public float focusX = 0.5f, focusY = 0.5f;

        void reset() {
            active = false;
            exposure = 1f;
            saturation = 1f;
            tintR = tintG = tintB = 1f;
            vignette = 0f;
            chromatic = 0f;
            contrast = 0f;
            focusX = focusY = 0.5f;
        }
    }

    /** An effect's contribution for this frame. Every value is a "delta" from neutral. */
    public static final class Contribution {
        /** Exposure stops: +1 doubles the brightness, -1 halves it. */
        public float exposureStops;
        /** Saturation change: -1 black and white, +1 double. */
        public float saturation;
        public float tintR = 1f, tintG = 1f, tintB = 1f;
        public float vignette;
        public float chromatic;
        public float contrast;
        /** Weight 0..1 already including distance attenuation. */
        public float weight = 1f;
        /** Screen point (0..1) the aberration starts from, if known. */
        public float focusX = 0.5f, focusY = 0.5f;
        public boolean hasFocus;
        /** Flashes and the like are reduced by the comfort setting; vignette and tint are not. */
        public boolean comfortScaled = true;
    }

    private final List<Contribution> frame = new ArrayList<>();
    private final Settings settings = new Settings();

    private VFXPostStack() {}

    public synchronized void submit(Contribution c) {
        if (c != null && c.weight > 0.0001f) frame.add(c);
    }

    /** Combines the frame's contributions (and consumes them). */
    public synchronized Settings evaluate() {
        settings.reset();
        if (frame.isEmpty()) return settings;

        float stops = 0f, sat = 0f, contrast = 0f, chromatic = 0f, vignette = 0f;
        float tr = 1f, tg = 1f, tb = 1f;
        float focusWeight = 0f, fx = 0f, fy = 0f;
        for (Contribution c : frame) {
            float w = Math.max(0f, Math.min(1f, c.weight));
            float comfort = c.comfortScaled ? VFXSettings.flashScale : 1f;
            stops += c.exposureStops * w * comfort;
            sat += c.saturation * w;
            contrast += c.contrast * w * comfort;
            chromatic += c.chromatic * w * comfort;
            vignette = Math.max(vignette, c.vignette * w);
            tr *= 1f + (c.tintR - 1f) * w;
            tg *= 1f + (c.tintG - 1f) * w;
            tb *= 1f + (c.tintB - 1f) * w;
            if (c.hasFocus) {
                fx += c.focusX * w;
                fy += c.focusY * w;
                focusWeight += w;
            }
        }
        frame.clear();

        settings.active = true;
        settings.exposure = (float) Math.pow(2.0, Math.max(-6f, Math.min(6f, stops)));
        settings.saturation = Math.max(0f, 1f + sat);
        settings.contrast = Math.max(-0.9f, Math.min(2f, contrast));
        settings.chromatic = Math.max(0f, chromatic);
        settings.vignette = Math.min(1f, vignette);
        settings.tintR = tr;
        settings.tintG = tg;
        settings.tintB = tb;
        if (focusWeight > 0f) {
            settings.focusX = fx / focusWeight;
            settings.focusY = fy / focusWeight;
        }
        return settings;
    }

    public synchronized boolean hasPending() {
        return !frame.isEmpty();
    }
}
