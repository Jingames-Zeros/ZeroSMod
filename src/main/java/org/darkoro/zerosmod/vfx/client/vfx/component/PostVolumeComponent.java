package org.darkoro.zerosmod.vfx.client.vfx.component;

import com.google.gson.JsonObject;
import org.darkoro.zerosmod.vfx.client.render.pipeline.VFXPostStack;
import org.darkoro.zerosmod.vfx.client.render.pipeline.VFXRenderContext;
import org.darkoro.zerosmod.vfx.client.vfx.JsonFields;
import org.darkoro.zerosmod.vfx.client.vfx.VFXComponent;
import org.darkoro.zerosmod.vfx.client.vfx.VFXInstance;
import org.darkoro.zerosmod.vfx.client.vfx.ValueSpec;

/**
 * "Post volume": changes the screen look while the effect is near the camera, without drawing anything.
 * Every field is a {@link ValueSpec} over the component progress:
 *
 * <pre>
 * { "type": "post",
 *   "exposure":   {"keys": [[0, 2.5], [0.15, 0]]},   // stops: +1 doubles the light (flash)
 *   "saturation": -0.6,                           // -1 black and white, +1 double colours
 *   "contrast":   0.3,
 *   "tint":       [1.0, 0.85, 0.7],
 *   "chromatic":  {"start": 3, "end": 0},         // aberration around the effect's point
 *   "vignette":   0.5,
 *   "weight":     1.0,                            // overall weight (animatable too)
 *   "radius": 24, "falloff": 16 }                 // full within radius, fades over the next falloff blocks
 * </pre>
 * Flash, contrast and aberration honour the "flashes" comfort setting.
 */
public class PostVolumeComponent implements VFXComponent, VFXComponent.TimeWindowAware {

    private ValueSpec exposure, saturation, contrast, tint, chromatic, vignette, weight;
    private float radius = 32f;
    private float falloff = 16f;
    private boolean comfort = true;
    private int startTick = 0;
    private int endTick = -1;
    private final float[] screen = new float[2];

    public static PostVolumeComponent parse(JsonObject o) {
        PostVolumeComponent c = new PostVolumeComponent();
        c.exposure = spec(o, "exposure");
        c.saturation = spec(o, "saturation");
        c.contrast = spec(o, "contrast");
        c.tint = spec(o, "tint");
        c.chromatic = spec(o, "chromatic");
        c.vignette = spec(o, "vignette");
        c.weight = spec(o, "weight");
        c.radius = JsonFields.f(o, "radius", 32f);
        c.falloff = Math.max(0.001f, JsonFields.f(o, "falloff", 16f));
        c.comfort = JsonFields.b(o, "comfort", true);
        if (c.tint != null && c.tint.getDimension() < 3) {
            throw new IllegalArgumentException("'tint' must have 3 components (r, g, b)");
        }
        return c;
    }

    private static ValueSpec spec(JsonObject o, String name) {
        return JsonFields.has(o, name) ? ValueSpec.parse(o.get(name)) : null;
    }

    @Override
    public void setTimeWindow(int startTick, int endTick) {
        this.startTick = Math.max(0, startTick);
        this.endTick = endTick;
    }

    @Override
    public void tick(VFXInstance instance) {
    }

    @Override
    public void render(VFXInstance instance, float partialTicks, float progress) {
        float age = instance.getAge() + partialTicks;
        if (age < startTick || (endTick >= 0 && age > endTick)) return;
        int end = endTick >= 0 ? endTick : instance.getMaxAge();
        float p = end > startTick ? Math.max(0f, Math.min(1f, (age - startTick) / (end - startTick))) : progress;

        double dx = instance.getRenderX(partialTicks) - VFXRenderContext.camX;
        double dy = instance.getRenderY(partialTicks) - VFXRenderContext.camY;
        double dz = instance.getRenderZ(partialTicks) - VFXRenderContext.camZ;
        float dist = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        float scale = instance.getScaleModifier();
        float r = radius * scale;
        float distWeight = dist <= r ? 1f : Math.max(0f, 1f - (dist - r) / (falloff * scale));
        float w = distWeight * (weight != null ? weight.eval1(p) : 1f);
        if (w <= 0.001f) return;

        VFXPostStack.Contribution c = new VFXPostStack.Contribution();
        c.weight = w;
        c.comfortScaled = comfort;
        if (exposure != null) c.exposureStops = exposure.eval1(p);
        if (saturation != null) c.saturation = saturation.eval1(p);
        if (contrast != null) c.contrast = contrast.eval1(p);
        if (chromatic != null) c.chromatic = chromatic.eval1(p);
        if (vignette != null) c.vignette = vignette.eval1(p);
        if (tint != null) {
            float[] t = tint.eval(p);
            c.tintR = t[0];
            c.tintG = t[1];
            c.tintB = t[2];
        }
        if (VFXRenderContext.projectToScreen(dx, dy, dz, screen)) {
            c.focusX = Math.max(0f, Math.min(1f, screen[0]));
            c.focusY = Math.max(0f, Math.min(1f, screen[1]));
            c.hasFocus = true;
        }
        VFXPostStack.get().submit(c);
    }

    @Override
    public float getGlowWeight() {
        return 0f;
    }
}
