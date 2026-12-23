package org.darkoro.zerosmod.vfx.client.vfx;

/**
 * Decorator limiting a component to a time window of the effect.
 * The inner component receives a progress remapped to 0..1 inside the window.
 * Enabled by the optional <code>startTick</code> / <code>endTick</code> fields of any component.
 */
public class TimedComponent implements VFXComponent {

    private final VFXComponent inner;
    private final int startTick;
    private final int endTick; // < 0: until the end of the effect

    public TimedComponent(VFXComponent inner, int startTick, int endTick) {
        this.inner = inner;
        this.startTick = Math.max(0, startTick);
        this.endTick = endTick;
    }

    private boolean isActive(VFXInstance instance, float partialTicks) {
        float age = instance.getAge() + partialTicks;
        if (age < startTick) return false;
        return endTick < 0 || age <= endTick;
    }

    private float localProgress(VFXInstance instance, float partialTicks, float globalProgress) {
        int end = endTick >= 0 ? endTick : instance.getMaxAge();
        float span = end - startTick;
        if (span <= 0f) return globalProgress;
        float age = instance.getAge() + partialTicks;
        return Math.max(0f, Math.min(1f, (age - startTick) / span));
    }

    @Override
    public void tick(VFXInstance instance) {
        if (isActive(instance, 0f)) inner.tick(instance);
    }

    @Override
    public void render(VFXInstance instance, float partialTicks, float progress) {
        if (isActive(instance, partialTicks)) {
            inner.render(instance, partialTicks, localProgress(instance, partialTicks, progress));
        }
    }

    @Override
    public void onDeath(VFXInstance instance) {
        inner.onDeath(instance);
    }

    @Override
    public void onRemove(VFXInstance instance) {
        inner.onRemove(instance);
    }

    @Override
    public boolean isEmissive() {
        return inner.isEmissive();
    }

    @Override
    public float getGlowWeight() {
        return inner.getGlowWeight();
    }

    @Override
    public RenderLayer getRenderLayer() {
        return inner.getRenderLayer();
    }

    @Override
    public boolean isStateful() {
        return inner.isStateful();
    }

    @Override
    public boolean sharesRenderState() {
        return inner.sharesRenderState();
    }

    @Override
    public boolean isGlowOnly() {
        return inner.isGlowOnly();
    }

    @Override
    public boolean keepsAlive(VFXInstance instance) {
        return inner.keepsAlive(instance);
    }

    public VFXComponent getInner() {
        return inner;
    }

    public int getStartTick() {
        return startTick;
    }

    public int getEndTick() {
        return endTick;
    }
}
