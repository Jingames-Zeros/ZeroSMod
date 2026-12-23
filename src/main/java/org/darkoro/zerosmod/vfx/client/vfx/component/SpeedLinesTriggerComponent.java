package org.darkoro.zerosmod.vfx.client.vfx.component;

import org.darkoro.zerosmod.vfx.client.render.SpeedLinesRenderer;
import org.darkoro.zerosmod.vfx.client.vfx.VFXComponent;
import org.darkoro.zerosmod.vfx.client.vfx.VFXInstance;

/**
 * Component enabling full-screen manga kinetic lines during a VFX instance.
 */
public class SpeedLinesTriggerComponent implements VFXComponent {
    private final float intensity;
    private final float[] color;

    public SpeedLinesTriggerComponent(float intensity, float r, float g, float b) {
        this.intensity = intensity;
        this.color = new float[]{r, g, b};
    }

    @Override
    public void tick(VFXInstance instance) {
        if (!instance.isDead()) {
            SpeedLinesRenderer.getInstance().setIntensity(intensity);
            SpeedLinesRenderer.getInstance().setColor(color[0], color[1], color[2]);
        }
    }

    @Override
    public void render(VFXInstance instance, float partialTicks, float progress) {
    }
}
