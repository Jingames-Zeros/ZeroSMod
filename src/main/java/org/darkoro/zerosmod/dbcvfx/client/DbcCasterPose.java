package org.darkoro.zerosmod.dbcvfx.client;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import java.nio.FloatBuffer;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import org.darkoro.zerosmod.dbcvfx.DbcCastAnchor;
import org.darkoro.zerosmod.vfx.client.render.pipeline.VFXRenderContext;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

/**
 * Pose of a caster (player or NPC) for the charge anchor, interpolated for the frame being drawn, and the body
 * scale JBRA renders players with.
 * <p>
 * DBC players keep a 1.8 block hitbox while JBRA scales their model (race, constitution, forms; npcdbc may change it
 * too) in {@code RenderPlayerJBRA.preRenderCallback}. That scale is read from the model-view matrix around that call,
 * only for players whose anchor was asked for recently (a charge or a fresh attack of theirs is on screen), so other
 * players cost nothing. NPCs use their hitbox height (CustomNPC+ scales it with the model size).
 */
@SideOnly(Side.CLIENT)
public final class DbcCasterPose {

    /** Frames an asked-for player keeps being measured. */
    private static final int WANT_FRAMES = 600;

    private static final class Entry {
        float scale = 1f;
        int askedFrame;
        boolean measured;
    }

    private static final Map<Integer, Entry> PLAYERS = new HashMap<>();
    private static final FloatBuffer MATRIX = BufferUtils.createFloatBuffer(16);
    private static int measuringId = Integer.MIN_VALUE;
    private static float startLength;
    private static boolean failed;
    private static int sweepFrame;

    private DbcCasterPose() {}

    /**
     * Fills the caster state of an entity for the frame being drawn ({@code pt} = partial ticks, 1 for tick time).
     * @return false when the entity cannot be a caster (then {@code out} is untouched)
     */
    static boolean fill(Entity e, float pt, int animKiShoot, DbcCastAnchor.Caster out) {
        if (!(e instanceof EntityLivingBase) || e.isDead) return false;
        EntityLivingBase l = (EntityLivingBase) e;
        double x = l.lastTickPosX + (l.posX - l.lastTickPosX) * pt;
        // posY - yOffset is the feet for every player: the local player's posY is at eye height (yOffset 1.62),
        // remote players and NPCs have yOffset 0
        double y = l.lastTickPosY + (l.posY - l.lastTickPosY) * pt - l.yOffset;
        double z = l.lastTickPosZ + (l.posZ - l.lastTickPosZ) * pt;
        boolean player = l instanceof EntityPlayer;
        float yaw = player ? DbcCastAnchor.lerpAngle(l.prevRotationYaw, l.rotationYaw, pt)
            : DbcCastAnchor.lerpAngle(l.prevRotationYawHead, l.rotationYawHead, pt);
        float pitch = l.prevRotationPitch + (l.rotationPitch - l.prevRotationPitch) * pt;
        float body = DbcCastAnchor.lerpAngle(l.prevRenderYawOffset, l.renderYawOffset, pt);
        float head = DbcCastAnchor.lerpAngle(l.prevRotationYawHead, l.rotationYawHead, pt);
        double scale, height;
        if (player) {
            scale = scaleOf((EntityPlayer) l);
            height = l.height * scale;
        } else {
            height = Math.max(0.1, l.height);
            scale = Math.max(0.1, Math.min(50.0, height / DbcCastAnchor.NORMAL_HEIGHT));
        }
        out.set(x, y, z, yaw, pitch, body, head, height, scale, animKiShoot);
        return true;
    }

    /** Body scale of a player (1 until JBRA rendered it once); asking marks the player for measuring. */
    static float scaleOf(EntityPlayer p) {
        int frame = VFXRenderContext.getFrame();
        Entry e = PLAYERS.get(p.getEntityId());
        if (e == null) {
            e = new Entry();
            PLAYERS.put(p.getEntityId(), e);
        }
        e.askedFrame = frame;
        if (frame - sweepFrame > WANT_FRAMES) sweep(frame);
        return e.scale;
    }

    private static void sweep(int frame) {
        sweepFrame = frame;
        Iterator<Entry> it = PLAYERS.values().iterator();
        while (it.hasNext()) {
            if (frame - it.next().askedFrame > WANT_FRAMES * 4) it.remove();
        }
    }

    /** Head of {@code RenderPlayerJBRA.preRenderCallback}. */
    public static void beginMeasure(EntityPlayer p) {
        measuringId = Integer.MIN_VALUE;
        if (failed || p == null || PLAYERS.isEmpty()) return;
        Entry e = PLAYERS.get(p.getEntityId());
        if (e == null || VFXRenderContext.getFrame() - e.askedFrame > WANT_FRAMES) return;
        try {
            startLength = yAxisLength();
            if (startLength > 1.0e-6f) measuringId = p.getEntityId();
        } catch (Throwable t) {
            failed = true;
        }
    }

    /** Return of {@code RenderPlayerJBRA.preRenderCallback}: the model's vertical scale relative to vanilla. */
    public static void endMeasure(EntityPlayer p) {
        if (p == null || measuringId != p.getEntityId()) return;
        measuringId = Integer.MIN_VALUE;
        try {
            float ratio = yAxisLength() / startLength;
            if (ratio < 0.05f) return; // JRMCore hides the model (0.01): keep the last real scale
            Entry e = PLAYERS.get(p.getEntityId());
            if (e != null) {
                e.scale = Math.max(0.1f, Math.min(50f, ratio / DbcCastAnchor.VANILLA_MODEL_SCALE));
                e.measured = true;
            }
        } catch (Throwable t) {
            failed = true;
        }
    }

    private static float yAxisLength() {
        MATRIX.clear();
        GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, MATRIX);
        float x = MATRIX.get(4), y = MATRIX.get(5), z = MATRIX.get(6);
        return (float) Math.sqrt(x * x + y * y + z * z);
    }

    /** World change: forget everything. */
    static void clear() {
        PLAYERS.clear();
        measuringId = Integer.MIN_VALUE;
    }
}
