package org.darkoro.zerosmod.vfx.client.vfx;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;

/**
 * Attachment points on an entity, in the proportions of Minecraft's humanoid model
 * (shoulders at 22/32 of the height, arm 11/32 long). Mobs of other shapes use the same
 * proportions of their box, which is a good approximation for anything standing upright.
 * From JSON: <code>"socket": "right_hand"</code> at the effect level.
 */
public enum VFXSocket {
    FEET, CENTER, CHEST, HEAD, EYES, RIGHT_HAND, LEFT_HAND, HANDS_FORWARD, ABOVE_HEAD;

    private static final double SHOULDER = 22.0 / 32.0;
    private static final double SHOULDER_OUT = 5.0 / 32.0;
    private static final double ARM = 11.0 / 32.0;

    public static VFXSocket parse(String name) {
        if (name == null || name.isEmpty()) return null;
        try {
            return valueOf(name.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            VFXDiagnostics.warn("socket", "unknown attachment point '" + name + "' (valid: feet, center, chest, head, eyes, "
                + "right_hand, left_hand, hands_forward, above_head)");
            return null;
        }
    }

    /**
     * Socket position in the world, interpolated, into out[0..2].
     */
    public void locate(Entity e, float partial, double[] out) {
        double x = e.lastTickPosX + (e.posX - e.lastTickPosX) * partial;
        double feetY = e.lastTickPosY + (e.posY - e.lastTickPosY) * partial - e.yOffset;
        double z = e.lastTickPosZ + (e.posZ - e.lastTickPosZ) * partial;
        double h = e.height;

        float bodyYaw = e instanceof EntityLivingBase
            ? interpAngle(((EntityLivingBase) e).prevRenderYawOffset, ((EntityLivingBase) e).renderYawOffset, partial)
            : interpAngle(e.prevRotationYaw, e.rotationYaw, partial);
        float lookYaw = e instanceof EntityLivingBase
            ? interpAngle(((EntityLivingBase) e).prevRotationYawHead, ((EntityLivingBase) e).rotationYawHead, partial)
            : bodyYaw;
        float lookPitch = e.prevRotationPitch + (e.rotationPitch - e.prevRotationPitch) * partial;

        double y;
        switch (this) {
            case FEET: y = feetY; break;
            case CENTER: y = feetY + h * 0.5; break;
            case CHEST: y = feetY + h * 0.68; break;
            case HEAD: y = feetY + h * 0.88; break;
            case EYES: y = feetY + h * 0.92; break;
            case ABOVE_HEAD: y = feetY + h + 0.35; break;
            case RIGHT_HAND:
            case LEFT_HAND: {
                double side = this == RIGHT_HAND ? -1 : 1;
                double yaw = Math.toRadians(bodyYaw);
                // right of the body: perpendicular to the gaze in the horizontal plane
                double rx = Math.cos(yaw) * side, rz = Math.sin(yaw) * side;
                x += rx * h * SHOULDER_OUT * 1.6;
                z += rz * h * SHOULDER_OUT * 1.6;
                y = feetY + h * (SHOULDER - ARM);
                break;
            }
            case HANDS_FORWARD:
            default: {
                double yaw = Math.toRadians(lookYaw), pitch = Math.toRadians(lookPitch);
                double fx = -Math.sin(yaw) * Math.cos(pitch), fy = -Math.sin(pitch), fz = Math.cos(yaw) * Math.cos(pitch);
                double reach = h * (ARM + 0.12);
                x += fx * reach;
                z += fz * reach;
                y = feetY + h * SHOULDER + fy * reach;
                break;
            }
        }
        out[0] = x;
        out[1] = y;
        out[2] = z;
    }

    private static float interpAngle(float prev, float cur, float partial) {
        float d = cur - prev;
        while (d < -180f) d += 360f;
        while (d >= 180f) d -= 360f;
        return prev + d * partial;
    }
}
