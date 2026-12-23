package org.darkoro.zerosmod.vfx.client.vfx.component;

import com.google.gson.JsonObject;
import org.darkoro.zerosmod.vfx.client.render.RenderState;
import org.darkoro.zerosmod.vfx.client.render.pipeline.VFXRenderContext;
import org.darkoro.zerosmod.vfx.client.vfx.Easing;
import org.darkoro.zerosmod.vfx.client.vfx.JsonFields;
import org.darkoro.zerosmod.vfx.client.vfx.VFXComponent;
import org.darkoro.zerosmod.vfx.client.vfx.VFXInstance;
import org.darkoro.zerosmod.vfx.client.vfx.VFXMaterial;
import org.darkoro.zerosmod.vfx.client.vfx.ValueSpec;
import org.darkoro.zerosmod.vfx.client.vfx.particle.EmitterDef;
import org.darkoro.zerosmod.vfx.client.vfx.particle.ParticleRenderer;
import org.lwjgl.opengl.GL11;

import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Ribbon trail following the effect (or the entity/socket it is attached to): sword swings, projectiles, dashes.
 *
 * <pre>
 * { "type": "trail",
 *   "length": 12,                         // ticks of history (longer = longer trail)
 *   "width": 0.6,
 *   "widthOverLength": {"keys": [[0, 1], [1, 0]]},     // t = 0 at the head, 1 at the tail
 *   "color": [0.4, 0.8, 1.0], "intensity": 2.0,
 *   "colorOverLength": {"gradient": [[0, 1, 1, 1], [1, 0.3, 0.5, 1]]},
 *   "alphaOverLength": {"keys": [[0, 1], [1, 0]]},
 *   "offset": [0, 0.2, 0],                // trail point relative to the effect (rotates with it)
 *   "sprite": "spark",                    // cross-section profile: spark, soft, flame...
 *   "tint": "primary", "tintMix": 0.8,    // colour bound to an instance tint
 *   "resetDistance": 6,                   // a jump longer than this (teleport) restarts the trail
 *   "material": { "blend": "ADDITIVE", "glow": 1.5 } }
 * </pre>
 * When the effect finishes, the trail retracts into its last point over {@code length} ticks instead of vanishing.
 */
public class TrailComponent implements VFXComponent {

    private int length = 12;
    private float width = 0.5f;
    private ValueSpec widthOverLength = ValueSpec.keys(Easing.LINEAR, new float[]{0f, 1f}, new float[]{1f, 0f});
    private ValueSpec alphaOverLength = ValueSpec.keys(Easing.LINEAR, new float[]{0f, 1f}, new float[]{1f, 0f});
    private ValueSpec colorOverLength;
    private float[] color = {1f, 1f, 1f};
    private float intensity = 1.5f;
    private float[] offset = {0f, 0f, 0f};
    private float minDistance = 0.02f;
    private EmitterDef.Sprite sprite = EmitterDef.Sprite.SPARK;
    private final VFXMaterial material = new VFXMaterial(null, RenderState.BlendMode.ADDITIVE);

    private org.darkoro.zerosmod.vfx.client.vfx.VFXTint tint = org.darkoro.zerosmod.vfx.client.vfx.VFXTint.OFF;
    private float resetDistance = 0f;

    private static final class History {
        final double[] pts;
        int count;
        int head = -1;
        /** Ticks spent retracting after the effect finished. */
        int fadeTicks;

        History(int n) {
            pts = new double[n * 3];
        }
    }

    private final Map<VFXInstance, History> histories = new IdentityHashMap<>();

    public static TrailComponent parse(JsonObject o) {
        TrailComponent t = new TrailComponent();
        t.length = Math.max(2, Math.min(64, JsonFields.i(o, "length", 12)));
        t.width = JsonFields.f(o, "width", 0.5f);
        if (JsonFields.has(o, "widthOverLength")) t.widthOverLength = ValueSpec.parse(o.get("widthOverLength"));
        if (JsonFields.has(o, "alphaOverLength")) t.alphaOverLength = ValueSpec.parse(o.get("alphaOverLength"));
        if (JsonFields.has(o, "colorOverLength")) {
            JsonObject c = o.get("colorOverLength").isJsonObject() ? o.getAsJsonObject("colorOverLength") : null;
            if (c != null && c.has("gradient")) {
                JsonObject k = new JsonObject();
                k.add("keys", c.get("gradient"));
                t.colorOverLength = ValueSpec.parse(k);
            } else {
                t.colorOverLength = ValueSpec.parse(o.get("colorOverLength"));
            }
            if (t.colorOverLength.getDimension() < 3) throw new IllegalArgumentException("colorOverLength: 3 components needed");
        }
        t.color = JsonFields.vec3(o, "color", t.color);
        t.intensity = JsonFields.f(o, "intensity", t.intensity);
        t.offset = JsonFields.vec3(o, "offset", t.offset);
        t.minDistance = JsonFields.f(o, "minDistance", t.minDistance);
        t.resetDistance = Math.max(0f, JsonFields.f(o, "resetDistance", 0f));
        t.tint = org.darkoro.zerosmod.vfx.client.vfx.VFXTint.parse(o);
        String s = JsonFields.s(o, "sprite", "spark");
        try {
            t.sprite = EmitterDef.Sprite.valueOf(s.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("unknown sprite '" + s + "'");
        }
        t.material.read(JsonFields.obj(o, "material"));
        return t;
    }

    private void anchor(VFXInstance inst, float partial, double[] out) {
        float[] r = rotateOffset(inst, partial);
        out[0] = inst.getRenderX(partial) + r[0] * inst.getScaleModifier();
        out[1] = inst.getRenderY(partial) + r[1] * inst.getScaleModifier();
        out[2] = inst.getRenderZ(partial) + r[2] * inst.getScaleModifier();
    }

    /** Tick-time anchor: the logical position of the effect (identical to the render one at partial = 1). */
    private void tickAnchor(VFXInstance inst, double[] out) {
        float[] r = rotateOffset(inst, 1.0f);
        out[0] = inst.getCurrentX() + r[0] * inst.getScaleModifier();
        out[1] = inst.getCurrentY() + r[1] * inst.getScaleModifier();
        out[2] = inst.getCurrentZ() + r[2] * inst.getScaleModifier();
    }

    private float[] rotateOffset(VFXInstance inst, float partial) {
        if (offset[0] == 0f && offset[1] == 0f && offset[2] == 0f) return offset;
        return org.darkoro.zerosmod.vfx.client.vfx.particle.EmitterRuntime.rotate(offset[0], offset[1], offset[2],
            inst.getInterpolatedYaw(partial), inst.getInterpolatedPitch(partial), inst.getInterpolatedRoll(partial));
    }

    private final double[] tmp = new double[3];

    /**
     * Points of the ribbon, newest first, relative to the camera: the interpolated anchor, then the tick history.
     * The newest tick sample is where the effect will be at the end of this tick, i.e. ahead of the interpolated
     * anchor (by up to one tick of motion), so it is left out once there is older history: otherwise the ribbon
     * would fold forward and stick out in front of a fast projectile.
     *
     * @param hist  ring buffer {x, y, z} per sample, {@code head} the newest, {@code count} samples valid
     * @param out   receives the points (at least {@code (count + 1) * 3} floats)
     * @return number of points written
     */
    public static int polyline(double[] hist, int head, int count, int length, double ax, double ay, double az,
                        double camX, double camY, double camZ, float[] out) {
        out[0] = (float) (ax - camX);
        out[1] = (float) (ay - camY);
        out[2] = (float) (az - camZ);
        int n = 1;
        for (int k = count > 1 ? 1 : 0; k < count; k++) {
            int idx = ((head - k) % length + length) % length;
            out[n * 3] = (float) (hist[idx * 3] - camX);
            out[n * 3 + 1] = (float) (hist[idx * 3 + 1] - camY);
            out[n * 3 + 2] = (float) (hist[idx * 3 + 2] - camZ);
            n++;
        }
        return n;
    }

    @Override
    public void tick(VFXInstance instance) {
        History h = histories.get(instance);
        if (h == null) {
            h = new History(length);
            histories.put(instance, h);
        }
        tickAnchor(instance, tmp);
        if (instance.isLingering()) {
            // Retract: the head stays still, the history collapses onto it
            h.fadeTicks++;
        } else if (h.count > 0) {
            int b = h.head * 3;
            double dx = tmp[0] - h.pts[b], dy = tmp[1] - h.pts[b + 1], dz = tmp[2] - h.pts[b + 2];
            double d2 = dx * dx + dy * dy + dz * dz;
            if (resetDistance > 0f && d2 > resetDistance * resetDistance) {
                // Teleport or redirect: start over instead of drawing a streak across the world
                h.count = 0;
                h.head = -1;
            } else if (d2 < minDistance * minDistance) {
                return;
            }
        }
        h.head = (h.head + 1) % length;
        h.pts[h.head * 3] = tmp[0];
        h.pts[h.head * 3 + 1] = tmp[1];
        h.pts[h.head * 3 + 2] = tmp[2];
        if (h.count < length) h.count++;
    }

    @Override
    public boolean sharesRenderState() {
        return true;
    }

    @Override
    public void render(VFXInstance instance, float partialTicks, float progress) {
        History h = histories.get(instance);
        if (h == null || h.count < 1) return;
        float tr = color[0], tg = color[1], tb = color[2];
        if (tint.isActive()) {
            float[] rgb = {tr, tg, tb};
            tint.apply(instance, rgb);
            tr = rgb[0];
            tg = rgb[1];
            tb = rgb[2];
        }
        anchor(instance, partialTicks, tmp);
        float[] pts = new float[(h.count + 1) * 3];
        int n = polyline(h.pts, h.head, h.count, length, tmp[0], tmp[1], tmp[2],
            VFXRenderContext.camX, VFXRenderContext.camY, VFXRenderContext.camZ, pts);
        float[] widths = new float[n];
        float[] rgba = new float[n * 4];
        float scale = instance.getScaleModifier();
        for (int k = 0; k < n; k++) {
            float t = k / (float) (n - 1);
            widths[k] = width * 0.5f * scale * Math.max(0f, widthOverLength.eval1(t));
            float r = tr, g = tg, b = tb;
            if (colorOverLength != null) {
                float[] c = colorOverLength.eval(t);
                r *= c[0];
                g *= c[1];
                b *= c[2];
            }
            rgba[k * 4] = r * intensity;
            rgba[k * 4 + 1] = g * intensity;
            rgba[k * 4 + 2] = b * intensity;
            rgba[k * 4 + 3] = Math.max(0f, Math.min(1f, alphaOverLength.eval1(t)));
        }
        // The trail is in camera space: undo the effect transform applied by the pipeline
        GL11.glPopMatrix();
        GL11.glPushMatrix();
        float time = (instance.getAge() + partialTicks) * 0.05f;
        ParticleRenderer.drawRibbon(pts, n, widths, rgba, material, sprite, progress, time);
    }

    @Override
    public boolean keepsAlive(VFXInstance instance) {
        History h = histories.get(instance);
        return h != null && h.count > 1 && h.fadeTicks < length;
    }

    @Override
    public void onDeath(VFXInstance instance) {
        histories.remove(instance);
    }

    @Override
    public void onRemove(VFXInstance instance) {
        histories.remove(instance);
    }

    @Override
    public boolean isEmissive() {
        return material.glowWeight() > 0f;
    }

    @Override
    public float getGlowWeight() {
        return material.glowWeight();
    }

    @Override
    public RenderLayer getRenderLayer() {
        return material.layer();
    }

    @Override
    public boolean isGlowOnly() {
        return material.isGlowOnly();
    }
}
