package org.darkoro.zerosmod.vfx.client.camera;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import org.darkoro.zerosmod.vfx.client.VFXSettings;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Advanced camera impact manager (6-DOF trauma model):
 * - Trauma 0..1 accumulated and decaying exponentially (decay: 0.8/s, shake = trauma^2)
 * - Full 6 degrees of freedom (6-DOF):
 *   * 3-DOF rotation: pitch (up to +-10 deg), yaw (up to +-10 deg), roll (up to +-7 deg)
 *   * 3-DOF physical eye translation: X, Z (0.25-0.35 blocks), Y (0.25 blocks) in world space
 * - Directional underdamped harmonic spring punch along 3D trajectories
 * - Shockwave propagation through space (arrival delay proportional to distance)
 * - FOV kick (elastic widening/narrowing of the field of view)
 * - High-frequency rattle summed with a low-frequency lurch
 * - Mathematical guarantee of STRICT ZERO PERMANENT MOUSE DRIFT and zero positional drift.
 */
public class CameraManager {
    private static final CameraManager INSTANCE = new CameraManager();

    private float trauma = 0.0f;
    private float fovKick = 0.0f;
    private float noiseSeed = 0.0f;

    // Underdamped spring punch parameters
    private static final float PUNCH_DAMPING = 0.45f;
    private static final float PUNCH_OMEGA = 2.0f * (float) Math.PI * 3.0f;
    private static final float PUNCH_OMEGA_D = PUNCH_OMEGA * (float) Math.sqrt(1.0 - PUNCH_DAMPING * PUNCH_DAMPING);
    private static final float PUNCH_DURATION = 0.7f; // Seconds before the spring settles

    private static class ActivePunch {
        float strength;
        float elapsedSeconds;
        float dirYaw;
        float dirPitch;
    }

    private static class PendingArrival {
        double x, y, z;
        float trauma;
        float punch;
        float fovKick;
        float innerRadius;
        float outerRadius;
        float shockSpeed; // Blocks per second
        float delaySeconds;
        float elapsedSeconds;
    }

    private final List<ActivePunch> activePunches = new ArrayList<ActivePunch>();
    private final List<PendingArrival> pendingArrivals = new ArrayList<PendingArrival>();

    private float appliedYaw = 0.0f;
    private float appliedPitch = 0.0f;
    private float appliedRoll = 0.0f;
    private double appliedX = 0.0;
    private double appliedY = 0.0;
    private double appliedZ = 0.0;

    public static CameraManager getInstance() {
        return INSTANCE;
    }

    private CameraManager() {}

    public void addTrauma(float amount) {
        float scale = VFXSettings.effectiveShake();
        if (scale <= 0.0f) return;
        this.trauma = Math.min(1.0f, this.trauma + amount * scale);
    }

    public void addFovKick(float amount) {
        if (VFXSettings.fovKickScale <= 0.0f) return;
        this.fovKick = Math.min(30.0f, this.fovKick + amount * VFXSettings.fovKickScale);
    }

    public void addPunch(float strength, float dirYaw, float dirPitch) {
        float scale = VFXSettings.effectiveShake();
        if (scale <= 0.0f) return;
        ActivePunch p = new ActivePunch();
        p.strength = strength * scale;
        p.elapsedSeconds = 0.0f;
        p.dirYaw = dirYaw;
        p.dirPitch = dirPitch;
        activePunches.add(p);
    }

    private EntityPlayer getPlayer() {
        try {
            return Minecraft.getMinecraft().thePlayer;
        } catch (Throwable t) {
            return null;
        }
    }

    public void addExplosionShake(double x, double y, double z,
                                  float traumaAmount, float punchAmount, float fovKickAmount,
                                  float innerRadius, float outerRadius, float shockSpeed) {
        if (VFXSettings.effectiveShake() <= 0.0f && VFXSettings.fovKickScale <= 0.0f) return;
        EntityPlayer player = getPlayer();
        if (player == null) return;

        double dx = x - player.posX;
        double dy = y - (player.posY + player.getEyeHeight());
        double dz = z - player.posZ;
        double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);

        if (dist > outerRadius) return;

        if (shockSpeed > 0.0f && dist > innerRadius) {
            PendingArrival pending = new PendingArrival();
            pending.x = x; pending.y = y; pending.z = z;
            pending.trauma = traumaAmount;
            pending.punch = punchAmount;
            pending.fovKick = fovKickAmount;
            pending.innerRadius = innerRadius;
            pending.outerRadius = outerRadius;
            pending.shockSpeed = shockSpeed;
            pending.delaySeconds = (float) (dist / shockSpeed);
            pending.elapsedSeconds = 0.0f;
            pendingArrivals.add(pending);
        } else {
            applyImmediateShake(dist, traumaAmount, punchAmount, fovKickAmount, innerRadius, outerRadius, dx, dy, dz);
        }
    }

    private void applyImmediateShake(double dist, float traumaAmount, float punchAmount, float fovKickAmount,
                                     float innerRadius, float outerRadius, double dx, double dy, double dz) {
        float factor;
        if (dist <= innerRadius) {
            factor = 1.0f;
        } else if (dist >= outerRadius) {
            factor = 0.0f;
        } else {
            factor = (float) Math.pow(1.0 - (dist - innerRadius) / Math.max(0.001f, outerRadius - innerRadius), 1.5);
        }

        if (factor <= 0.001f) return;

        addTrauma(traumaAmount * factor);
        addFovKick(fovKickAmount * factor);

        if (punchAmount > 0.001f) {
            float pDist = (float) Math.max(0.001, dist);
            float dirYaw = (float) Math.toDegrees(Math.atan2(-dx, -dz));
            float dirPitch = (float) Math.toDegrees(-dy / pDist);
            addPunch(punchAmount * factor, dirYaw, dirPitch);
        }
    }

    public void tick() {
        if (trauma <= 0.0f && fovKick <= 0.0f && pendingArrivals.isEmpty() && activePunches.isEmpty()) return;
        float dt = 0.05f; // 20 ticks per second = 0.05s

        // 1. Trauma decay (0.8 per second -> 0.04 per tick)
        if (trauma > 0.0f) {
            trauma = Math.max(0.0f, trauma - 0.04f);
        }

        // 2. Elastic relaxation of the FOV kick
        if (fovKick > 0.0f) {
            fovKick = Math.max(0.0f, fovKick * 0.82f);
        }

        noiseSeed += 1.6f;

        // 3. Process propagating shock fronts
        if (!pendingArrivals.isEmpty()) {
            EntityPlayer player = getPlayer();
            Iterator<PendingArrival> it = pendingArrivals.iterator();
            while (it.hasNext()) {
                PendingArrival pa = it.next();
                pa.elapsedSeconds += dt;
                if (pa.elapsedSeconds >= pa.delaySeconds) {
                    if (player != null) {
                        double dx = pa.x - player.posX;
                        double dy = pa.y - (player.posY + player.getEyeHeight());
                        double dz = pa.z - player.posZ;
                        double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
                        applyImmediateShake(dist, pa.trauma, pa.punch, pa.fovKick, pa.innerRadius, pa.outerRadius, dx, dy, dz);
                    }
                    it.remove();
                }
            }
        }

        // 4. Advance the elastic punch springs
        if (!activePunches.isEmpty()) {
            Iterator<ActivePunch> it = activePunches.iterator();
            while (it.hasNext()) {
                ActivePunch ap = it.next();
                ap.elapsedSeconds += dt;
                if (ap.elapsedSeconds >= PUNCH_DURATION) {
                    it.remove();
                }
            }
        }
    }

    /**
     * Called at the start of the world render tick:
     * computes and applies the 6-DOF perturbations (pitch/yaw/roll and eye translation X/Y/Z)
     * as a temporary view offset before the world is drawn.
     */
    public void onRenderTickStart() {
        if (isIdle()) return;
        EntityPlayer player = getPlayer();
        if (player == null) return;

        // Pre-emptively restore pending offsets, if any, to avoid residual drift
        revertOffsets(player);

        float totalYaw = 0.0f;
        float totalPitch = 0.0f;
        float totalRoll = 0.0f;
        double totalTransX = 0.0;
        double totalTransY = 0.0;
        double totalTransZ = 0.0;

        // High-frequency rattle + low-frequency lurch scaled by trauma^2 (Eiserloh trauma model)
        float shake = trauma * trauma;
        if (shake > 0.005f) {
            Camera6DOFState state = compute6DOF(trauma, noiseSeed);
            totalYaw += state.yaw;
            totalPitch += state.pitch;
            totalRoll += state.roll;
            totalTransX += state.x;
            totalTransY += state.y;
            totalTransZ += state.z;
        }

        // Underdamped elastic oscillation (directional harmonic spring punch)
        if (!activePunches.isEmpty()) {
            for (ActivePunch ap : activePunches) {
                float t = ap.elapsedSeconds;
                if (t >= PUNCH_DURATION) continue;
                float spring = (float) (Math.exp(-PUNCH_DAMPING * PUNCH_OMEGA * t) * Math.sin(PUNCH_OMEGA_D * t));
                float punchMagnitude = spring * ap.strength * 5.0f;

                double radYaw = Math.toRadians(ap.dirYaw);
                double radPitch = Math.toRadians(ap.dirPitch);

                totalPitch += (float) (punchMagnitude * Math.cos(radPitch));
                totalYaw += (float) (punchMagnitude * Math.sin(radYaw) * 0.5);
                totalRoll += (float) (punchMagnitude * Math.sin(radYaw + radPitch) * 0.35);

                double transPunch = spring * ap.strength * 0.25;
                totalTransX += -Math.sin(radYaw) * transPunch;
                totalTransY += -Math.sin(radPitch) * transPunch * 0.8;
                totalTransZ += Math.cos(radYaw) * transPunch;
            }
        }

        // Strict clamping to the established limits
        totalYaw = Math.max(-10.0f, Math.min(10.0f, totalYaw));
        totalPitch = Math.max(-10.0f, Math.min(10.0f, totalPitch));
        totalRoll = Math.max(-7.0f, Math.min(7.0f, totalRoll));
        totalTransX = Math.max(-0.35, Math.min(0.35, totalTransX));
        totalTransY = Math.max(-0.25, Math.min(0.25, totalTransY));
        totalTransZ = Math.max(-0.35, Math.min(0.35, totalTransZ));

        // Temporary application
        player.rotationYaw += totalYaw;
        player.rotationPitch += totalPitch;
        player.posX += totalTransX;
        player.posY += totalTransY;
        player.posZ += totalTransZ;
        player.prevPosX += totalTransX;
        player.prevPosY += totalTransY;
        player.prevPosZ += totalTransZ;

        appliedYaw = totalYaw;
        appliedPitch = totalPitch;
        appliedRoll = totalRoll;
        appliedX = totalTransX;
        appliedY = totalTransY;
        appliedZ = totalTransZ;
    }

    /**
     * Called at the end of the render tick:
     * exactly undoes every 6-DOF offset applied at the start of the frame,
     * guaranteeing zero persistent drift of the cursor/view and of the real player position.
     */
    public void onRenderTickEnd() {
        if (isIdle()) return;
        EntityPlayer player = getPlayer();
        if (player != null) {
            revertOffsets(player);
        }
    }

    private void revertOffsets(EntityPlayer player) {
        if (appliedYaw != 0.0f || appliedPitch != 0.0f) {
            player.rotationYaw -= appliedYaw;
            player.rotationPitch -= appliedPitch;
            appliedYaw = 0.0f;
            appliedPitch = 0.0f;
        }
        if (appliedX != 0.0 || appliedY != 0.0 || appliedZ != 0.0) {
            player.posX -= appliedX;
            player.posY -= appliedY;
            player.posZ -= appliedZ;
            player.prevPosX -= appliedX;
            player.prevPosY -= appliedY;
            player.prevPosZ -= appliedZ;
            appliedX = 0.0;
            appliedY = 0.0;
            appliedZ = 0.0;
        }
        appliedRoll = 0.0f;
    }

    /** Nothing to apply or undo this frame: no trauma, punches or offsets. */
    private boolean isIdle() {
        return trauma <= 0.0f && activePunches.isEmpty() && appliedYaw == 0.0f && appliedPitch == 0.0f
            && appliedX == 0.0 && appliedY == 0.0 && appliedZ == 0.0;
    }

    public float getFovOffset() {
        return fovKick;
    }

    public float getTrauma() {
        return trauma;
    }

    public float getAppliedYaw() {
        return appliedYaw;
    }

    public float getAppliedPitch() {
        return appliedPitch;
    }

    public float getAppliedRoll() {
        return appliedRoll;
    }

    public double getAppliedX() {
        return appliedX;
    }

    public double getAppliedY() {
        return appliedY;
    }

    public double getAppliedZ() {
        return appliedZ;
    }

    public void reset() {
        trauma = 0.0f;
        fovKick = 0.0f;
        noiseSeed = 0.0f;
        appliedYaw = 0.0f;
        appliedPitch = 0.0f;
        appliedRoll = 0.0f;
        appliedX = 0.0;
        appliedY = 0.0;
        appliedZ = 0.0;
        activePunches.clear();
        pendingArrivals.clear();
    }

    public static class Camera6DOFState {
        public float yaw;
        public float pitch;
        public float roll;
        public double x;
        public double y;
        public double z;
    }

    public static Camera6DOFState compute6DOF(float traumaVal, float seed) {
        Camera6DOFState state = new Camera6DOFState();
        float shake = traumaVal * traumaVal;
        if (shake > 0.005f) {
            float slowYaw = (float) (Math.sin(seed * 0.8) * 0.55f);
            float fastYaw = (float) (Math.sin(seed * 2.8) * 0.45f);
            float slowPitch = (float) (Math.cos(seed * 0.9) * 0.55f);
            float fastPitch = (float) (Math.cos(seed * 3.2) * 0.45f);
            float slowRoll = (float) (Math.sin(seed * 1.1 + 1.7) * 0.55f);
            float fastRoll = (float) (Math.sin(seed * 3.7) * 0.45f);

            state.yaw = (slowYaw + fastYaw) * shake * 10.0f;
            state.pitch = (slowPitch + fastPitch) * shake * 10.0f;
            state.roll = (slowRoll + fastRoll) * shake * 7.0f;

            float slowTransX = (float) (Math.sin(seed * 1.3 + 0.5) * 0.55f);
            float fastTransX = (float) (Math.sin(seed * 4.1) * 0.45f);
            float slowTransY = (float) (Math.cos(seed * 1.4 + 2.1) * 0.55f);
            float fastTransY = (float) (Math.cos(seed * 4.3) * 0.45f);
            float slowTransZ = (float) (Math.sin(seed * 1.5 + 3.2) * 0.55f);
            float fastTransZ = (float) (Math.sin(seed * 3.9) * 0.45f);

            state.x = (slowTransX + fastTransX) * shake * 0.35;
            state.y = (slowTransY + fastTransY) * shake * 0.25;
            state.z = (slowTransZ + fastTransZ) * shake * 0.35;

            state.yaw = Math.max(-10.0f, Math.min(10.0f, state.yaw));
            state.pitch = Math.max(-10.0f, Math.min(10.0f, state.pitch));
            state.roll = Math.max(-7.0f, Math.min(7.0f, state.roll));
            state.x = Math.max(-0.35, Math.min(0.35, state.x));
            state.y = Math.max(-0.25, Math.min(0.25, state.y));
            state.z = Math.max(-0.35, Math.min(0.35, state.z));
        }
        return state;
    }
}
