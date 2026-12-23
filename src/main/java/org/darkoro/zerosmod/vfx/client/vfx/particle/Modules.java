package org.darkoro.zerosmod.vfx.client.vfx.particle;

import com.google.gson.JsonObject;
import org.darkoro.zerosmod.vfx.client.vfx.JsonFields;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

/**
 * Built-in modules. Units: blocks, seconds, blocks/second. Centres and radii are relative to the
 * effect centre and multiplied by the instance scale.
 */
public final class Modules {

    private Modules() {}

    static void registerBuiltins() {
        ModuleRegistry.registerBuiltin("gravity", Gravity::parse);
        ModuleRegistry.registerBuiltin("force", Force::parse);
        ModuleRegistry.registerBuiltin("drag", Drag::parse);
        ModuleRegistry.registerBuiltin("damping", Drag::parse);
        ModuleRegistry.registerBuiltin("wind", Wind::parse);
        ModuleRegistry.registerBuiltin("vortex", Vortex::parse);
        ModuleRegistry.registerBuiltin("orbit", Vortex::parse);
        ModuleRegistry.registerBuiltin("attract", Attract::parse);
        ModuleRegistry.registerBuiltin("turbulence", Turbulence::parse);
        ModuleRegistry.registerBuiltin("noise", Turbulence::parse);
        ModuleRegistry.registerBuiltin("limit_speed", LimitSpeed::parse);
        ModuleRegistry.registerBuiltin("buoyancy", Buoyancy::parse);
        ModuleRegistry.registerBuiltin("collide_world", CollideWorld::parse);
        ModuleRegistry.registerBuiltin("collide_ground", CollideGround::parse);
        ModuleRegistry.registerBuiltin("kill_volume", KillVolume::parse);
    }

    /** Constant downward acceleration (or along "direction"). */
    public static final class Gravity implements ParticleModule {
        final float ax, ay, az;

        Gravity(float g, float[] dir) {
            float[] d = JsonFields.normalize(dir);
            ax = d[0] * g;
            ay = d[1] * g;
            az = d[2] * g;
        }

        static ParticleModule parse(JsonObject o) {
            return new Gravity(JsonFields.f(o, "g", JsonFields.f(o, "strength", 9.8f)),
                JsonFields.vec3(o, "direction", new float[]{0f, -1f, 0f}));
        }

        @Override
        public void apply(ParticlePool p, SimContext c) {
            float dx = ax * c.dt, dy = ay * c.dt, dz = az * c.dt;
            for (int i = 0; i < p.count; i++) {
                p.vx[i] += dx;
                p.vy[i] += dy;
                p.vz[i] += dz;
            }
        }
    }

    /** Constant push in any direction. */
    public static final class Force implements ParticleModule {
        final float[] f;

        Force(float[] f) {
            this.f = f;
        }

        static ParticleModule parse(JsonObject o) {
            return new Force(JsonFields.vec3(o, "vector", JsonFields.vec3(o, "force", new float[]{0f, 1f, 0f})));
        }

        @Override
        public void apply(ParticlePool p, SimContext c) {
            for (int i = 0; i < p.count; i++) {
                p.vx[i] += f[0] * c.dt;
                p.vy[i] += f[1] * c.dt;
                p.vz[i] += f[2] * c.dt;
            }
        }
    }

    /** Air drag: velocity decays exponentially (k per second). */
    public static final class Drag implements ParticleModule {
        final float k;

        Drag(float k) {
            this.k = k;
        }

        static ParticleModule parse(JsonObject o) {
            return new Drag(JsonFields.f(o, "k", JsonFields.f(o, "strength", 1.5f)));
        }

        @Override
        public void apply(ParticlePool p, SimContext c) {
            float m = (float) Math.exp(-k * c.dt);
            for (int i = 0; i < p.count; i++) {
                p.vx[i] *= m;
                p.vy[i] *= m;
                p.vz[i] *= m;
            }
        }
    }

    /** Gusty wind: drags particles towards the wind velocity, which pulses with noise. */
    public static final class Wind implements ParticleModule {
        final float[] wind;
        final float gust, response;

        Wind(float[] wind, float gust, float response) {
            this.wind = wind;
            this.gust = gust;
            this.response = response;
        }

        static ParticleModule parse(JsonObject o) {
            return new Wind(JsonFields.vec3(o, "vector", new float[]{2f, 0f, 0f}),
                JsonFields.f(o, "gust", 0.5f), JsonFields.f(o, "response", 1.0f));
        }

        @Override
        public void apply(ParticlePool p, SimContext c) {
            float g = 1f + gust * CurlNoise.noise(c.time * 0.7f, 3.1f, 7.7f) * 2f;
            float k = 1f - (float) Math.exp(-response * c.dt);
            float wx = wind[0] * g, wy = wind[1] * g, wz = wind[2] * g;
            for (int i = 0; i < p.count; i++) {
                p.vx[i] += (wx - p.vx[i]) * k;
                p.vy[i] += (wy - p.vy[i]) * k;
                p.vz[i] += (wz - p.vz[i]) * k;
            }
        }
    }

    /**
     * Vortex around an axis: tangential push (rotation), radial towards the axis (pull) and along the axis (lift).
     * Negative values reverse the direction.
     */
    public static final class Vortex implements ParticleModule {
        final float[] axis, center;
        final float strength, pull, lift;

        Vortex(float[] axis, float[] center, float strength, float pull, float lift) {
            this.axis = JsonFields.normalize(axis);
            this.center = center;
            this.strength = strength;
            this.pull = pull;
            this.lift = lift;
        }

        static ParticleModule parse(JsonObject o) {
            return new Vortex(JsonFields.vec3(o, "axis", new float[]{0f, 1f, 0f}),
                JsonFields.vec3(o, "center", new float[]{0f, 0f, 0f}),
                JsonFields.f(o, "strength", 4f), JsonFields.f(o, "pull", 0f), JsonFields.f(o, "lift", 0f));
        }

        @Override
        public void apply(ParticlePool p, SimContext c) {
            float cx = c.originX + center[0] * c.scale, cy = c.originY + center[1] * c.scale, cz = c.originZ + center[2] * c.scale;
            float ax = axis[0], ay = axis[1], az = axis[2];
            for (int i = 0; i < p.count; i++) {
                float rx = p.x[i] - cx, ry = p.y[i] - cy, rz = p.z[i] - cz;
                float along = rx * ax + ry * ay + rz * az;
                rx -= ax * along;
                ry -= ay * along;
                rz -= az * along;
                float d = (float) Math.sqrt(rx * rx + ry * ry + rz * rz);
                if (d < 1e-4f) continue;
                rx /= d;
                ry /= d;
                rz /= d;
                // tangent = axis x radial
                float tx = ay * rz - az * ry, ty = az * rx - ax * rz, tz = ax * ry - ay * rx;
                p.vx[i] += (tx * strength - rx * pull + ax * lift) * c.dt;
                p.vy[i] += (ty * strength - ry * pull + ay * lift) * c.dt;
                p.vz[i] += (tz * strength - rz * pull + az * lift) * c.dt;
            }
        }
    }

    /** Attraction towards a point; particles within killRadius are absorbed. */
    public static final class Attract implements ParticleModule {
        final float[] center;
        final float strength, killRadius, falloff;

        Attract(float[] center, float strength, float killRadius, float falloff) {
            this.center = center;
            this.strength = strength;
            this.killRadius = killRadius;
            this.falloff = falloff;
        }

        static ParticleModule parse(JsonObject o) {
            return new Attract(JsonFields.vec3(o, "center", new float[]{0f, 0f, 0f}), JsonFields.f(o, "strength", 10f),
                JsonFields.f(o, "killRadius", 0f), JsonFields.f(o, "falloff", 0f));
        }

        @Override
        public void apply(ParticlePool p, SimContext c) {
            float cx = c.originX + center[0] * c.scale, cy = c.originY + center[1] * c.scale, cz = c.originZ + center[2] * c.scale;
            float kill = killRadius * c.scale;
            for (int i = 0; i < p.count; i++) {
                float dx = cx - p.x[i], dy = cy - p.y[i], dz = cz - p.z[i];
                float d = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
                if (d < Math.max(kill, 1e-4f)) {
                    if (kill > 0f) SimContext.kill(p, i);
                    continue;
                }
                float a = strength * c.dt / d;
                if (falloff > 0f) a /= (float) Math.pow(Math.max(d, 0.5f), falloff);
                p.vx[i] += dx * a;
                p.vy[i] += dy * a;
                p.vz[i] += dz * a;
            }
        }
    }

    /** Curl-noise turbulence: divergence-free swirling motion, like smoke and embers. */
    public static final class Turbulence implements ParticleModule {
        final float strength, frequency, speed;
        private final float[] tmp = new float[3];

        Turbulence(float strength, float frequency, float speed) {
            this.strength = strength;
            this.frequency = frequency;
            this.speed = speed;
        }

        static ParticleModule parse(JsonObject o) {
            return new Turbulence(JsonFields.f(o, "strength", 2f), JsonFields.f(o, "frequency", 0.5f), JsonFields.f(o, "speed", 0.4f));
        }

        @Override
        public void apply(ParticlePool p, SimContext c) {
            float t = c.time * speed;
            float s = strength * c.dt;
            float f = frequency / Math.max(0.05f, c.scale);
            for (int i = 0; i < p.count; i++) {
                CurlNoise.curl(p.x[i] * f + t, p.y[i] * f, p.z[i] * f - t * 0.5f, tmp);
                p.vx[i] += tmp[0] * s;
                p.vy[i] += tmp[1] * s;
                p.vz[i] += tmp[2] * s;
            }
        }
    }

    /** Maximum speed. */
    public static final class LimitSpeed implements ParticleModule {
        final float max;

        LimitSpeed(float max) {
            this.max = max;
        }

        static ParticleModule parse(JsonObject o) {
            return new LimitSpeed(JsonFields.f(o, "max", 10f));
        }

        @Override
        public void apply(ParticlePool p, SimContext c) {
            float m2 = max * max;
            for (int i = 0; i < p.count; i++) {
                float s2 = p.vx[i] * p.vx[i] + p.vy[i] * p.vy[i] + p.vz[i] * p.vz[i];
                if (s2 > m2) {
                    float k = max / (float) Math.sqrt(s2);
                    p.vx[i] *= k;
                    p.vy[i] *= k;
                    p.vz[i] *= k;
                }
            }
        }
    }

    /** Upward push that fades with age: smoke and embers rising as they cool. */
    public static final class Buoyancy implements ParticleModule {
        final float lift;

        Buoyancy(float lift) {
            this.lift = lift;
        }

        static ParticleModule parse(JsonObject o) {
            return new Buoyancy(JsonFields.f(o, "lift", JsonFields.f(o, "strength", 3f)));
        }

        @Override
        public void apply(ParticlePool p, SimContext c) {
            for (int i = 0; i < p.count; i++) {
                float heat = 1f - Math.min(1f, p.age[i] / Math.max(1e-3f, p.life[i]));
                p.vy[i] += lift * heat * c.dt;
            }
        }
    }

    /** Bounces off the world's blocks (world-space particles only). */
    public static final class CollideWorld implements ParticleModule {
        final float bounce, friction;
        final boolean kill;

        CollideWorld(float bounce, float friction, boolean kill) {
            this.bounce = bounce;
            this.friction = friction;
            this.kill = kill;
        }

        static ParticleModule parse(JsonObject o) {
            return new CollideWorld(JsonFields.f(o, "bounce", 0.35f), JsonFields.f(o, "friction", 0.3f),
                JsonFields.b(o, "kill", false));
        }

        @Override
        public boolean afterIntegrate() {
            return true;
        }

        private static boolean solid(World w, double x, double y, double z) {
            int bx = MathHelper.floor_double(x), by = MathHelper.floor_double(y), bz = MathHelper.floor_double(z);
            if (by < 0 || by > 255) return false;
            Block block = w.getBlock(bx, by, bz);
            Material m = block.getMaterial();
            return m.blocksMovement() && block.isOpaqueCube();
        }

        @Override
        public void apply(ParticlePool p, SimContext c) {
            if (c.local || c.world == null) return;
            World w = c.world;
            double ax = c.anchorX, ay = c.anchorY, az = c.anchorZ;
            for (int i = 0; i < p.count; i++) {
                double nx = ax + p.x[i], ny = ay + p.y[i], nz = az + p.z[i];
                if (!solid(w, nx, ny, nz)) continue;
                double ox = ax + p.px[i], oy = ay + p.py[i], oz = az + p.pz[i];
                if (kill) {
                    c.hit(p, i);
                    SimContext.kill(p, i);
                    continue;
                }
                boolean any = false;
                // Axis by axis: step back only along the axes that crossed a face
                if (solid(w, ox, ny, oz)) {
                    p.y[i] = p.py[i];
                    p.vy[i] = -p.vy[i] * bounce;
                    p.vx[i] *= 1f - friction;
                    p.vz[i] *= 1f - friction;
                    any = true;
                }
                if (solid(w, nx, oy, oz)) {
                    p.x[i] = p.px[i];
                    p.vx[i] = -p.vx[i] * bounce;
                    any = true;
                }
                if (solid(w, ox, oy, nz)) {
                    p.z[i] = p.pz[i];
                    p.vz[i] = -p.vz[i] * bounce;
                    any = true;
                }
                if (!any) {
                    p.x[i] = p.px[i];
                    p.y[i] = p.py[i];
                    p.z[i] = p.pz[i];
                    p.vx[i] *= -bounce;
                    p.vy[i] *= -bounce;
                    p.vz[i] *= -bounce;
                }
                float speed2 = p.vx[i] * p.vx[i] + p.vy[i] * p.vy[i] + p.vz[i] * p.vz[i];
                if (speed2 > 0.04f) c.hit(p, i);
            }
        }
    }

    /** Flat floor at a fixed height relative to the effect (cheaper than collide_world). */
    public static final class CollideGround implements ParticleModule {
        final float height, bounce, friction;
        final boolean kill;

        CollideGround(float height, float bounce, float friction, boolean kill) {
            this.height = height;
            this.bounce = bounce;
            this.friction = friction;
            this.kill = kill;
        }

        static ParticleModule parse(JsonObject o) {
            return new CollideGround(JsonFields.f(o, "height", 0f), JsonFields.f(o, "bounce", 0.3f),
                JsonFields.f(o, "friction", 0.4f), JsonFields.b(o, "kill", false));
        }

        @Override
        public boolean afterIntegrate() {
            return true;
        }

        @Override
        public void apply(ParticlePool p, SimContext c) {
            float floor = c.originY + height * c.scale;
            for (int i = 0; i < p.count; i++) {
                if (p.y[i] >= floor || p.vy[i] > 0f) continue;
                if (kill) {
                    c.hit(p, i);
                    SimContext.kill(p, i);
                    continue;
                }
                p.y[i] = floor;
                boolean impact = p.vy[i] < -0.2f;
                p.vy[i] = -p.vy[i] * bounce;
                p.vx[i] *= 1f - friction;
                p.vz[i] *= 1f - friction;
                if (impact) c.hit(p, i);
            }
        }
    }

    /** Kills particles inside (or outside) a sphere or a box. */
    public static final class KillVolume implements ParticleModule {
        final boolean box, inside;
        final float[] center, size;
        final float radius;

        KillVolume(boolean box, boolean inside, float[] center, float[] size, float radius) {
            this.box = box;
            this.inside = inside;
            this.center = center;
            this.size = size;
            this.radius = radius;
        }

        static ParticleModule parse(JsonObject o) {
            boolean box = "box".equalsIgnoreCase(JsonFields.s(o, "shape", "sphere"));
            return new KillVolume(box, JsonFields.b(o, "inside", true), JsonFields.vec3(o, "center", new float[]{0f, 0f, 0f}),
                JsonFields.vec3(o, "size", new float[]{1f, 1f, 1f}), JsonFields.f(o, "radius", 1f));
        }

        @Override
        public boolean afterIntegrate() {
            return true;
        }

        @Override
        public void apply(ParticlePool p, SimContext c) {
            float cx = c.originX + center[0] * c.scale, cy = c.originY + center[1] * c.scale, cz = c.originZ + center[2] * c.scale;
            for (int i = 0; i < p.count; i++) {
                float dx = p.x[i] - cx, dy = p.y[i] - cy, dz = p.z[i] - cz;
                boolean in;
                if (box) {
                    in = Math.abs(dx) <= size[0] * 0.5f * c.scale && Math.abs(dy) <= size[1] * 0.5f * c.scale
                        && Math.abs(dz) <= size[2] * 0.5f * c.scale;
                } else {
                    float r = radius * c.scale;
                    in = dx * dx + dy * dy + dz * dz <= r * r;
                }
                if (in == inside) SimContext.kill(p, i);
            }
        }
    }
}
