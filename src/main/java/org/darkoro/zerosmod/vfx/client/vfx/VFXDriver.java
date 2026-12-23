package org.darkoro.zerosmod.vfx.client.vfx;

/**
 * Drives an instance from outside the engine: pose, visibility, {@link VFXParams variables} and tints follow a
 * source the engine does not know (for example an attack entity of another mod).
 * <p>
 * Called once per tick before the components tick ({@code frame = false}, {@code partialTicks = 1}) and once per
 * frame before the pipeline collects the instance ({@code frame = true}). A driver typically writes
 * {@link VFXInstance#setTickPose} in the tick call and {@link VFXInstance#setFramePose} plus
 * {@link VFXInstance#setVisible} in the frame call.
 */
public interface VFXDriver {

    /**
     * @return false when the source is gone: on a tick call the instance then {@link VFXInstance#finish() finishes}
     *         (particles and trails complete their life); on a frame call the return value is ignored
     */
    boolean update(VFXInstance instance, float partialTicks, boolean frame);
}
