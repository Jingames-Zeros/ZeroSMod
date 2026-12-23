package org.darkoro.zerosmod.vfx.client.vfx.component;

import org.darkoro.zerosmod.vfx.client.render.GhostTrailRenderer;
import org.darkoro.zerosmod.vfx.client.vfx.VFXComponent;
import org.darkoro.zerosmod.vfx.client.vfx.VFXInstance;

/**
 * Component forcing the Zanzoken effect (afterimages) during a dash or ki charge.
 */
public class ZanzokenComponent implements VFXComponent {

    @Override
    public void tick(VFXInstance instance) {
        if (!instance.isDead()) {
            GhostTrailRenderer.getInstance().setForceZanzoken(true);
        } else {
            GhostTrailRenderer.getInstance().setForceZanzoken(false);
        }
    }

    @Override
    public void render(VFXInstance instance, float partialTicks, float progress) {
    }
}
