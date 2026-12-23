package org.darkoro.zerosmod.dbcvfx.client;

import JinRyuu.JRMCore.entity.EntityEnergyAtt;
import JinRyuu.JRMCore.entity.EntityEnergyAttJ;
import JinRyuu.JRMCore.entity.EntityEng;
import JinRyuu.JRMCore.entity.EntityJRMCexpl;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import org.lwjgl.opengl.GL11;

/**
 * Entry points for the client-only DBC renderer mixins. Every method is allocation-free, never throws and answers
 * {@link #DRAW_ORIGINAL} when DBC VFX is off, the entity is not bound, or anything goes wrong, so DBC keeps
 * drawing as usual.
 */
@SideOnly(Side.CLIENT)
public final class DbcVfxBridge {

    /** DBC draws as usual. */
    public static final int DRAW_ORIGINAL = 0;
    /** The effects replace DBC's drawing: the renderer method must be cancelled. */
    public static final int DRAW_REPLACED = 2;

    private static boolean loggedError;
    /** GL translation applied to DBC's drawing at the head of the current draw call (undone at its return). */
    private static boolean shifted;
    private static double shiftX, shiftY, shiftZ;

    private DbcVfxBridge() {}

    private static AttackBinding binding(Object entity) {
        DbcVfxClient c = DbcVfxClient.instance();
        if (c == null || !c.hasBindings()) return null;
        return c.bindingOf(entity);
    }

    /** {@code RenderEnergyAttackKi.render_2d/render_3d} head. */
    public static int onKiDraw(EntityEnergyAtt e, boolean is3d, double x, double y, double z, float pt, float scale,
                               double sx, double sy, double sz) {
        try {
            shifted = false;
            AttackBinding b = binding(e);
            if (b == null) return DRAW_ORIGINAL;
            int r = b.captureKi(e, is3d, x, y, z, pt, scale, sx, sy, sz);
            if (r != DRAW_REPLACED) beginShift(b, false);
            return r;
        } catch (Throwable t) {
            return fail(t);
        }
    }

    /** {@code RenderEnergyAttackJutsu.render_2d/render_3d} head. */
    public static int onJutsuDraw(EntityEnergyAttJ e, boolean is3d, double x, double y, double z, float pt, float scale,
                                  double sx, double sy, double sz) {
        try {
            shifted = false;
            AttackBinding b = binding(e);
            return b == null ? DRAW_ORIGINAL : b.captureJutsu(e, is3d, x, y, z, pt, scale, sx, sy, sz);
        } catch (Throwable t) {
            return fail(t);
        }
    }

    /** {@code RenderEnergyAttackKiCharge.render_2d/render_3d} head ({@code x, y, z} are DBC's local offsets). */
    public static int onChargeDraw(EntityEng e, boolean is3d, double x, double y, double z, float pt, float scale) {
        try {
            shifted = false;
            AttackBinding b = binding(e);
            if (b == null) return DRAW_ORIGINAL;
            int r = b.captureCharge(e, is3d, x, y, z, pt, scale);
            // DBC's charge renderer draws in a frame rolled 180 degrees around Z (X and Y flipped)
            if (r != DRAW_REPLACED) beginShift(b, true);
            return r;
        } catch (Throwable t) {
            return fail(t);
        }
    }

    /** {@code RenderJRMCexpl.renderJRMCexpl} head (the explosion dome). */
    public static int onExplosionDraw(EntityJRMCexpl e) {
        try {
            shifted = false;
            AttackBinding b = binding(e);
            return b == null ? DRAW_ORIGINAL : b.captureExplosion();
        } catch (Throwable t) {
            return fail(t);
        }
    }

    /**
     * Moves DBC's own drawing of this call by the binding's offset (the charge anchor, a projectile leaving the
     * anchor) while DBC still draws it (the first frames, before the replacement exists), so the switch to the effects
     * does not jump. Only the current model-view matrix is changed, and {@link #endDraw()} restores it at the method's
     * return.
     */
    private static void beginShift(AttackBinding b, boolean flipped) {
        if (!b.shift) return;
        shiftX = flipped ? -b.shiftX : b.shiftX;
        shiftY = flipped ? -b.shiftY : b.shiftY;
        shiftZ = b.shiftZ;
        if (Double.isNaN(shiftX + shiftY + shiftZ) || Double.isInfinite(shiftX + shiftY + shiftZ)) return;
        GL11.glTranslated(shiftX, shiftY, shiftZ);
        shifted = true;
    }

    /** Renderer method return: undoes the shift of the matching draw call. */
    public static void endDraw() {
        if (shifted) {
            shifted = false;
            GL11.glTranslated(-shiftX, -shiftY, -shiftZ);
        }
    }

    /** True when DBC's client particle trail of this attack is replaced (replace mode with particle suppression). */
    public static boolean skipKiParticles(EntityEnergyAtt e) {
        try {
            if (e.worldObj == null || !e.worldObj.isRemote) return false;
            AttackBinding b = binding(e);
            return b != null && b.suppressParticles && b.canReplace();
        } catch (Throwable t) {
            fail(t);
            return false;
        }
    }

    /** True when the explosion's own particles are replaced (replace mode with particle suppression). */
    public static boolean skipExplosionParticles(EntityJRMCexpl e) {
        try {
            AttackBinding b = binding(e);
            return b != null && b.suppressParticles && b.canReplace();
        } catch (Throwable t) {
            fail(t);
            return false;
        }
    }

    private static int fail(Throwable t) {
        if (!loggedError) {
            loggedError = true;
            org.darkoro.zerosmod.vfx.VFXEngine.LOGGER.error("[VFX] [DBC] Error in a DBC renderer hook; DBC draws as usual", t);
        }
        return DRAW_ORIGINAL;
    }
}
