package org.darkoro.zerosmod.vfx.client.vfx;

/**
 * Base interface of every visual module that makes up a VFX
 * (e.g. 3D shell, particle emitter, shockwave ring, beam).
 */
public interface VFXComponent {

    /**
     * Render layer: decides in which order the engine draws the components of every visible effect.
     * <ul>
     *   <li>OPAQUE: writes depth, drawn first.</li>
     *   <li>SCENE_EFFECT: redraws a copy of the scene (legacy refraction), before translucents.</li>
     *   <li>TRANSLUCENT: translucent and additive, sorted farthest to nearest across all effects.</li>
     *   <li>DISTORTION: writes only the air offset, applied once in the composite.</li>
     * </ul>
     */
    enum RenderLayer {
        OPAQUE, SCENE_EFFECT, TRANSLUCENT, DISTORTION
    }

    /**
     * Called every logic tick (20 times per second).
     */
    void tick(VFXInstance instance);

    /**
     * Called during rendering (every frame).
     * @param instance The active effect instance
     * @param partialTicks Partial tick for smooth interpolation between ticks
     * @param progress Normalised time progress from 0.0f (start) to 1.0f (end)
     */
    void render(VFXInstance instance, float partialTicks, float progress);

    /**
     * Called when the effect reaches the natural end of its life cycle.
     */
    default void onDeath(VFXInstance instance) {}

    /**
     * Called when the effect is forcibly removed from the world.
     */
    default void onRemove(VFXInstance instance) {}

    /**
     * Whether the component emits visible light (bloom source).
     */
    default boolean isEmissive() {
        return false;
    }

    /**
     * How much of the component colour ends up in the glow (0 = none).
     * A non-emissive component with weight 0 darkens the glow behind it.
     */
    default float getGlowWeight() {
        return isEmissive() ? 1.0f : 0.0f;
    }

    default RenderLayer getRenderLayer() {
        return RenderLayer.TRANSLUCENT;
    }

    /**
     * True when the component writes only the glow (bloom source) and leaves the colour image untouched
     * ({@code "material": {"glowOnly": true}}). Such components are skipped without the HDR pipeline.
     */
    default boolean isGlowOnly() {
        return false;
    }

    /**
     * True if the component keeps state between ticks (particles, arcs, debris...).
     * Every instance of an effect then gets its own copy of the component.
     */
    default boolean isStateful() {
        return false;
    }

    /**
     * True if the component can be drawn in a run that saves the GL state only once
     * ({@link org.darkoro.zerosmod.vfx.client.render.RenderState#beginShared()}). It must draw only inside one
     * {@code RenderState.begin}/{@code end}, bind the program it needs (or none) before drawing, set texture
     * coordinates and colour itself, and leave texture units 1 and 2 bound. The default is the safe one: a full
     * save and restore around the component.
     */
    default boolean sharesRenderState() {
        return false;
    }

    /**
     * True while the component still has something to show after the effect ends
     * (particles still alive): the instance then "lingers" until it runs out, without spawning new ones.
     */
    default boolean keepsAlive(VFXInstance instance) {
        return false;
    }

    /**
     * Components that handle the startTick/endTick window themselves (e.g. emitters, which stop
     * spawning but let their particles live). The others are wrapped in {@link TimedComponent}.
     */
    interface TimeWindowAware {
        void setTimeWindow(int startTick, int endTick);
    }
}
