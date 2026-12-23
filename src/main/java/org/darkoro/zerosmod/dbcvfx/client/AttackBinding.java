package org.darkoro.zerosmod.dbcvfx.client;

import JinRyuu.JRMCore.JRMCoreConfig;
import JinRyuu.JRMCore.JRMCoreH;
import JinRyuu.JRMCore.client.config.jrmc.JGConfigClientSettings;
import JinRyuu.JRMCore.entity.EntityEnergyAtt;
import JinRyuu.JRMCore.entity.EntityEnergyAttJ;
import JinRyuu.JRMCore.entity.EntityEng;
import JinRyuu.JRMCore.entity.EntityJRMCexpl;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.World;
import org.darkoro.zerosmod.dbcvfx.DbcCastAnchor;
import org.darkoro.zerosmod.dbcvfx.DbcKind;
import org.darkoro.zerosmod.dbcvfx.DbcPoseMath;
import org.darkoro.zerosmod.dbcvfx.DbcVfxConfig;
import org.darkoro.zerosmod.dbcvfx.DbcVfxConfig.Anchor;
import org.darkoro.zerosmod.dbcvfx.DbcVfxConfig.EffectRef;
import org.darkoro.zerosmod.dbcvfx.DbcVfxConfig.Mode;
import org.darkoro.zerosmod.dbcvfx.DbcVfxConfig.ModeBlock;
import org.darkoro.zerosmod.ki.DestroyerKiColor;
import org.darkoro.zerosmod.vfx.client.render.pipeline.VFXRenderContext;
import org.darkoro.zerosmod.vfx.client.vfx.VFXBlueprint;
import org.darkoro.zerosmod.vfx.client.vfx.VFXDriver;
import org.darkoro.zerosmod.vfx.client.vfx.VFXInstance;
import org.darkoro.zerosmod.vfx.client.vfx.VFXManager;
import org.darkoro.zerosmod.vfx.client.vfx.VFXParams;
import org.darkoro.zerosmod.vfx.client.vfx.VFXTint;

/**
 * Link between one DBC entity (ki attack, charge ball, jutsu or explosion) and the effect instances drawn for it.
 * <p>
 * DBC's renderer reports what it is about to draw ({@link #captureKi} and friends, called at the head of
 * {@code render_2d}/{@code render_3d}); the instances read that frame data through their {@link Slot} driver, so they
 * follow the attack exactly as DBC draws it and are hidden on frames where DBC did not draw it (frustum or distance
 * culled). On ticks the driver checks that the entity still exists; when it is gone the instances finish and their
 * particles and trails fade out. Everything here runs on the client thread and changes nothing in the game state.
 */
@SideOnly(Side.CLIENT)
final class AttackBinding {

    enum Source { KI, CHARGE, JUTSU, EXPLOSION }

    final Entity entity;
    final DbcKind kind;
    final Source source;
    final float seed;

    DbcVfxConfig.KindRule rule;
    Mode mode = Mode.OFF;
    ModeBlock block;
    boolean suppressParticles;
    /** Over a cap (count or distance): drawn by DBC alone until the next evaluation. */
    boolean capped;
    /** No longer tracked (entity gone, world change or binding dropped). */
    boolean released;
    /** Replacement instances were created (explosions keep replacing for the entity's whole life). */
    boolean replaceReady;
    /** An explosion took this attack's colours: its own death effect is skipped. */
    boolean exploded;
    /**
     * Its effects kept failing (an exception in every update): drawn by DBC alone for the rest of its life, so a
     * broken effect never leaves an attack invisible.
     */
    boolean broken;
    /** Updates that failed in a row (reset by a successful one). */
    int failures;
    /** Failed updates in a row after which the binding gives up (see {@link #broken}). */
    static final int MAX_FAILURES = 3;

    final List<Slot> slots = new ArrayList<>(3);
    /** Impacts where the attack touches the terrain (the explosion technique), or null. */
    TerrainImpacts terrain;
    /** Priority while evaluating the caps (squared camera distance, lower first). */
    double sortKey;

    // Last frame captured from DBC's renderer
    int frameId = -1;
    boolean is3d;
    double px, py, pz;
    float pt;
    float scale;
    double sx, sy, sz;
    double len;
    float ws = 1f;
    boolean shrinking;
    /** Entity position (not interpolated) and interpolated rotation when DBC drew: DBC lays its drawing out with them. */
    double cpx, cpy, cpz;
    float yawI, pitchI;
    /** Length of the drawn beam (back cap to front cap centre), for the {@code len} variable. */
    double drawnLen;
    /** Charge ball: local offsets DBC passes to its renderer. */
    double lx, ly, lz;

    /**
     * Where the caster's charge sits (and the released attack starts), or null to keep DBC's own point. Set with
     * the mode: the anchor of the charge kind of the same type, when that kind is drawn with effects.
     */
    DbcCastAnchor castAnchor;
    /**
     * World offset of DBC's own drawing for the frame being drawn (when DBC draws it: before the replacement exists),
     * valid while {@link #shift}.
     */
    double shiftX, shiftY, shiftZ;
    boolean shift;
    /** Charge: where DBC's drawing lands this frame (DBC's point plus the shift), for the glow capture bounds. */
    private double chargeDrawX, chargeDrawY, chargeDrawZ;

    // Colours of the attack (0xRRGGBB), refreshed every drawn frame (npcdbc and ZeroSMod recolour attacks mid-flight)
    int primary = 0xFFFFFF, secondary = 0xFFFFFF, accent = 0xFFFFFF;
    private int colourFrame = -1;

    // Last known head position and size, for the explosion correlation and the death effect
    double headX, headY, headZ;
    float lastSize = 1f;

    private static final double[] DIR = new double[3];
    private static final double[] GEO = new double[12];
    private static final double[] R = new double[3];
    private static final double[] P = new double[3];
    private static final double[] S = new double[3];
    private static final double[] LOCAL = new double[4];
    private static final double[] OFFSET = new double[3];
    private static final double[] POSE = new double[5];
    private static final double[] ANCHOR = new double[3];
    private static final double[] DBC_POINT = new double[3];
    private static final double[] BLEND = new double[3];
    private static final DbcCastAnchor.Caster CASTER = new DbcCastAnchor.Caster();
    /** Ticks a projectile takes to blend from the caster's anchor onto its real flight line. */
    static final float BLEND_TICKS = 4f;
    /** Projectiles farther than this from their start when first drawn were not just cast (no blend). */
    private static final double BLEND_MAX_GAP = 6.0;
    /**
     * A beam's back end starts at the release point while it is this near DBC's origin (always, for an attack fired
     * from the anchor); a farther point cannot be this attack's release and is let go smoothly.
     */
    private static final double FOLLOW_NEAR = 3.0, FOLLOW_FAR = 6.0;
    /** Attacks first seen older than this (ticks) were not just released: their start is not moved. */
    static final float RELEASE_MAX_AGE = 3f;

    /**
     * The caster's anchor when the attack was released, frozen in the world: the anchor follows the caster only while
     * it charges, so a fired attack starts where it left the hands even if the caster moves on.
     */
    final DbcCastAnchor.ReleasePoint release = new DbcCastAnchor.ReleasePoint();
    /** Extra blend distance of {@link #release} for a big ball pushed further by the anchor's view rule. */
    private double releaseSlack;

    AttackBinding(Entity entity, DbcKind kind, Source source) {
        this.entity = entity;
        this.kind = kind;
        this.source = source;
        this.seed = ((entity.getEntityId() * 0x9E3779B1) >>> 8) / (float) (1 << 24);
        this.headX = entity.posX;
        this.headY = entity.posY;
        this.headZ = entity.posZ;
    }

    boolean destroyer() {
        if (entity instanceof EntityEnergyAtt) return ((EntityEnergyAtt) entity).destroyer;
        if (entity instanceof EntityEng) return ((EntityEng) entity).destroyer;
        if (entity instanceof EntityJRMCexpl) return ((EntityJRMCexpl) entity).type == 10;
        return false;
    }

    boolean entityAlive(World current) {
        return !entity.isDead && entity.worldObj == current && current != null;
    }

    boolean isActive() {
        return mode != Mode.OFF && !released;
    }

    // ------------------------------------------------------------------
    // Frame capture (called by the renderer mixins through DbcVfxBridge)
    // ------------------------------------------------------------------

    int captureKi(EntityEnergyAtt e, boolean is3d, double x, double y, double z, float pt, float scale,
                  double sx, double sy, double sz) {
        storeFrame(is3d, x, y, z, pt, scale, sx, sy, sz);
        len = e.dist;
        ws = e.waveScale;
        shrinking = e.getShrink() > 0;
        shift = false;
        if (isActive() && blendsFromAnchor() && projectileBlend(true, BLEND)) {
            // DBC's own ball leaves from the anchor too, so it never separates from the effects
            shiftX = BLEND[0];
            shiftY = BLEND[1];
            shiftZ = BLEND[2];
            shift = true;
        }
        return decide();
    }

    int captureJutsu(EntityEnergyAttJ e, boolean is3d, double x, double y, double z, float pt, float scale,
                     double sx, double sy, double sz) {
        storeFrame(is3d, x, y, z, pt, scale, sx, sy, sz);
        len = e.dist;
        ws = e.waveScale;
        shrinking = e.getShrink() > 0;
        return decide();
    }

    int captureCharge(EntityEng e, boolean is3d, double x, double y, double z, float pt, float scale) {
        frameId = VFXRenderContext.getFrame();
        this.is3d = is3d;
        this.lx = x;
        this.ly = y;
        this.lz = z;
        this.pt = pt;
        this.scale = scale;
        px = e.lastTickPosX + (e.posX - e.lastTickPosX) * pt;
        py = e.lastTickPosY + (e.posY - e.lastTickPosY) * pt;
        pz = e.lastTickPosZ + (e.posZ - e.lastTickPosZ) * pt;
        len = 0;
        ws = 1f;
        shrinking = false;
        shift = false;
        if (e.user != null && isActive()) {
            dbcChargePoint(e, e.user, true, DBC_POINT);
            chargePoint(e, e.user, true, ANCHOR);
            chargeDrawX = ANCHOR[0];
            chargeDrawY = ANCHOR[1];
            chargeDrawZ = ANCHOR[2];
            shiftX = ANCHOR[0] - DBC_POINT[0];
            shiftY = ANCHOR[1] - DBC_POINT[1];
            shiftZ = ANCHOR[2] - DBC_POINT[2];
            // While DBC still draws the charge (before the effects exist), its drawing sits at the same point
            shift = shiftX * shiftX + shiftY * shiftY + shiftZ * shiftZ > 1e-12;
        } else {
            chargeDrawX = px;
            chargeDrawY = py;
            chargeDrawZ = pz;
        }
        return decide();
    }

    int captureExplosion() {
        frameId = VFXRenderContext.getFrame();
        return decide();
    }

    private void storeFrame(boolean is3d, double x, double y, double z, float pt, float scale, double sx, double sy,
                            double sz) {
        frameId = VFXRenderContext.getFrame();
        this.is3d = is3d;
        this.px = x + RenderManager.renderPosX;
        this.py = y + RenderManager.renderPosY;
        this.pz = z + RenderManager.renderPosZ;
        this.pt = pt;
        this.scale = scale;
        this.sx = sx;
        this.sy = sy;
        this.sz = sz;
        // DBC centres its 2D drawing with the current position and turns it with the interpolated rotation
        this.cpx = entity.posX;
        this.cpy = entity.posY;
        this.cpz = entity.posZ;
        this.yawI = entity.prevRotationYaw + (entity.rotationYaw - entity.prevRotationYaw) * pt;
        this.pitchI = entity.prevRotationPitch + (entity.rotationPitch - entity.prevRotationPitch) * pt;
    }

    /** Never cancel DBC's drawing unless the replacement exists and is alive. */
    private int decide() {
        if (released || broken || mode == Mode.OFF) return DbcVfxBridge.DRAW_ORIGINAL;
        if (mode == Mode.REPLACE && canReplace()) return DbcVfxBridge.DRAW_REPLACED;
        return DbcVfxBridge.DRAW_ORIGINAL;
    }

    boolean canReplace() {
        if (mode != Mode.REPLACE || released || broken || !replaceReady || !DbcVfxClient.isOperational()) return false;
        if (source == Source.EXPLOSION) return true; // one-shot instances may end before the entity does
        if (slots.isEmpty()) return false;
        for (Slot s : slots) {
            if (s.instance.isDead()) return false;
        }
        return true;
    }

    /**
     * True when an instance of this binding ended while the attack is still alive (a VFX clear, an update that
     * failed on a tick): the replacement is incomplete, so DBC's drawing is back under the remaining effects until
     * the instances are created again.
     */
    boolean instancesLost() {
        if (source == Source.EXPLOSION || released) return false;
        for (Slot s : slots) {
            if (s.instance.isDead()) return true;
        }
        return false;
    }

    /** An update of one of its effects threw: reported once per kind, and after a few in a row DBC draws it. */
    void updateFailed(Throwable t) {
        DbcVfxClient.reportFailure(kind, t);
        if (++failures >= MAX_FAILURES) broken = true;
    }

    // ------------------------------------------------------------------
    // Instances
    // ------------------------------------------------------------------

    /**
     * Creates the instances of the current block. A missing effect makes the kind fall back to off.
     * @return false when nothing could be created (the caller then sets the mode to off)
     */
    boolean activate(DbcEffectCache cache, float cullDistance) {
        releaseInstances();
        if (block == null) return false;
        World world = entity.worldObj;
        List<VFXInstance> created = new ArrayList<>(block.effects.size());
        for (EffectRef ref : block.effects) {
            VFXBlueprint bp = cache.get(ref.effect);
            if (bp == null) {
                slots.clear();
                return false;
            }
            VFXInstance inst = new VFXInstance(bp, world, entity.posX, entity.posY, entity.posZ);
            if (source == Source.EXPLOSION || ref.anchor == Anchor.IMPACT) {
                // One-shot at the explosion point: positioned once, ends by its own duration
                inst.setScaleModifier(explosionSize());
                applyColours(inst, ref);
                inst.setParam(VFXParams.SIZE, explosionSize());
                inst.setParam(VFXParams.DESTROYER, destroyer() ? 1f : 0f);
                inst.setParam(VFXParams.SEED, seed);
                inst.setParam(VFXParams.VIS, 1f);
            } else {
                Slot slot = new Slot(this, ref, inst);
                inst.setDriver(slot);
                inst.setLoopOverride(true);
                inst.setVisible(false);
                inst.setCullDistance(cullDistance);
                pose(ref, false, POSE);
                inst.setTickPose(POSE[0], POSE[1], POSE[2], (float) POSE[3], (float) POSE[4]);
                inst.setScaleModifier(Math.max(0.01f, lastSize));
                applyColours(inst, ref);
                slots.add(slot);
            }
            created.add(inst);
        }
        for (VFXInstance inst : created) VFXManager.getInstance().addInstanceNow(inst);
        replaceReady = !created.isEmpty();
        terrain = source == Source.KI && !block.terrain.isEmpty() ? new TerrainImpacts(this, block.terrain) : null;
        return true;
    }

    /** Ends the instances softly (particles and trails complete their life). */
    void releaseInstances() {
        for (Slot s : slots) {
            s.detached = true;
            s.instance.finish();
        }
        slots.clear();
        replaceReady = false;
        terrain = null;
    }

    void release() {
        released = true;
        releaseInstances();
    }

    // ------------------------------------------------------------------
    // Pose, size, variables and colours
    // ------------------------------------------------------------------

    /** World pose {x, y, z, yaw, pitch} of an anchor, from the last drawn frame or from the entity (ticks). */
    void pose(EffectRef ref, boolean frame, double[] out) {
        if (source == Source.EXPLOSION) {
            out[0] = entity.posX;
            out[1] = entity.posY;
            out[2] = entity.posZ;
            out[3] = 0;
            out[4] = 0;
            return;
        }
        if (source == Source.CHARGE) {
            chargePose(ref, frame, out);
            return;
        }

        // Where DBC draws the attack: same inputs and math as its renderer (frame), or the entity now (tick)
        float w, yaw, pitch;
        double l;
        if (frame) {
            R[0] = px; R[1] = py; R[2] = pz;
            P[0] = cpx; P[1] = cpy; P[2] = cpz;
            S[0] = sx; S[1] = sy; S[2] = sz;
            l = len;
            w = ws;
            yaw = yawI;
            pitch = pitchI;
        } else {
            R[0] = P[0] = entity.posX;
            R[1] = P[1] = entity.posY;
            R[2] = P[2] = entity.posZ;
            yaw = entity.rotationYaw;
            pitch = entity.rotationPitch;
            if (entity instanceof EntityEnergyAtt) {
                EntityEnergyAtt a = (EntityEnergyAtt) entity;
                S[0] = a.strtX(); S[1] = a.strtY(); S[2] = a.strtZ();
                l = a.getShrink() > 0 ? a.dist : distance(P, S);
                w = a.waveScale;
            } else if (entity instanceof EntityEnergyAttJ) {
                EntityEnergyAttJ a = (EntityEnergyAttJ) entity;
                S[0] = a.strtX(); S[1] = a.strtY(); S[2] = a.strtZ();
                l = a.getShrink() > 0 ? a.dist : distance(P, S);
                w = a.waveScale;
            } else {
                S[0] = P[0]; S[1] = P[1]; S[2] = P[2];
                l = 0;
                w = 1f;
            }
        }
        DbcPoseMath.kiGeometry(is3d, shape(), R, P, S, l, w, yaw, pitch, scale, GEO);
        if (frame) drawnLen = Math.sqrt(sq(GEO[0] - GEO[3]) + sq(GEO[1] - GEO[4]) + sq(GEO[2] - GEO[5]));
        DIR[0] = GEO[9];
        DIR[1] = GEO[10];
        DIR[2] = GEO[11];

        if (castAnchor != null && source == Source.KI) {
            if (kind.beam) {
                beamFromAnchor(frame);
            } else if (blendsFromAnchor() && projectileBlend(frame, BLEND)) {
                // A fresh projectile leaves from the anchor and joins its flight line over the first ticks
                for (int i = 0; i < 9; i += 3) {
                    GEO[i] += BLEND[0];
                    GEO[i + 1] += BLEND[1];
                    GEO[i + 2] += BLEND[2];
                }
            }
            DIR[0] = GEO[9];
            DIR[1] = GEO[10];
            DIR[2] = GEO[11];
        }
        double x = GEO[0], y = GEO[1], z = GEO[2];
        switch (ref.anchor) {
            case BEAM:
                x = GEO[3]; y = GEO[4]; z = GEO[5];
                break;
            case ORIGIN:
                x = GEO[6]; y = GEO[7]; z = GEO[8];
                break;
            case OWNER: {
                Entity owner = entity instanceof EntityEnergyAtt ? ((EntityEnergyAtt) entity).shootingEntity : null;
                if (owner != null) {
                    float p = frame ? pt : 1f;
                    x = owner.lastTickPosX + (owner.posX - owner.lastTickPosX) * p;
                    y = owner.lastTickPosY + (owner.posY - owner.lastTickPosY) * p - owner.yOffset + owner.height * 0.55;
                    z = owner.lastTickPosZ + (owner.posZ - owner.lastTickPosZ) * p;
                }
                break;
            }
            default:
                break;
        }
        out[0] = x;
        out[1] = y;
        out[2] = z;
        orient(ref, DIR, out);
    }

    /** Projectiles that leave from the caster's anchor (not beams, not the shield and burst around the body). */
    private boolean blendsFromAnchor() {
        return castAnchor != null && source == Source.KI && !kind.beam && kind != DbcKind.KI_SHIELD
            && kind != DbcKind.KI_EXPLOSION;
    }

    /** Fills {@link #CASTER} with the shooter of this ki attack; false when it is unknown or gone. */
    private boolean shooterPose(boolean frame) {
        if (!(entity instanceof EntityEnergyAtt)) return false;
        EntityEnergyAtt a = (EntityEnergyAtt) entity;
        Entity owner = a.shootingEntity;
        if (owner == null || owner.worldObj != entity.worldObj) return false;
        return DbcCasterPose.fill(owner, frame ? pt : 1f, a.getType() + 1, CASTER);
    }

    /**
     * Freezes the release point the first time a fresh attack is posed: the caster's anchor at that moment (the frame,
     * or the tick when the binding starts on a tick). Later calls change nothing.
     */
    private void captureRelease(boolean frame, float radius) {
        if (release.decided()) return;
        EntityEnergyAtt a = (EntityEnergyAtt) entity;
        float age = a.ticksExisted + (frame ? pt : 1f);
        if (!shooterPose(frame)) {
            release.expire(age, RELEASE_MAX_AGE);
            return;
        }
        castAnchor.locate(CASTER, radius, ANCHOR);
        // A big ball charged further away (view push) leaves further from DBC's start and still blends in
        if (release.offer(age, ANCHOR[0], ANCHOR[1], ANCHOR[2], RELEASE_MAX_AGE)) {
            releaseSlack = castAnchor.viewPush(radius, CASTER.scale);
        }
    }

    /**
     * Offset that makes a projectile appear at its release point: the full gap between that point and DBC's start
     * point when it leaves, eased to zero over {@link #BLEND_TICKS}. False when there is nothing to blend.
     */
    private boolean projectileBlend(boolean frame, double[] out) {
        EntityEnergyAtt a = (EntityEnergyAtt) entity;
        captureRelease(frame, 0.5f * Math.max(0.01f, frame && rule != null ? size() : lastSize));
        float age = a.ticksExisted + (frame ? pt : 1f);
        return release.projectileOffset(age, BLEND_TICKS, a.strtX(), a.strtY(), a.strtZ(),
            BLEND_MAX_GAP + releaseSlack, out);
    }

    /**
     * Beam: the back end (tail and origin in {@link #GEO}) starts at the release point, frozen where the caster's
     * anchor was when the beam was fired, so it stays put when the caster moves; the direction and drawn length
     * follow. A release point far from DBC's origin is let go smoothly ({@link #FOLLOW_NEAR} .. {@link #FOLLOW_FAR}).
     */
    private void beamFromAnchor(boolean frame) {
        captureRelease(frame, 0f);
        if (!release.frozen()) return;
        release.applyToBeam(GEO, FOLLOW_NEAR, FOLLOW_FAR);
        if (frame) drawnLen = Math.sqrt(sq(GEO[0] - GEO[3]) + sq(GEO[1] - GEO[4]) + sq(GEO[2] - GEO[5]));
    }

    private DbcPoseMath.Shape shape() {
        if (kind.beam) return DbcPoseMath.Shape.BEAM;
        if (kind == DbcKind.KI_DISK || kind == DbcKind.JUTSU_DISK) return DbcPoseMath.Shape.DISK;
        return DbcPoseMath.Shape.BALL;
    }

    private static double distance(double[] a, double[] b) {
        return Math.sqrt(sq(a[0] - b[0]) + sq(a[1] - b[1]) + sq(a[2] - b[2]));
    }

    private static double sq(double v) {
        return v * v;
    }

    /** Charge ball: the caster's anchor, or the point where DBC draws it (its 2D offsets or 3D model transform). */
    private void chargePose(EffectRef ref, boolean frame, double[] out) {
        EntityEng ch = (EntityEng) entity;
        EntityPlayer user = ch.user;
        if (user == null) {
            out[0] = frame ? px : ch.posX;
            out[1] = frame ? py : ch.posY;
            out[2] = frame ? pz : ch.posZ;
            out[3] = 0;
            out[4] = 0;
            return;
        }
        chargePoint(ch, user, frame, out);
        // Owner look in the VFX convention
        float p = frame ? pt : 1f;
        DbcPoseMath.forward(-DbcCastAnchor.lerpAngle(user.prevRotationYaw, user.rotationYaw, p),
            user.prevRotationPitch + (user.rotationPitch - user.prevRotationPitch) * p, DIR);
        orient(ref, DIR, out);
    }

    /**
     * Where the charge ball is drawn: the caster's anchor, else DBC's point; a big large blast held over the head is
     * lifted so the caster's eyes stay out of it.
     */
    private void chargePoint(EntityEng ch, EntityPlayer user, boolean frame, double[] out) {
        if (castAnchor != null && chargeAnchor(ch, user, frame, out)) return;
        dbcChargePoint(ch, user, frame, out);
        if (kind != DbcKind.CHARGE_LARGE_BLAST) return;
        double h = user.height, s = 1;
        if (DbcCasterPose.fill(user, frame ? pt : 1f, ch.getType() + 1, CASTER)) {
            h = CASTER.height;
            s = CASTER.scale;
        }
        double minY = DbcCastAnchor.overHeadMinY(frame ? py : ch.posY, h, s, chargeRadius(ch, user));
        if (out[1] < minY) out[1] = minY;
    }

    /** The charge anchor of the caster for the frame (or tick) into {@code out[0..2]}. */
    private boolean chargeAnchor(EntityEng ch, EntityPlayer user, boolean frame, double[] out) {
        if (!DbcCasterPose.fill(user, frame ? pt : 1f, ch.getType() + 1, CASTER)) return false;
        castAnchor.locate(CASTER, chargeRadius(ch, user), out);
        return true;
    }

    /** Radius of the charge ball DBC draws this frame (blocks). */
    private float chargeRadius(EntityEng ch, EntityPlayer user) {
        int type = ch.getType();
        if (is3d) {
            float h = user != null ? user.height : 1.8f;
            return DbcPoseMath.chargeSize3d(type, scale, h, ch.getPartid() == 1) * 0.625f;
        }
        // The 2D charge texture has a wide transparent margin: the visible ball is about 0.42 of the quad size
        return DbcPoseMath.chargeSize2d(type, scale, ch.render_scale) * 0.42f;
    }

    /**
     * Where DBC draws the charge ball: from the charge entity (which DBC moves to the caster's feet every tick, without
     * interpolating the caster) by DBC's local offsets, turned with the caster's raw (not interpolated) look.
     */
    private boolean dbcChargePoint(EntityEng ch, EntityPlayer user, boolean frame, double[] out) {
        double bx, by, bz;
        if (frame) {
            bx = px; by = py; bz = pz;
        } else {
            bx = ch.posX; by = ch.posY; bz = ch.posZ;
        }
        int type = ch.getType();
        if (is3d) {
            DbcPoseMath.chargeLocal3d(type, DbcPoseMath.chargeSize3d(type, scale, user.height, ch.getPartid() == 1),
                user.width, user.height, LOCAL);
            int turn = (int) LOCAL[3];
            DbcPoseMath.chargeOffset(LOCAL[0], LOCAL[1], LOCAL[2], turn > 0, user.rotationYaw,
                turn > 1 ? user.rotationPitch : 0f, OFFSET);
        } else {
            boolean rotate = kind != DbcKind.CHARGE_LARGE_BLAST && kind != DbcKind.CHARGE_SHIELD
                && kind != DbcKind.CHARGE_EXPLOSION;
            DbcPoseMath.chargeOffset(lx, ly, lz, rotate, user.rotationYaw, user.rotationPitch, OFFSET);
        }
        out[0] = bx + OFFSET[0];
        out[1] = by + OFFSET[1];
        out[2] = bz + OFFSET[2];
        return true;
    }

    private static void orient(EffectRef ref, double[] dir, double[] out) {
        switch (ref.orient) {
            case NONE:
                out[3] = 0;
                out[4] = 0;
                break;
            case YAW:
                out[3] = DbcPoseMath.yawOf(dir[0], dir[2]);
                out[4] = 0;
                break;
            default:
                out[3] = DbcPoseMath.yawOf(dir[0], dir[2]);
                out[4] = DbcPoseMath.pitchOf(dir[0], dir[1], dir[2]);
                break;
        }
    }

    /** Effect size (instance scale) for the current frame. */
    float size() {
        switch (source) {
            case CHARGE: {
                // Exactly what DBC draws this frame: the scale argument grows with the charge (ticks * size / 100)
                EntityEng ch = (EntityEng) entity;
                int type = ch.getType();
                if (kind != DbcKind.CHARGE_DISK && kind != DbcKind.CHARGE_SHIELD && kind != DbcKind.CHARGE_EXPLOSION) {
                    // A ball: the diameter of the one DBC shows, the same radius the charge point keeps clear of the eyes
                    return Math.max(0.01f, 2f * chargeRadius(ch, ch.user) * (is3d ? rule.size3d : rule.size2d));
                }
                float drawn;
                if (is3d) {
                    float h = ch.user != null ? ch.user.height : 1.8f;
                    drawn = DbcPoseMath.chargeSize3d(type, scale, h, ch.getPartid() == 1) * 0.625f;
                } else {
                    drawn = DbcPoseMath.chargeSize2d(type, scale, ch.render_scale);
                }
                return Math.max(0.01f, drawn * (is3d ? rule.size3d : rule.size2d));
            }
            case EXPLOSION:
                return explosionSize();
            default: {
                // In replace mode, shield and explosion domes match the real server hitbox (entity.getSize()),
                // independent of DBC's client-only visual scale slider so blocking and damage ranges stay accurate.
                float base = mode == Mode.REPLACE && (kind == DbcKind.KI_SHIELD || kind == DbcKind.KI_EXPLOSION)
                    && entity instanceof EntityEnergyAtt ? ((EntityEnergyAtt) entity).getSize() : scale;
                return Math.max(0.01f, base * (is3d ? rule.size3d : rule.size2d));
            }
        }
    }

    /**
     * Radius (blocks) of the sphere drawn for a shield or explosion technique: {@code entity.getSize()} (DBC's real
     * server hitbox, not its client-only visual scale) multiplied by {@code size2d}/{@code size3d}.
     */
    float domeRadius() {
        if (!(entity instanceof EntityEnergyAtt) || rule == null) return Math.max(0.1f, lastSize);
        EntityEnergyAtt a = (EntityEnergyAtt) entity;
        int type = a.getType();
        boolean[] style = JGConfigClientSettings.CLIENT_Ki_3d;
        boolean solid3d = style != null && type >= 0 && type < style.length && style[type];
        return Math.max(0.1f, a.getSize() * (solid3d ? rule.size3d : rule.size2d));
    }

    /**
     * Expected life (ticks) of the attack, for effects that pace themselves over it, 0 when unknown: the explosion
     * technique lives JRMCore's "Explosion Max Age Ticks" (60 by default). The server removes it; the value is the
     * client's own JRMCore config, the same as the server's in single player and with the pack's shared config.
     */
    float expectedLife() {
        if (kind == DbcKind.KI_EXPLOSION) return Math.max(1, JRMCoreConfig.dat5697);
        return 0f;
    }

    /** DBC's ki visibility setting (0..1). */
    float visibility() {
        float vis = source == Source.CHARGE ? JGConfigClientSettings.CLIENT_Ki_Charge_Visibility / 10f
            : JGConfigClientSettings.CLIENT_Ki_Visibility / 10f;
        return Math.max(0f, Math.min(1f, vis));
    }

    float explosionSize() {
        float s = entity instanceof EntityJRMCexpl ? ((EntityJRMCexpl) entity).explsiz : lastSize;
        return Math.max(1f, Math.min(30f, s));
    }

    /** Writes pose, size, variables and colours of a slot for the frame being drawn. */
    void updateFrame(Slot slot) {
        VFXInstance inst = slot.instance;
        pose(slot.ref, true, POSE);
        inst.setFramePose(POSE[0], POSE[1], POSE[2], (float) POSE[3], (float) POSE[4]);
        float size = size();
        lastSize = size;
        inst.setScaleModifier(size);

        float age = entity.ticksExisted + pt;
        double drawn = kind.beam ? drawnLen : len;
        inst.setParam(VFXParams.LEN, (float) drawn);
        inst.setParam(VFXParams.LEN_N, (float) drawn / size);
        inst.setParam(VFXParams.SIZE, size);
        inst.setParam(VFXParams.CHARGE, source == Source.CHARGE ? DbcPoseMath.chargeProgress(age) : 1f);
        inst.setParam(VFXParams.SHRINK, shrinking ? 1f : 0f);
        inst.setParam(VFXParams.WAVE, ws);
        inst.setParam(VFXParams.AGE, age);
        double m2 = entity.motionX * entity.motionX + entity.motionY * entity.motionY + entity.motionZ * entity.motionZ;
        inst.setParam(VFXParams.SPEED, (float) Math.sqrt(m2) * 20f);
        inst.setParam(VFXParams.VIS, visibility());
        inst.setParam(VFXParams.DESTROYER, destroyer() ? 1f : 0f);
        inst.setParam(VFXParams.SEED, seed);
        // DBC's 3D ki models write depth and hide a core at their centre; its flat 2D drawing does not
        inst.setParam(VFXParams.SOLID, is3d && source != Source.CHARGE ? 1f : 0f);
        inst.setParam(VFXParams.LIFE, expectedLife());

        if (colourFrame != frameId) {
            colourFrame = frameId;
            refreshColours();
        }
        applyColours(inst, slot.ref);
    }

    /** Re-reads the attack colours (bound-checked palette lookups). */
    void refreshColours() {
        if (entity instanceof EntityEnergyAtt) {
            EntityEnergyAtt a = (EntityEnergyAtt) entity;
            int col = a.getCol();
            primary = DbcPoseMath.palette(JRMCoreH.techCol, col);
            int c2 = a.getCol2();
            secondary = c2 == -1 ? DbcPoseMath.palette(JRMCoreH.techCol2, col) : DbcPoseMath.palette(JRMCoreH.techCol3, c2);
            if (a.destroyer) {
                int custom = DestroyerKiColor.get(a);
                accent = DestroyerKiColor.isValid(custom) ? custom : DbcPoseMath.palette(JRMCoreH.techCol4, col);
            } else {
                accent = secondary;
            }
        } else if (entity instanceof EntityEng) {
            EntityEng ch = (EntityEng) entity;
            int col = ch.getColor();
            primary = DbcPoseMath.palette(JRMCoreH.techCol, col);
            int c2 = ch.getColor2();
            secondary = c2 == -1 ? DbcPoseMath.palette(JRMCoreH.techCol2, col) : DbcPoseMath.palette(JRMCoreH.techCol3, c2);
            accent = ch.destroyer ? DbcPoseMath.palette(JRMCoreH.techCol4, col) : secondary;
        } else if (entity instanceof EntityEnergyAttJ) {
            primary = DbcPoseMath.palette(JRMCoreH.techNCCol, ((EntityEnergyAttJ) entity).getEff());
            secondary = primary;
            accent = primary;
        }
    }

    /** Feeds the attack colours to the instance tints; the effect reference picks which colour is "primary". */
    void applyColours(VFXInstance inst, EffectRef ref) {
        applyColours(inst, ref.tint);
    }

    /** Feeds the attack colours to the instance tints; {@code tint} picks the attack colour used as "primary". */
    void applyColours(VFXInstance inst, int tint) {
        int p = tint == VFXTint.ACCENT ? accent : tint == VFXTint.SECONDARY ? secondary : primary;
        inst.setTint(VFXTint.PRIMARY, p);
        inst.setTint(VFXTint.SECONDARY, secondary);
        inst.setTint(VFXTint.ACCENT, accent);
    }

    /** Tick update of the head position used when the attack ends. */
    void tickHead() {
        headX = entity.posX;
        headY = entity.posY;
        headZ = entity.posZ;
    }

    // ------------------------------------------------------------------

    /** Driver of one effect instance of the binding. */
    static final class Slot implements VFXDriver {
        final AttackBinding binding;
        final EffectRef ref;
        final VFXInstance instance;
        /** Set when the binding dropped this instance (it only fades out from now on). */
        boolean detached;

        Slot(AttackBinding binding, EffectRef ref, VFXInstance instance) {
            this.binding = binding;
            this.ref = ref;
            this.instance = instance;
        }

        @Override
        public boolean update(VFXInstance inst, float partialTicks, boolean frame) {
            if (detached) {
                // Fading out at the last pose: keep drawing what is left (particles, retracting trails)
                if (frame) inst.setVisible(true);
                return false;
            }
            if (frame) {
                if (binding.frameId != VFXRenderContext.getFrame() || binding.broken) {
                    // DBC did not draw the attack this frame (culled): neither do we
                    inst.setVisible(false);
                    return true;
                }
                try {
                    binding.updateFrame(this);
                } catch (RuntimeException e) {
                    binding.updateFailed(e);
                    inst.setVisible(false);
                    return true;
                }
                binding.failures = 0;
                inst.setVisible(true);
                return true;
            }
            if (!binding.entityAlive(inst.getWorld())) return false;
            try {
                binding.pose(ref, false, POSE);
            } catch (RuntimeException e) {
                // Keep the instance (an ended one would leave the replacement incomplete): the frame pose is used
                binding.updateFailed(e);
                return true;
            }
            inst.setTickPose(POSE[0], POSE[1], POSE[2], (float) POSE[3], (float) POSE[4]);
            return true;
        }
    }
}
