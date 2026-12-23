package org.darkoro.zerosmod.vfx.client.vfx.component;

import com.google.gson.JsonObject;
import org.darkoro.zerosmod.vfx.client.VFXSettings;
import org.darkoro.zerosmod.vfx.client.vfx.VFXComponent;
import org.darkoro.zerosmod.vfx.client.vfx.VFXInstance;
import org.darkoro.zerosmod.vfx.client.vfx.particle.EmitterDef;
import org.darkoro.zerosmod.vfx.client.vfx.particle.EmitterRuntime;
import org.darkoro.zerosmod.vfx.client.vfx.particle.ParticleRenderer;

import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Modular particle emitter (JSON type "emitter" / "particles"): rate or burst spawning, shape,
 * behaviour stack (gravity, vortices, turbulence, world collisions...), curves over life, events that
 * spawn child emitters, billboard/stretched/trail/horizontal/mesh rendering with a material.
 * State is per effect instance; when the effect ends, live particles complete their life.
 */
public class EmitterComponent implements VFXComponent, VFXComponent.TimeWindowAware {

    private final EmitterDef def;
    private int startTick = 0;
    private int endTick = -1;
    private final Map<VFXInstance, EmitterRuntime> runtimes = new IdentityHashMap<>();

    public EmitterComponent(EmitterDef def) {
        this.def = def;
    }

    public static EmitterComponent parse(JsonObject o, String path) {
        return new EmitterComponent(EmitterDef.parse(o, path));
    }

    public EmitterDef getDef() {
        return def;
    }

    @Override
    public void setTimeWindow(int startTick, int endTick) {
        this.startTick = Math.max(0, startTick);
        this.endTick = endTick;
    }

    private boolean enabled() {
        return def.minQuality == null || VFXSettings.meets(def.minQuality);
    }

    private EmitterRuntime runtime(VFXInstance instance) {
        EmitterRuntime rt = runtimes.get(instance);
        if (rt == null) {
            long seed = instance.getSequence() * 0x9E3779B97F4A7C15L + System.identityHashCode(this);
            rt = new EmitterRuntime(def, seed);
            runtimes.put(instance, rt);
        }
        return rt;
    }

    /** Progress inside the component window (0..1). */
    private float localProgress(VFXInstance instance) {
        int end = endTick >= 0 ? endTick : instance.getMaxAge();
        float span = end - startTick;
        if (span <= 0f) return 0f;
        return Math.max(0f, Math.min(1f, (instance.getAge() - startTick) / span));
    }

    @Override
    public void tick(VFXInstance instance) {
        if (!enabled()) return;
        int age = instance.getAge();
        if (age < startTick && !runtimes.containsKey(instance)) return;

        EmitterRuntime rt = runtime(instance);
        rt.setTints(instance.getTint(0), instance.getTint(1), instance.getTint(2));
        rt.setTransform(instance.getCurrentX(), instance.getCurrentY(), instance.getCurrentZ(),
            instance.getYaw(), instance.getPitch(), instance.getRoll(), instance.getScaleModifier(),
            instance.getMotionX(), instance.getMotionY(), instance.getMotionZ());

        boolean inWindow = age >= startTick && (endTick < 0 || age <= endTick);
        boolean spawning = inWindow && !instance.isLingering() && !instance.isFadingOut();
        rt.tick(instance.getWorld(), localProgress(instance), spawning);
    }

    @Override
    public boolean sharesRenderState() {
        return true;
    }

    @Override
    public void render(VFXInstance instance, float partialTicks, float progress) {
        if (!enabled()) return;
        EmitterRuntime rt = runtimes.get(instance);
        if (rt == null || rt.totalParticles() == 0) return;
        float time = (instance.getAge() + partialTicks) * 0.05f;
        ParticleRenderer.render(rt, instance.getRenderX(partialTicks), instance.getRenderY(partialTicks),
            instance.getRenderZ(partialTicks), instance.getInterpolatedYaw(partialTicks),
            instance.getInterpolatedPitch(partialTicks), instance.getInterpolatedRoll(partialTicks),
            partialTicks, time, localProgress(instance), instance.getWorld());
    }

    @Override
    public boolean keepsAlive(VFXInstance instance) {
        EmitterRuntime rt = runtimes.get(instance);
        return rt != null && rt.isAlive();
    }

    @Override
    public void onDeath(VFXInstance instance) {
        runtimes.remove(instance);
    }

    @Override
    public void onRemove(VFXInstance instance) {
        runtimes.remove(instance);
    }

    @Override
    public boolean isEmissive() {
        return def.material.glowWeight() > 0f;
    }

    @Override
    public float getGlowWeight() {
        return def.material.glowWeight();
    }

    @Override
    public RenderLayer getRenderLayer() {
        return def.material.layer();
    }

    @Override
    public boolean isGlowOnly() {
        return def.material.isGlowOnly();
    }

    /** Live particles (children included) for the instance, useful for diagnostics and tests. */
    public int getParticleCount(VFXInstance instance) {
        EmitterRuntime rt = runtimes.get(instance);
        return rt == null ? 0 : rt.totalParticles();
    }
}
