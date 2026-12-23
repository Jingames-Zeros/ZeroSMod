package org.darkoro.zerosmod.vfx.client.vfx.component;

import org.darkoro.zerosmod.vfx.client.render.ImpactFrameManager;
import org.darkoro.zerosmod.vfx.client.vfx.VFXComponent;
import org.darkoro.zerosmod.vfx.client.vfx.VFXInstance;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;

/**
 * Component that triggers an impact frame when an attack detonates
 * or an energy blast is released (binary B&W flash, inverted, Hakai, focus lines, star or anime sequence).
 */
public class ImpactFrameTriggerComponent implements VFXComponent {
    private ImpactFrameManager.Type type = ImpactFrameManager.Type.MANGA_BW;
    private int durationTicks = 2;
    private int triggerTick = 1;
    private boolean sequence = false;
    private float focusX = 0.5f;
    private float focusY = 0.5f;
    private boolean autoProjectFocus = true;

    public ImpactFrameTriggerComponent(ImpactFrameManager.Type type, int durationTicks) {
        this(type, durationTicks, 1);
    }

    public ImpactFrameTriggerComponent(ImpactFrameManager.Type type, int durationTicks, int triggerTick) {
        this.type = (type != null) ? type : ImpactFrameManager.Type.MANGA_BW;
        this.durationTicks = Math.max(1, durationTicks);
        this.triggerTick = Math.max(0, triggerTick);
    }

    public ImpactFrameManager.Type getType() {
        return type;
    }

    public ImpactFrameTriggerComponent setType(ImpactFrameManager.Type type) {
        this.type = (type != null) ? type : ImpactFrameManager.Type.MANGA_BW;
        return this;
    }

    public int getDurationTicks() {
        return durationTicks;
    }

    public ImpactFrameTriggerComponent setDurationTicks(int durationTicks) {
        this.durationTicks = Math.max(1, durationTicks);
        return this;
    }

    public int getTriggerTick() {
        return triggerTick;
    }

    public ImpactFrameTriggerComponent setTriggerTick(int triggerTick) {
        this.triggerTick = Math.max(0, triggerTick);
        return this;
    }

    public boolean isSequence() {
        return sequence;
    }

    public ImpactFrameTriggerComponent setSequence(boolean sequence) {
        this.sequence = sequence;
        return this;
    }

    public ImpactFrameTriggerComponent setFocus(float focusX, float focusY) {
        this.focusX = focusX;
        this.focusY = focusY;
        this.autoProjectFocus = false;
        return this;
    }

    public ImpactFrameTriggerComponent setAutoProjectFocus(boolean autoProject) {
        this.autoProjectFocus = autoProject;
        return this;
    }

    /** Custom beat sequence (replaces the "sequence" preset). */
    private java.util.List<ImpactFrameManager.Beat> beats;
    /** Beyond this distance from the camera the impact frame does not trigger (0 = always). */
    private float maxDistance = 0f;

    public ImpactFrameTriggerComponent setBeats(java.util.List<ImpactFrameManager.Beat> beats) {
        this.beats = beats;
        return this;
    }

    public java.util.List<ImpactFrameManager.Beat> getBeats() {
        return beats;
    }

    public ImpactFrameTriggerComponent setMaxDistance(float maxDistance) {
        this.maxDistance = maxDistance;
        return this;
    }

    @Override
    public void tick(VFXInstance instance) {
        int age = instance.getAge();
        int dur = instance.getMaxAge();
        int effectiveAge = (instance.isLooping() && dur > 0) ? ((age - 1) % dur) + 1 : age;
        int effectiveTrigger = Math.max(1, triggerTick);

        if (effectiveAge == effectiveTrigger) {
            // Comfort: flashes disabled by the player, or effect too far away to fill the screen
            if (org.darkoro.zerosmod.vfx.client.VFXSettings.flashScale < 0.05f) return;
            double ddx = instance.getCurrentX() - org.darkoro.zerosmod.vfx.client.render.pipeline.VFXRenderContext.camX;
            double ddy = instance.getCurrentY() - org.darkoro.zerosmod.vfx.client.render.pipeline.VFXRenderContext.camY;
            double ddz = instance.getCurrentZ() - org.darkoro.zerosmod.vfx.client.render.pipeline.VFXRenderContext.camZ;
            if (maxDistance > 0f && ddx * ddx + ddy * ddy + ddz * ddz > (double) maxDistance * maxDistance) return;

            float fx = focusX;
            float fy = focusY;
            float[] projected = new float[2];

            // Exact projection with the frame matrices (UV with the origin bottom-left, like the shader)
            if (autoProjectFocus && org.darkoro.zerosmod.vfx.client.render.pipeline.VFXRenderContext.projectToScreen(ddx, ddy, ddz, projected)) {
                fx = Math.max(0.05f, Math.min(0.95f, projected[0]));
                fy = Math.max(0.05f, Math.min(0.95f, projected[1]));
            } else if (autoProjectFocus) {
                try {
                    Minecraft mc = Minecraft.getMinecraft();
                    if (mc != null && mc.renderViewEntity != null) {
                        Entity view = mc.renderViewEntity;
                        double dx = instance.getCurrentX() - view.posX;
                        double dy = instance.getCurrentY() - (view.posY + view.getEyeHeight());
                        double dz = instance.getCurrentZ() - view.posZ;
                        double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
                        if (dist > 0.05) {
                            float yawRad = (float) Math.toRadians(view.rotationYaw);
                            float pitchRad = (float) Math.toRadians(view.rotationPitch);

                            float cosYaw = (float) Math.cos(yawRad);
                            float sinYaw = (float) Math.sin(yawRad);
                            float cosPitch = (float) Math.cos(pitchRad);
                            float sinPitch = (float) Math.sin(pitchRad);

                            // Camera forward look vector (Minecraft: yaw 0 = +Z, yaw 90 = -X)
                            float fxForward = -sinYaw * cosPitch;
                            float fyForward = -sinPitch;
                            float fzForward = cosYaw * cosPitch;

                            // Camera right vector
                            float rxRight = cosYaw;
                            float rzRight = sinYaw;

                            // Camera up vector
                            float uxUp = -sinYaw * -sinPitch;
                            float uyUp = cosPitch;
                            float uzUp = cosYaw * -sinPitch;

                            double fDist = dx * fxForward + dy * fyForward + dz * fzForward;
                            double rDist = dx * rxRight + dz * rzRight;
                            double uDist = dx * uxUp + dy * uyUp + dz * uzUp;

                            if (fDist > 0.1) {
                                float projX = 0.5f + (float) (rDist / (fDist * 1.5)) * 0.5f;
                                float projY = 0.5f - (float) (uDist / (fDist * 1.5)) * 0.5f;
                                fx = Math.max(0.05f, Math.min(0.95f, projX));
                                fy = Math.max(0.05f, Math.min(0.95f, projY));
                            }
                        }
                    }
                } catch (Throwable ignored) {
                }
            }

            if (beats != null && !beats.isEmpty()) {
                ImpactFrameManager.getInstance().triggerSequence(beats, fx, fy);
            } else if (sequence) {
                ImpactFrameManager.getInstance().triggerExplosionSequence(fx, fy);
            } else {
                ImpactFrameManager.getInstance().trigger(type, durationTicks, fx, fy);
            }
        }
    }

    @Override
    public void render(VFXInstance instance, float partialTicks, float progress) {
    }
}
