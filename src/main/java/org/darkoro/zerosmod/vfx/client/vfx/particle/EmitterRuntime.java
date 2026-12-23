package org.darkoro.zerosmod.vfx.client.vfx.particle;

import org.darkoro.zerosmod.vfx.client.VFXSettings;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * State of an emitter for a single effect instance: particle pool, spawn accumulators,
 * child emitters of events. Fixed-step simulation (one tick = 1/20 s) independent of rendering.
 * No OpenGL calls: testable without a client.
 */
public final class EmitterRuntime {

    public static final float DT = 0.05f;

    public final EmitterDef def;
    public final ParticlePool pool;
    final Random rand;
    private final SimContext ctx = new SimContext();

    private float spawnAccumulator;
    private int ticks;
    private int burstIndex;

    /** Event children, in the same coordinate space as the parent. */
    public final List<EmitterRuntime> children = new ArrayList<>();

    /** Anchor of the coordinate system (effect position at birth, in world space). */
    double anchorX, anchorY, anchorZ;
    boolean anchored;

    /** Current origin and rotation of the effect (updated every tick). */
    private double originX, originY, originZ;
    private double motionX, motionY, motionZ;
    private float yaw, pitch, roll;
    private float scale = 1f;

    private final float[] tmp = new float[3];
    private final float[] dir = new float[3];
    /** Instance tint for the spawn colour (see {@link EmitterDef#tint}), or null. */
    private float[] tintRgb;
    /** Progress of the last scheduled spawn, for spawn-time expressions. */
    private float spawnProgress;

    /**
     * Instance tints (indexed by {@link org.darkoro.zerosmod.vfx.client.vfx.VFXTint} slot, entries may be null)
     * used for the spawn colour of this emitter and of its event children.
     */
    public void setTints(float[] primary, float[] secondary, float[] accent) {
        int slot = def.tint.slot;
        tintRgb = slot == 0 ? primary : slot == 1 ? secondary : slot == 2 ? accent : null;
        for (EmitterRuntime c : children) c.setTints(primary, secondary, accent);
    }

    public EmitterRuntime(EmitterDef def, long seed) {
        this.def = def;
        this.pool = new ParticlePool(def.capacity, def.needsTrail() ? def.trailLength : 0);
        this.rand = new Random(seed);
        for (EmitterDef.Event ev : def.events) {
            children.add(new EmitterRuntime(ev.child, seed * 31 + children.size() + 1));
        }
    }

    /** Updates where the effect is (world space) before the tick. */
    public void setTransform(double x, double y, double z, float yaw, float pitch, float roll, float scale,
                             double motionX, double motionY, double motionZ) {
        if (!anchored) {
            anchorX = x;
            anchorY = y;
            anchorZ = z;
            anchored = true;
            for (EmitterRuntime c : children) c.anchorFrom(this);
        }
        originX = x;
        originY = y;
        originZ = z;
        this.yaw = yaw;
        this.pitch = pitch;
        this.roll = roll;
        this.scale = scale;
        this.motionX = motionX;
        this.motionY = motionY;
        this.motionZ = motionZ;
        for (EmitterRuntime c : children) c.copyTransform(this);
    }

    private void anchorFrom(EmitterRuntime parent) {
        anchorX = parent.anchorX;
        anchorY = parent.anchorY;
        anchorZ = parent.anchorZ;
        anchored = true;
        for (EmitterRuntime c : children) c.anchorFrom(this);
    }

    private void copyTransform(EmitterRuntime p) {
        originX = p.originX;
        originY = p.originY;
        originZ = p.originZ;
        yaw = p.yaw;
        pitch = p.pitch;
        roll = p.roll;
        scale = p.scale;
        motionX = p.motionX;
        motionY = p.motionY;
        motionZ = p.motionZ;
        for (EmitterRuntime c : children) c.copyTransform(this);
    }

    /** Effect origin in particle space. */
    private float ox() {
        return def.localSpace ? 0f : (float) (originX - anchorX);
    }

    private float oy() {
        return def.localSpace ? 0f : (float) (originY - anchorY);
    }

    private float oz() {
        return def.localSpace ? 0f : (float) (originZ - anchorZ);
    }

    public boolean isAlive() {
        if (pool.count > 0) return true;
        for (EmitterRuntime c : children) if (c.isAlive()) return true;
        return false;
    }

    public int totalParticles() {
        int n = pool.count;
        for (EmitterRuntime c : children) n += c.totalParticles();
        return n;
    }

    // ------------------------------------------------------------------
    // Simulation
    // ------------------------------------------------------------------

    /**
     * One simulation step.
     * @param progress component progress 0..1 (for the rate curve)
     * @param spawning false when the effect is over: live particles complete their life
     */
    public void tick(World world, float progress, boolean spawning) {
        if (spawning && (def.spawnTicks < 0 || ticks < def.spawnTicks)) spawnScheduled(progress);
        ticks++;
        step(world);
    }

    private void spawnScheduled(float progress) {
        spawnProgress = progress;
        float density = VFXSettings.densityFor(def.optional);
        while (burstIndex < def.bursts.length && def.bursts[burstIndex][0] <= ticks) {
            int n = Math.round(def.bursts[burstIndex][1] * density);
            for (int k = 0; k < n; k++) spawnOne(null);
            burstIndex++;
        }
        if (def.rate != null) {
            spawnAccumulator += Math.max(0f, def.rate.eval1(progress)) * DT * density;
            int n = (int) spawnAccumulator;
            spawnAccumulator -= n;
            for (int k = 0; k < n; k++) spawnOne(null);
        }
    }

    private void step(World world) {
        ctx.dt = DT;
        ctx.time = ticks * DT;
        ctx.originX = ox();
        ctx.originY = oy();
        ctx.originZ = oz();
        ctx.anchorX = anchorX;
        ctx.anchorY = anchorY;
        ctx.anchorZ = anchorZ;
        ctx.local = def.localSpace;
        ctx.world = world;
        ctx.scale = scale;
        ctx.hitCount = 0;

        ParticlePool p = pool;
        for (int i = 0; i < p.count; i++) {
            p.px[i] = p.x[i];
            p.py[i] = p.y[i];
            p.pz[i] = p.z[i];
        }

        for (ParticleModule m : def.forces) m.apply(p, ctx);

        for (int i = 0; i < p.count; i++) {
            float mul = 1f;
            if (def.speedOverLife != null) {
                mul = def.speedOverLife.eval1(Math.min(1f, p.age[i] / p.life[i]));
            }
            p.x[i] += p.vx[i] * DT * mul;
            p.y[i] += p.vy[i] * DT * mul;
            p.z[i] += p.vz[i] * DT * mul;
            p.rot[i] += p.spin[i] * DT;
            p.age[i] += DT;
        }

        for (ParticleModule m : def.afterIntegrate) m.apply(p, ctx);

        for (int i = 0; i < p.count; i++) p.pushTrail(i);

        // Collision events (indices are valid: nothing removed yet)
        if (ctx.hitCount > 0) {
            for (int e = 0; e < def.events.size(); e++) {
                EmitterDef.Event ev = def.events.get(e);
                if (ev.trigger != EmitterDef.EventTrigger.COLLISION) continue;
                for (int h = 0; h < ctx.hitCount; h++) {
                    int i = ctx.hits[h];
                    if (p.collisions[i] <= ev.maxPerParticle) fire(e, ev, i);
                }
            }
        }

        // Death: events, then removal
        for (int i = p.count - 1; i >= 0; i--) {
            if (p.age[i] >= p.life[i]) {
                for (int e = 0; e < def.events.size(); e++) {
                    EmitterDef.Event ev = def.events.get(e);
                    if (ev.trigger == EmitterDef.EventTrigger.DEATH) fire(e, ev, i);
                }
                p.remove(i);
            }
        }

        for (EmitterRuntime c : children) {
            c.ticks++;
            c.step(world);
        }
    }

    private void fire(int eventIndex, EmitterDef.Event ev, int i) {
        if (ev.chance < 1f && rand.nextFloat() > ev.chance) return;
        EmitterRuntime child = children.get(eventIndex);
        for (int k = 0; k < ev.count; k++) {
            child.spawnAt(pool.x[i], pool.y[i], pool.z[i],
                pool.vx[i] * ev.inherit, pool.vy[i] * ev.inherit, pool.vz[i] * ev.inherit);
        }
    }

    /** Spawns a child particle at a point (parent space), with extra velocity. */
    void spawnAt(float x, float y, float z, float vx, float vy, float vz) {
        int i = spawnOne(new float[]{x, y, z});
        if (i >= 0) {
            pool.vx[i] += vx;
            pool.vy[i] += vy;
            pool.vz[i] += vz;
        }
    }

    /** Spawns a particle; at != null places it there instead of sampling the shape. */
    private int spawnOne(float[] at) {
        ParticlePool p = pool;
        if (p.isFull()) return -1;
        float s = scale;

        // Point in the shape (effect local space)
        sampleShape(tmp);
        float lx = (tmp[0] + def.offset[0]) * s;
        float ly = (tmp[1] + def.offset[1]) * s;
        float lz = (tmp[2] + def.offset[2]) * s;

        // Velocity direction in local space
        sampleDirection(tmp, dir);
        float speed = range(def.speed) * s;
        float vx = dir[0] * speed, vy = dir[1] * speed, vz = dir[2] * speed;

        if (!def.localSpace) {
            float[] rp = rotate(lx, ly, lz);
            lx = rp[0];
            ly = rp[1];
            lz = rp[2];
            float[] rv = rotate(vx, vy, vz);
            vx = rv[0];
            vy = rv[1];
            vz = rv[2];
        }

        float px, py, pz;
        if (at != null) {
            px = at[0];
            py = at[1];
            pz = at[2];
            if (def.shape != EmitterDef.ShapeType.POINT) {
                px += lx;
                py += ly;
                pz += lz;
            }
        } else {
            px = ox() + lx;
            py = oy() + ly;
            pz = oz() + lz;
        }

        int i = p.add(px, py, pz);
        if (def.inheritVelocity != 0f && at == null) {
            vx += (float) motionX * 20f * def.inheritVelocity;
            vy += (float) motionY * 20f * def.inheritVelocity;
            vz += (float) motionZ * 20f * def.inheritVelocity;
        }
        p.vx[i] = vx;
        p.vy[i] = vy;
        p.vz[i] = vz;
        p.life[i] = Math.max(DT, range(def.life));
        p.size[i] = range(def.size) * s;
        p.rot[i] = range(def.rotation);
        p.spin[i] = range(def.spin);
        p.seed[i] = rand.nextFloat();
        if (def.colorB != null) {
            float t = rand.nextFloat();
            p.r[i] = def.color[0] + (def.colorB[0] - def.color[0]) * t;
            p.g[i] = def.color[1] + (def.colorB[1] - def.color[1]) * t;
            p.b[i] = def.color[2] + (def.colorB[2] - def.color[2]) * t;
        } else {
            p.r[i] = def.color[0];
            p.g[i] = def.color[1];
            p.b[i] = def.color[2];
        }
        if (tintRgb != null && def.tint.isActive()) {
            float m = def.tint.mix;
            p.r[i] += (tintRgb[0] - p.r[i]) * m;
            p.g[i] += (tintRgb[1] - p.g[i]) * m;
            p.b[i] += (tintRgb[2] - p.b[i]) * m;
        }
        p.pushTrail(i);

        for (int e = 0; e < def.events.size(); e++) {
            EmitterDef.Event ev = def.events.get(e);
            if (ev.trigger == EmitterDef.EventTrigger.SPAWN) fire(e, ev, i);
        }
        return i;
    }

    private float range(float[] r) {
        return r[0] == r[1] ? r[0] : r[0] + rand.nextFloat() * (r[1] - r[0]);
    }

    private void randomUnit(float[] out) {
        float z = rand.nextFloat() * 2f - 1f;
        float a = rand.nextFloat() * (float) Math.PI * 2f;
        float r = (float) Math.sqrt(Math.max(0f, 1f - z * z));
        out[0] = r * (float) Math.cos(a);
        out[1] = z;
        out[2] = r * (float) Math.sin(a);
    }

    private final float[] lineEnd = new float[3];

    /** Random point in the shape, before offset and scale. */
    private void sampleShape(float[] out) {
        float rad = def.radius;
        switch (def.shape) {
            case SPHERE: {
                randomUnit(out);
                float d = def.shell ? rad : rad * (float) Math.cbrt(rand.nextFloat());
                out[0] *= d;
                out[1] *= d;
                out[2] *= d;
                break;
            }
            case RING:
            case DISC: {
                float a = rand.nextFloat() * (float) Math.PI * 2f;
                float d = def.shape == EmitterDef.ShapeType.RING || def.shell ? rad : rad * (float) Math.sqrt(rand.nextFloat());
                planeAround(def.axis, (float) Math.cos(a) * d, (float) Math.sin(a) * d, out);
                break;
            }
            case BOX:
                out[0] = (rand.nextFloat() - 0.5f) * def.boxSize[0];
                out[1] = (rand.nextFloat() - 0.5f) * def.boxSize[1];
                out[2] = (rand.nextFloat() - 0.5f) * def.boxSize[2];
                break;
            case CONE: {
                float a = rand.nextFloat() * (float) Math.PI * 2f;
                float d = rad * (float) Math.sqrt(rand.nextFloat());
                planeAround(def.axis, (float) Math.cos(a) * d, (float) Math.sin(a) * d, out);
                break;
            }
            case LINE: {
                float t = rand.nextFloat();
                float[] end = def.lineEnd;
                if (def.lineEndSpec != null) {
                    def.lineEndSpec.evalInto(spawnProgress, lineEnd);
                    end = lineEnd;
                }
                out[0] = end[0] * t;
                out[1] = end[1] * t;
                out[2] = end[2] * t;
                break;
            }
            case POINT:
            default:
                out[0] = out[1] = out[2] = 0f;
        }
    }

    /** Initial (unit) direction from the sampled point. */
    private void sampleDirection(float[] point, float[] out) {
        switch (def.velocityMode) {
            case NONE:
                out[0] = out[1] = out[2] = 0f;
                return;
            case DIRECTION:
                coneAround(def.direction, def.spread, out);
                return;
            case CONE:
                coneAround(def.axis, def.coneAngle, out);
                return;
            case RADIAL:
            default: {
                float len = (float) Math.sqrt(point[0] * point[0] + point[1] * point[1] + point[2] * point[2]);
                if (len < 1e-4f) {
                    randomUnit(out);
                } else {
                    out[0] = point[0] / len;
                    out[1] = point[1] / len;
                    out[2] = point[2] / len;
                }
                if (def.spread > 0f) {
                    float[] base = {out[0], out[1], out[2]};
                    coneAround(base, def.spread, out);
                }
            }
        }
    }

    /** Random direction inside a cone of half-angle angleDeg around axis. */
    private void coneAround(float[] axis, float angleDeg, float[] out) {
        float cosMax = (float) Math.cos(Math.toRadians(Math.max(0f, Math.min(180f, angleDeg))));
        float z = cosMax + rand.nextFloat() * (1f - cosMax);
        float a = rand.nextFloat() * (float) Math.PI * 2f;
        float r = (float) Math.sqrt(Math.max(0f, 1f - z * z));
        float lx = r * (float) Math.cos(a), ly = r * (float) Math.sin(a);
        // Orthonormal basis around the axis
        float[] t = perpendicular(axis);
        float bx = axis[1] * t[2] - axis[2] * t[1];
        float by = axis[2] * t[0] - axis[0] * t[2];
        float bz = axis[0] * t[1] - axis[1] * t[0];
        out[0] = t[0] * lx + bx * ly + axis[0] * z;
        out[1] = t[1] * lx + by * ly + axis[1] * z;
        out[2] = t[2] * lx + bz * ly + axis[2] * z;
    }

    private static void planeAround(float[] axis, float u, float v, float[] out) {
        float[] t = perpendicular(axis);
        float bx = axis[1] * t[2] - axis[2] * t[1];
        float by = axis[2] * t[0] - axis[0] * t[2];
        float bz = axis[0] * t[1] - axis[1] * t[0];
        out[0] = t[0] * u + bx * v;
        out[1] = t[1] * u + by * v;
        out[2] = t[2] * u + bz * v;
    }

    private static float[] perpendicular(float[] a) {
        float[] ref = Math.abs(a[1]) < 0.9f ? new float[]{0f, 1f, 0f} : new float[]{1f, 0f, 0f};
        float x = a[1] * ref[2] - a[2] * ref[1];
        float y = a[2] * ref[0] - a[0] * ref[2];
        float z = a[0] * ref[1] - a[1] * ref[0];
        float len = (float) Math.sqrt(x * x + y * y + z * z);
        return new float[]{x / len, y / len, z / len};
    }

    /** Rotates a vector like the instance transform: yaw (Y), then pitch (X), then roll (Z). */
    float[] rotate(float x, float y, float z) {
        return rotate(x, y, z, yaw, pitch, roll);
    }

    public static float[] rotate(float x, float y, float z, float yawDeg, float pitchDeg, float rollDeg) {
        if (rollDeg != 0f) {
            double r = Math.toRadians(rollDeg);
            float c = (float) Math.cos(r), s = (float) Math.sin(r);
            float nx = x * c - y * s, ny = x * s + y * c;
            x = nx;
            y = ny;
        }
        if (pitchDeg != 0f) {
            double r = Math.toRadians(pitchDeg);
            float c = (float) Math.cos(r), s = (float) Math.sin(r);
            float ny = y * c - z * s, nz = y * s + z * c;
            y = ny;
            z = nz;
        }
        if (yawDeg != 0f) {
            double r = Math.toRadians(yawDeg);
            float c = (float) Math.cos(r), s = (float) Math.sin(r);
            float nx = x * c + z * s, nz = -x * s + z * c;
            x = nx;
            z = nz;
        }
        return new float[]{x, y, z};
    }

    // Accessors for the renderer
    public double getAnchorX() { return anchorX; }
    public double getAnchorY() { return anchorY; }
    public double getAnchorZ() { return anchorZ; }
    public float getYaw() { return yaw; }
    public float getPitch() { return pitch; }
    public float getRoll() { return roll; }
    public float getScale() { return scale; }
    public int getTicks() { return ticks; }
}
