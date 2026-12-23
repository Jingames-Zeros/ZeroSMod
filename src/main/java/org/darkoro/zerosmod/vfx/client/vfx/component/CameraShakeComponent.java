package org.darkoro.zerosmod.vfx.client.vfx.component;

import org.darkoro.zerosmod.vfx.client.camera.CameraManager;
import org.darkoro.zerosmod.vfx.client.vfx.VFXComponent;
import org.darkoro.zerosmod.vfx.client.vfx.VFXInstance;

/**
 * Component that triggers camera shake (visceral screen shake)
 * and FOV kick (field of view widening), with support for shockwave propagation,
 * 3D attenuation radius and spring punch.
 */
public class CameraShakeComponent implements VFXComponent {

    private final float traumaAmount;
    private final float fovKickAmount;
    private final boolean continuous; // True for auras (continuous rumble), false for explosions (single shock at start)

    private float innerRadius = 4.0f;
    private float outerRadius = 48.0f;
    private float punchAmount = 0.0f;
    private float shockSpeed = 0.0f; // 0 = immediate, >0 = travels at N blocks/sec

    public CameraShakeComponent(float traumaAmount, float fovKickAmount, boolean continuous) {
        this.traumaAmount = traumaAmount;
        this.fovKickAmount = fovKickAmount;
        this.continuous = continuous;
    }

    public static CameraShakeComponent oneShot(float trauma, float fovKick) {
        return new CameraShakeComponent(trauma, fovKick, false);
    }

    public static CameraShakeComponent continuous(float trauma) {
        return new CameraShakeComponent(trauma, 0.0f, true);
    }

    public static CameraShakeComponent explosion(float trauma, float punch, float fovKick, float innerRadius, float outerRadius, float shockSpeed) {
        CameraShakeComponent comp = new CameraShakeComponent(trauma, fovKick, false);
        comp.punchAmount = punch;
        comp.innerRadius = innerRadius;
        comp.outerRadius = outerRadius;
        comp.shockSpeed = shockSpeed;
        return comp;
    }

    public CameraShakeComponent setSpatialFalloff(float innerRadius, float outerRadius) {
        this.innerRadius = Math.max(0.1f, innerRadius);
        this.outerRadius = Math.max(this.innerRadius + 0.5f, outerRadius);
        return this;
    }

    public CameraShakeComponent setPunch(float punch) {
        this.punchAmount = punch;
        return this;
    }

    public CameraShakeComponent setShockSpeed(float speed) {
        this.shockSpeed = speed;
        return this;
    }

    @Override
    public void tick(VFXInstance instance) {
        if (continuous) {
            // Keeps a constant vibration for the whole duration of the effect
            if (CameraManager.getInstance().getTrauma() < traumaAmount) {
                CameraManager.getInstance().addTrauma(traumaAmount * 0.4f);
            }
        } else {
            // Single initial hit on the first tick of life with 3D spatial attenuation
            int age = instance.getAge();
            int dur = instance.getMaxAge();
            int effectiveAge = (instance.isLooping() && dur > 0) ? ((age - 1) % dur) + 1 : age;
            if (effectiveAge == 1) {
                CameraManager.getInstance().addExplosionShake(
                    instance.getCurrentX(), instance.getCurrentY(), instance.getCurrentZ(),
                    traumaAmount, punchAmount, fovKickAmount, innerRadius, outerRadius, shockSpeed
                );
            }
        }
    }

    @Override
    public void render(VFXInstance instance, float partialTicks, float progress) {
    }

    public float getTraumaAmount() {
        return traumaAmount;
    }

    public float getTrauma() {
        return traumaAmount;
    }

    public float getFovKickAmount() {
        return fovKickAmount;
    }

    public float getFovKick() {
        return fovKickAmount;
    }

    public float getPunch() {
        return punchAmount;
    }

    public float getInnerRadius() {
        return innerRadius;
    }

    public float getOuterRadius() {
        return outerRadius;
    }

    public float getShockSpeed() {
        return shockSpeed;
    }

    public boolean isContinuous() {
        return continuous;
    }
}
