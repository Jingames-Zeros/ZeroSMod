package org.darkoro.zerosmod.vfx.client;

/**
 * Client-side graphics settings of the VFX engine, filled from {@code config/zerosmod/vfx_client.cfg}
 * by {@link org.darkoro.zerosmod.config.ClientVFXConfig}.
 * Effects never read these settings directly: the engine applies them
 * (particle density, quality, bloom/flash/shake intensity), so a JSON effect
 * adapts by itself to the machine and to the player's preferences.
 * The defaults are usable without a file too (headless tests).
 */
public final class VFXSettings {

    public enum Quality {
        LOW, MEDIUM, HIGH, ULTRA;

        public static Quality parse(String s, Quality def) {
            if (s == null) return def;
            try {
                return valueOf(s.trim().toUpperCase());
            } catch (IllegalArgumentException e) {
                return def;
            }
        }
    }

    /** HDR pipeline: effects in a floating-point buffer composited onto the scene with tonemapping. */
    public static boolean hdrPipeline = true;
    public static boolean bloom = true;
    /** How much glow is added to the scene (1 = energy of the emissive material). */
    public static float bloomIntensity = 2.0f;
    /** Glow spread: 0 tight, 1 very wide. */
    public static float bloomScatter = 0.65f;
    /** Luminance from which emissive parts start to glow (soft threshold): 0 = everything glows. */
    public static float bloomThreshold = 0.5f;
    public static boolean distortion = true;
    public static boolean softParticles = true;
    public static Quality quality = Quality.HIGH;
    /** Multiplier of the number of spawned particles (0.1 - 2). */
    public static float particleDensity = 1.0f;

    /** Master switch for camera shake (trauma and directional punches); false disables it globally. */
    public static boolean cameraShake = true;
    public static float shakeScale = 1.0f;
    public static float flashScale = 1.0f;
    public static float fovKickScale = 1.0f;
    /** Golden afterimages behind the local player while sprinting (off by default; effects can still force them). */
    public static boolean sprintAfterimages = false;

    /** Composite debug view (not saved): 0 normal, 1 glow, 2 distortion, 3 coverage. */
    public static int debugView = Integer.getInteger("zerosmod.vfx.debugView", 0);

    private VFXSettings() {}

    /** Camera shake multiplier actually applied: 0 when shake is disabled. */
    public static float effectiveShake() {
        return cameraShake ? shakeScale : 0.0f;
    }

    /** Does the current quality level meet the required minimum? */
    public static boolean meets(Quality minimum) {
        return minimum == null || quality.ordinal() >= minimum.ordinal();
    }

    /** Effective density factor: at LOW optional components are halved. */
    public static float densityFor(boolean optional) {
        float d = particleDensity;
        if (optional && quality == Quality.LOW) d *= 0.5f;
        return d;
    }
}
