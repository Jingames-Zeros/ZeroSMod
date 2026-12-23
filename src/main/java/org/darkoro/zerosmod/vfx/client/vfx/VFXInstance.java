package org.darkoro.zerosmod.vfx.client.vfx;

import org.darkoro.zerosmod.vfx.VFXEngine;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.world.World;
import org.lwjgl.opengl.GL11;

import java.util.Collections;
import java.util.List;

/**
 * Live instance of an effect in the game world.
 * Handles position, interpolation, entity attachment and life cycle.
 */
public class VFXInstance {
    private final VFXBlueprint blueprint;
    private final World world;

    private double posX;
    private double posY;
    private double posZ;

    private double prevPosX;
    private double prevPosY;
    private double prevPosZ;

    private double motionX = 0.0;
    private double motionY = 0.0;
    private double motionZ = 0.0;

    private float yaw = 0.0f;
    private float pitch = 0.0f;
    private float roll = 0.0f;

    private float prevYaw = 0.0f;
    private float prevPitch = 0.0f;
    private float prevRoll = 0.0f;

    private float rotYawVel = 0.0f;
    private float rotPitchVel = 0.0f;
    private float rotRollVel = 0.0f;

    private Entity attachedEntity;
    private int attachedEntityId = -1;
    private double offsetX;
    private double offsetY;
    private double offsetZ;

    private int age = 0;
    private boolean dead = false;
    private float scaleModifier = 1.0f;
    private int colorOverride = -1; // -1 when the blueprint colours are used
    private int virtualId = -1; // server-side virtual ID (-1 if local/unmanaged)
    private int durationOverride = -1;
    private Boolean loopOverride = null;
    /** Components of this instance: shared with the blueprint, or private copies if they hold state. */
    private final List<VFXComponent> components;

    /** Values of the {@link VFXParams} variables (lazily allocated, zero by default). */
    private float[] params;
    /** Tints (rgb 0..1) by {@link VFXTint} slot; null entries are unset. */
    private float[][] tints;
    /** External driver (pose, visibility, variables), or null. */
    private VFXDriver driver;
    /** True once the driver wrote a frame pose: drawing uses it instead of interpolation. */
    private boolean framePose;
    private double frameX, frameY, frameZ;
    private float frameYaw, framePitch;
    private boolean visible = true;
    /** Beyond this distance from the camera the instance is not drawn (0 = no limit). */
    private float cullDistance = 0f;

    /** Creation order, used as a stable tie-breaker when sorting across effects. */
    private static long nextSequence = 0;
    private final long sequence = nextSequence++;

    public VFXInstance(VFXBlueprint blueprint, World world, double x, double y, double z) {
        this.blueprint = blueprint;
        this.world = world;
        this.posX = x;
        this.posY = y;
        this.posZ = z;
        this.prevPosX = x;
        this.prevPosY = y;
        this.prevPosZ = z;
        this.components = blueprint != null ? blueprint.createInstanceComponents() : Collections.<VFXComponent>emptyList();
        if (blueprint != null) {
            float[] spin = blueprint.getSpin();
            this.rotYawVel = spin[0] / 20f;
            this.rotPitchVel = spin[1] / 20f;
            this.rotRollVel = spin[2] / 20f;
            if (blueprint.getFadeOutTicks() > 0) {
                setParam(VFXParams.FADE, 1f);
            }
        }
    }

    public VFXInstance(VFXBlueprint blueprint, Entity entity) {
        this(blueprint, entity.worldObj, entity.posX, entity.posY, entity.posZ);
        this.attachedEntity = entity;
        this.attachedEntityId = entity.getEntityId();
        this.offsetY = blueprint != null && blueprint.getSocket() != null ? 0.0 : entity.height * 0.55;
    }

    public List<VFXComponent> getComponents() {
        return components;
    }

    public long getSequence() {
        return sequence;
    }

    public void tick() {
        if (dead) return;

        // If attached to a dead or removed entity, end the effect
        if (attachedEntity != null && (attachedEntity.isDead || attachedEntity.worldObj != world)) {
            triggerDeath();
            return;
        }

        // Resilient lookup for entities that arrive late over the network
        if (attachedEntity == null && attachedEntityId != -1 && world != null) {
            Entity target = world.getEntityByID(attachedEntityId);
            if (target != null && !target.isDead) {
                this.attachedEntity = target;
            }
        }

        prevPosX = posX;
        prevPosY = posY;
        prevPosZ = posZ;

        prevYaw = yaw;
        prevPitch = pitch;
        prevRoll = roll;
        followEntityRotation();

        if (attachedEntity == null && driver == null) {
            posX += motionX;
            posY += motionY;
            posZ += motionZ;

            yaw += rotYawVel;
            pitch += rotPitchVel;
            roll += rotRollVel;
        }

        age++;

        int maxAge = durationOverride > 0 ? durationOverride : blueprint.getDuration();
        if (finishing || (!isLooping() && age >= maxAge)) {
            int fadeDur = blueprint != null ? blueprint.getFadeOutTicks() : 0;
            if (fadeDur > 0 && fadeTicks < fadeDur) {
                // Smooth dissolve-out phase: meshes keep rendering while fade ramps 1 -> 0
                fadingOut = true;
                fadeTicks++;
                setParam(VFXParams.FADE, Math.max(0f, 1f - (float) fadeTicks / fadeDur));
            } else {
                fadingOut = false;
                if (fadeDur > 0) setParam(VFXParams.FADE, 0f);
                // Natural end: if some component still has live particles, the effect lingers until they run out
                if (lingerTicks < MAX_LINGER_TICKS && anyKeepsAlive()) {
                    lingering = true;
                    lingerTicks++;
                } else {
                    triggerDeath();
                    return;
                }
            }
        }

        float[] previous = VFXParams.swap(params);
        try {
            for (VFXComponent comp : components) {
                comp.tick(this);
            }
        } finally {
            VFXParams.swap(previous);
        }
    }

    private static final int MAX_LINGER_TICKS = 20 * 15;
    private boolean lingering = false;
    private boolean finishing = false;
    private boolean fadingOut = false;
    private int lingerTicks = 0;
    private int fadeTicks = 0;

    private boolean anyKeepsAlive() {
        for (VFXComponent comp : components) {
            if (comp.keepsAlive(this)) return true;
        }
        return false;
    }

    /** True after the effect ends, while the remaining particles complete their life. */
    public boolean isLingering() {
        return lingering;
    }

    /** True while the effect is playing its smooth fade-out tail (meshes still draw with {@code fade} 1..0). */
    public boolean isFadingOut() {
        return fadingOut;
    }

    /** Requests a natural end: no new particles, live ones run out (then the instance dies). */
    public void finish() {
        finishing = true;
    }

    private final double[] socketPos = new double[3];

    private VFXSocket socket() {
        return blueprint != null ? blueprint.getSocket() : null;
    }

    /** Interpolated effect position in the world for the current frame. */
    public double getRenderX(float partialTicks) {
        if (framePose) return frameX;
        if (attachedEntity != null) {
            if (socket() != null) {
                socket().locate(attachedEntity, partialTicks, socketPos);
                return socketPos[0] + offsetX;
            }
            return attachedEntity.lastTickPosX + (attachedEntity.posX - attachedEntity.lastTickPosX) * partialTicks + offsetX;
        }
        return prevPosX + (posX - prevPosX) * partialTicks;
    }

    public double getRenderY(float partialTicks) {
        if (framePose) return frameY;
        if (attachedEntity != null) {
            if (socket() != null) {
                socket().locate(attachedEntity, partialTicks, socketPos);
                return socketPos[1] + offsetY;
            }
            return attachedEntity.lastTickPosY + (attachedEntity.posY - attachedEntity.lastTickPosY) * partialTicks + offsetY;
        }
        return prevPosY + (posY - prevPosY) * partialTicks;
    }

    public double getRenderZ(float partialTicks) {
        if (framePose) return frameZ;
        if (attachedEntity != null) {
            if (socket() != null) {
                socket().locate(attachedEntity, partialTicks, socketPos);
                return socketPos[2] + offsetZ;
            }
            return attachedEntity.lastTickPosZ + (attachedEntity.posZ - attachedEntity.lastTickPosZ) * partialTicks + offsetZ;
        }
        return prevPosZ + (posZ - prevPosZ) * partialTicks;
    }

    /** If attached with followRotation, copies the entity rotation (local +Z axis = forward). */
    private void followEntityRotation() {
        if (attachedEntity == null || blueprint == null) return;
        String mode = blueprint.getFollowRotation();
        if ("none".equals(mode)) return;
        float headYaw = attachedEntity instanceof net.minecraft.entity.EntityLivingBase
            ? ((net.minecraft.entity.EntityLivingBase) attachedEntity).rotationYawHead : attachedEntity.rotationYaw;
        this.yaw = -headYaw;
        this.pitch = "look".equals(mode) ? attachedEntity.rotationPitch : 0f;
        if (age == 0) {
            prevYaw = yaw;
            prevPitch = pitch;
        }
    }

    /**
     * Applies the effect transform (camera-relative translation and rotation) to the current matrix.
     * Must be balanced by {@link #popTransform()}.
     */
    public void pushTransform(float partialTicks, double camX, double camY, double camZ) {
        GL11.glPushMatrix();
        GL11.glTranslated(getRenderX(partialTicks) - camX, getRenderY(partialTicks) - camY, getRenderZ(partialTicks) - camZ);

        float curYaw = getInterpolatedYaw(partialTicks);
        float curPitch = getInterpolatedPitch(partialTicks);
        float curRoll = getInterpolatedRoll(partialTicks);
        if (curYaw != 0.0f) GL11.glRotatef(curYaw, 0.0f, 1.0f, 0.0f);
        if (curPitch != 0.0f) GL11.glRotatef(curPitch, 1.0f, 0.0f, 0.0f);
        if (curRoll != 0.0f) GL11.glRotatef(curRoll, 0.0f, 0.0f, 1.0f);
    }

    public void popTransform() {
        GL11.glPopMatrix();
    }

    /** Draws a single component with the effect transform (used by the pipeline). */
    public void renderComponent(VFXComponent comp, float partialTicks, double camX, double camY, double camZ) {
        if (dead) return;
        if (fadingOut && blueprint != null && blueprint.getFadeOutTicks() > 0) {
            float fade = 1f - (Math.max(0, fadeTicks - 1) + partialTicks) / (float) blueprint.getFadeOutTicks();
            setParam(VFXParams.FADE, Math.max(0f, Math.min(1f, fade)));
        }
        float progress = getProgress(partialTicks);
        float[] previous = VFXParams.swap(params);
        pushTransform(partialTicks, camX, camY, camZ);
        try {
            comp.render(this, partialTicks, progress);
            if (GL_DEBUG) {
                int glErr = GL11.glGetError();
                if (glErr != GL11.GL_NO_ERROR) {
                    VFXEngine.LOGGER.error("[VFX] GL ERROR " + glErr + " after rendering component "
                            + comp.getClass().getName() + " for effect " + (blueprint != null ? blueprint.getId() : "null"));
                }
            }
        } finally {
            popTransform();
            VFXParams.swap(previous);
        }
    }

    private static final boolean GL_DEBUG = Boolean.getBoolean("zerosmod.vfx.glDebug");

    /** Draws every component in blueprint order (path without the pipeline). */
    public void render(float partialTicks) {
        if (dead) return;
        Entity viewEntity = Minecraft.getMinecraft().renderViewEntity;
        if (viewEntity == null) return;
        double camX = viewEntity.lastTickPosX + (viewEntity.posX - viewEntity.lastTickPosX) * partialTicks;
        double camY = viewEntity.lastTickPosY + (viewEntity.posY - viewEntity.lastTickPosY) * partialTicks;
        double camZ = viewEntity.lastTickPosZ + (viewEntity.posZ - viewEntity.lastTickPosZ) * partialTicks;
        for (VFXComponent comp : components) {
            renderComponent(comp, partialTicks, camX, camY, camZ);
        }
    }

    public boolean hasEmissive() {
        for (VFXComponent comp : components) {
            if (comp.isEmissive()) return true;
        }
        return false;
    }


    public float getProgress(float partialTicks) {
        float exactAge = age + partialTicks;
        int dur = durationOverride > 0 ? durationOverride : blueprint.getDuration();
        if (isLooping()) {
            return (exactAge % dur) / (float) dur;
        }
        return Math.min(1.0f, exactAge / (float) dur);
    }

    public boolean isLooping() {
        return loopOverride != null ? loopOverride : blueprint.isLoop();
    }

    public VFXInstance setLoopOverride(boolean loop) {
        this.loopOverride = loop;
        return this;
    }

    public Boolean getLoopOverride() {
        return loopOverride;
    }

    public VFXInstance initRotation(float yaw, float pitch, float roll) {
        this.yaw = this.prevYaw = yaw;
        this.pitch = this.prevPitch = pitch;
        this.roll = this.prevRoll = roll;
        return this;
    }

    public int getAttachedEntityId() {
        return attachedEntityId;
    }

    public VFXInstance setAttachedEntityId(int id) {
        this.attachedEntityId = id;
        return this;
    }

    public VFXBlueprint getBlueprint() {
        return blueprint;
    }

    public int getAge() {
        return age;
    }

    public void setAge(int age) {
        this.age = age;
    }

    public boolean isDead() {
        return dead;
    }

    public void setDead(boolean dead) {
        if (!this.dead && dead) {
            triggerDeath();
        } else {
            this.dead = dead;
        }
    }

    public void triggerDeath() {
        if (!this.dead) {
            this.dead = true;
            for (VFXComponent comp : components) {
                try {
                    comp.onDeath(this);
                } catch (Throwable ignored) {}
            }
        }
    }

    public void triggerRemove() {
        triggerDeath();
        for (VFXComponent comp : components) {
            try {
                comp.onRemove(this);
            } catch (Throwable ignored) {}
        }
    }

    public float getScaleModifier() {
        return scaleModifier;
    }

    public VFXInstance setScaleModifier(float scaleModifier) {
        this.scaleModifier = scaleModifier;
        return this;
    }

    public int getColorOverride() {
        return colorOverride;
    }

    public VFXInstance setColorOverride(int colorOverride) {
        this.colorOverride = colorOverride;
        return this;
    }

    public int getVirtualId() {
        return virtualId;
    }

    public VFXInstance setVirtualId(int virtualId) {
        this.virtualId = virtualId;
        return this;
    }

    public int getDurationOverride() {
        return durationOverride;
    }

    public VFXInstance setDurationOverride(int duration) {
        this.durationOverride = duration;
        return this;
    }

    public VFXInstance setPosition(double x, double y, double z) {
        this.prevPosX = this.posX;
        this.prevPosY = this.posY;
        this.prevPosZ = this.posZ;
        this.posX = x;
        this.posY = y;
        this.posZ = z;
        return this;
    }

    public VFXInstance setMotion(double mx, double my, double mz) {
        this.motionX = mx;
        this.motionY = my;
        this.motionZ = mz;
        return this;
    }

    public VFXInstance setRotation(float yaw, float pitch, float roll) {
        this.prevYaw = this.yaw;
        this.prevPitch = this.pitch;
        this.prevRoll = this.roll;
        this.yaw = yaw;
        this.pitch = pitch;
        this.roll = roll;
        return this;
    }

    public VFXInstance setRotationVelocity(float dyaw, float dpitch, float droll) {
        this.rotYawVel = dyaw;
        this.rotPitchVel = dpitch;
        this.rotRollVel = droll;
        return this;
    }

    public VFXInstance attachTo(Entity entity) {
        this.attachedEntity = entity;
        return this;
    }

    public VFXInstance detach() {
        this.attachedEntity = null;
        return this;
    }

    public VFXInstance setOffset(double x, double y, double z) {
        this.offsetX = x;
        this.offsetY = y;
        this.offsetZ = z;
        return this;
    }

    public Entity getAttachedEntity() {
        return attachedEntity;
    }

    public World getWorld() {
        return world;
    }

    public double getCurrentX() {
        if (attachedEntity != null) {
            return socket() != null ? getRenderX(1.0f) : attachedEntity.posX + offsetX;
        }
        return posX;
    }

    public double getCurrentY() {
        if (attachedEntity != null) {
            return socket() != null ? getRenderY(1.0f) : attachedEntity.posY + offsetY;
        }
        return posY;
    }

    public double getCurrentZ() {
        if (attachedEntity != null) {
            return socket() != null ? getRenderZ(1.0f) : attachedEntity.posZ + offsetZ;
        }
        return posZ;
    }

    public double getMotionX() { return motionX; }
    public double getMotionY() { return motionY; }
    public double getMotionZ() { return motionZ; }

    public float getYaw() { return yaw; }
    public float getPitch() { return pitch; }
    public float getRoll() { return roll; }

    public float getPrevYaw() { return prevYaw; }
    public float getPrevPitch() { return prevPitch; }
    public float getPrevRoll() { return prevRoll; }

    public float getInterpolatedYaw(float partialTicks) {
        if (framePose) return frameYaw;
        return prevYaw + (yaw - prevYaw) * partialTicks;
    }

    public float getInterpolatedPitch(float partialTicks) {
        if (framePose) return framePitch;
        return prevPitch + (pitch - prevPitch) * partialTicks;
    }

    public float getInterpolatedRoll(float partialTicks) {
        return prevRoll + (roll - prevRoll) * partialTicks;
    }

    public double getOffsetX() { return offsetX; }
    public double getOffsetY() { return offsetY; }
    public double getOffsetZ() { return offsetZ; }

    public int getMaxAge() {
        return durationOverride > 0 ? durationOverride : blueprint.getDuration();
    }

    // ------------------------------------------------------------------
    // Variables, tints and external drivers
    // ------------------------------------------------------------------

    /** Sets a {@link VFXParams} variable of this instance (read by expressions while it ticks or renders). */
    public VFXInstance setParam(int slot, float value) {
        if (slot < 0) return this;
        if (params == null || params.length <= slot) {
            float[] grown = new float[Math.max(slot + 1, VFXParams.count())];
            if (params != null) System.arraycopy(params, 0, grown, 0, params.length);
            params = grown;
        }
        params[slot] = value;
        return this;
    }

    public float getParam(int slot) {
        if (params != null && slot >= 0 && slot < params.length) return params[slot];
        return slot == VFXParams.FADE ? 1f : 0f;
    }

    /** Sets a tint ({@link VFXTint#PRIMARY}, {@link VFXTint#SECONDARY} or {@link VFXTint#ACCENT}); a negative rgb clears it. */
    public VFXInstance setTint(int slot, int rgb) {
        if (slot < 0 || slot >= VFXTint.COUNT) return this;
        if (rgb < 0) {
            if (tints != null) tints[slot] = null;
            return this;
        }
        if (tints == null) tints = new float[VFXTint.COUNT][];
        float[] t = tints[slot];
        if (t == null) t = tints[slot] = new float[3];
        t[0] = ((rgb >> 16) & 0xFF) / 255f;
        t[1] = ((rgb >> 8) & 0xFF) / 255f;
        t[2] = (rgb & 0xFF) / 255f;
        return this;
    }

    /** Tint of a slot as rgb 0..1, or null when unset. */
    public float[] getTint(int slot) {
        return tints != null && slot >= 0 && slot < VFXTint.COUNT ? tints[slot] : null;
    }

    public VFXInstance setDriver(VFXDriver driver) {
        this.driver = driver;
        return this;
    }

    public VFXDriver getDriver() {
        return driver;
    }

    /**
     * Calls the driver (no-op without one). On a tick call a false result (or an exception) finishes the
     * instance; on a frame call an exception hides it for this frame.
     *
     * @return the driver result (true without a driver)
     */
    public boolean drive(float partialTicks, boolean frame) {
        if (driver == null) return true;
        boolean alive;
        try {
            alive = driver.update(this, partialTicks, frame);
        } catch (Throwable t) {
            alive = false;
            if (frame) visible = false;
        }
        if (!alive && !frame) finish();
        return alive;
    }

    /** Pose used for drawing (overrides interpolation and entity attachment until the next call). */
    public VFXInstance setFramePose(double x, double y, double z, float yaw, float pitch) {
        this.frameX = x;
        this.frameY = y;
        this.frameZ = z;
        this.frameYaw = yaw;
        this.framePitch = pitch;
        this.framePose = true;
        return this;
    }

    /** Pose read by emitters and trails on the next tick (no interpolation from the previous one). */
    public VFXInstance setTickPose(double x, double y, double z, float yaw, float pitch) {
        this.posX = this.prevPosX = x;
        this.posY = this.prevPosY = y;
        this.posZ = this.prevPosZ = z;
        this.yaw = this.prevYaw = yaw;
        this.pitch = this.prevPitch = pitch;
        return this;
    }

    /** Invisible instances keep ticking but are not drawn. */
    public VFXInstance setVisible(boolean visible) {
        this.visible = visible;
        return this;
    }

    public boolean isVisible() {
        return visible;
    }

    /** Maximum drawing distance from the camera in blocks (0 = unlimited). */
    public VFXInstance setCullDistance(float distance) {
        this.cullDistance = Math.max(0f, distance);
        return this;
    }

    public float getCullDistance() {
        return cullDistance;
    }
}
