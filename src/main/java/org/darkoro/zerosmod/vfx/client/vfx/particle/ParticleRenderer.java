package org.darkoro.zerosmod.vfx.client.vfx.particle;

import org.darkoro.zerosmod.vfx.client.render.MeshCache;
import org.darkoro.zerosmod.vfx.client.render.RenderState;
import org.darkoro.zerosmod.vfx.client.render.ShaderProgram;
import org.darkoro.zerosmod.vfx.client.render.pipeline.VFXRenderContext;
import net.minecraft.client.renderer.ActiveRenderInfo;
import net.minecraft.world.World;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;

import java.nio.FloatBuffer;
import java.util.Arrays;

/**
 * Draws an emitter's particles in a single draw: quads are built on the CPU in camera-relative
 * space (billboards, velocity-stretched, horizontal or trails) into an interleaved
 * position/colour/uv/data buffer and passed to the "particle" shader with vertex arrays.
 */
public final class ParticleRenderer {

    /** pos(3) + color(4) + uv(2) + data(4) */
    private static final int FLOATS_PER_VERTEX = 13;
    private static final int STRIDE = FLOATS_PER_VERTEX * 4;

    private static FloatBuffer buffer = BufferUtils.createFloatBuffer(4096 * FLOATS_PER_VERTEX);
    private static long[] sortKeys = new long[1024];

    private static final float[] tA = new float[3];
    private static final float[] tB = new float[3];

    private ParticleRenderer() {}

    /** Camera-relative position of a pool-space point. */
    private static final class Frame {
        double baseX, baseY, baseZ;       // anchor (or effect origin) minus camera
        boolean local;
        float yaw, pitch, roll;
        float partial;
        // billboard axes (from Minecraft's camera)
        float rx, ry, rz, ux, uy, uz;
    }

    private static final Frame F = new Frame();

    /**
     * @param effectX/Y/Z interpolated effect origin in the world (for local space)
     * @param progress component progress (for the material parameters)
     */
    public static void render(EmitterRuntime rt, double effectX, double effectY, double effectZ,
                              float yaw, float pitch, float roll, float partialTicks, float timeSeconds,
                              float progress, World world) {
        if (rt.pool.count > 0) renderOne(rt, effectX, effectY, effectZ, yaw, pitch, roll, partialTicks, timeSeconds, progress, world);
        for (EmitterRuntime c : rt.children) {
            render(c, effectX, effectY, effectZ, yaw, pitch, roll, partialTicks, timeSeconds, progress, world);
        }
    }

    private static void renderOne(EmitterRuntime rt, double effectX, double effectY, double effectZ,
                                  float yaw, float pitch, float roll, float partialTicks, float timeSeconds,
                                  float progress, World world) {
        EmitterDef def = rt.def;
        F.local = def.localSpace;
        F.partial = partialTicks;
        F.yaw = yaw;
        F.pitch = pitch;
        F.roll = roll;
        if (F.local) {
            F.baseX = effectX - VFXRenderContext.camX;
            F.baseY = effectY - VFXRenderContext.camY;
            F.baseZ = effectZ - VFXRenderContext.camZ;
        } else {
            F.baseX = rt.getAnchorX() - VFXRenderContext.camX;
            F.baseY = rt.getAnchorY() - VFXRenderContext.camY;
            F.baseZ = rt.getAnchorZ() - VFXRenderContext.camZ;
        }
        F.rx = ActiveRenderInfo.rotationX;
        F.ry = 0f;
        F.rz = ActiveRenderInfo.rotationZ;
        F.ux = ActiveRenderInfo.rotationYZ;
        F.uy = ActiveRenderInfo.rotationXZ;
        F.uz = ActiveRenderInfo.rotationXY;

        // The component is drawn with the effect transform: here we need pure camera space
        GL11.glPopMatrix();
        GL11.glPushMatrix();

        if (def.renderMode == EmitterDef.RenderMode.MESH) {
            renderMeshes(rt, timeSeconds, progress, world);
            return;
        }

        ParticlePool p = rt.pool;
        int count = p.count;
        int[] order = sortOrder(rt);

        int maxVerts = def.renderMode == EmitterDef.RenderMode.TRAIL ? count * Math.max(1, p.trailLength) * 4 : count * 4;
        ensureCapacity(maxVerts);
        buffer.clear();

        for (int k = 0; k < count; k++) {
            int i = order != null ? order[k] : k;
            emitParticle(rt, i, world);
        }
        int vertices = buffer.position() / FLOATS_PER_VERTEX;
        if (vertices == 0) return;
        buffer.flip();

        boolean distort = def.material.isDistortion();
        if (distort && !VFXRenderContext.canWriteDistortion()) return;
        ShaderProgram shader = def.material.begin(distort ? "particle_distort" : "particle", progress, timeSeconds);
        try {
            if (shader != null) {
                shader.setInt("u_sprite", def.sprite.ordinal());
                shader.setFloat("u_coreBoost", def.sprite == EmitterDef.Sprite.SMOKE ? 0f : 0.6f);
                shader.setInt("u_fog", GL11.glIsEnabled(GL11.GL_FOG) ? 1 : 0);
            } else {
                GL11.glDisable(GL11.GL_TEXTURE_2D);
            }
            draw(vertices);
        } finally {
            def.material.end(shader);
        }
    }

    // ------------------------------------------------------------------
    // Vertex construction
    // ------------------------------------------------------------------

    private static float lifeFrac(ParticlePool p, int i) {
        float age = p.age[i] - EmitterRuntime.DT + EmitterRuntime.DT * F.partial;
        return Math.max(0f, Math.min(1f, age / p.life[i]));
    }

    /** Interpolated camera-relative position of particle i into out. */
    private static void position(EmitterRuntime rt, ParticlePool p, int i, float[] out) {
        float t = F.partial;
        float x = p.px[i] + (p.x[i] - p.px[i]) * t;
        float y = p.py[i] + (p.y[i] - p.py[i]) * t;
        float z = p.pz[i] + (p.z[i] - p.pz[i]) * t;
        toCamera(x, y, z, out);
    }

    private static void toCamera(float x, float y, float z, float[] out) {
        if (F.local && (F.yaw != 0f || F.pitch != 0f || F.roll != 0f)) {
            float[] r = EmitterRuntime.rotate(x, y, z, F.yaw, F.pitch, F.roll);
            x = r[0];
            y = r[1];
            z = r[2];
        }
        out[0] = (float) (F.baseX + x);
        out[1] = (float) (F.baseY + y);
        out[2] = (float) (F.baseZ + z);
    }

    private static void emitParticle(EmitterRuntime rt, int i, World world) {
        EmitterDef def = rt.def;
        ParticlePool p = rt.pool;
        float life = lifeFrac(p, i);

        float size = p.size[i] * (def.sizeOverLife != null ? def.sizeOverLife.eval1(life) : 1f);
        if (size <= 0.0001f) return;
        float alpha = def.alphaOverLife != null ? def.alphaOverLife.eval1(life) : 1f;
        if (alpha <= 0.001f) return;

        float r = p.r[i], g = p.g[i], b = p.b[i];
        if (def.colorOverLife != null) {
            float[] c = def.colorOverLife.eval(life);
            r *= c[0];
            g *= c[1];
            b *= c[2];
            if (c.length > 3) alpha *= c[3];
        }
        float k = def.intensity;
        if (def.lit && world != null) {
            float light = worldLight(rt, p, i, world);
            k *= light;
        }
        r *= k;
        g *= k;
        b *= k;

        float[] uv = flipbookUV(def, p, i, life);
        position(rt, p, i, tA);
        float cx = tA[0], cy = tA[1], cz = tA[2];
        float half = size * 0.5f;

        switch (def.renderMode) {
            case STRETCHED: {
                float vx = p.vx[i], vy = p.vy[i], vz = p.vz[i];
                if (F.local) {
                    float[] rv = EmitterRuntime.rotate(vx, vy, vz, F.yaw, F.pitch, F.roll);
                    vx = rv[0];
                    vy = rv[1];
                    vz = rv[2];
                }
                float speed = (float) Math.sqrt(vx * vx + vy * vy + vz * vz);
                if (speed < 1e-4f) {
                    billboard(cx, cy, cz, half, p.rot[i], r, g, b, alpha, uv, life, p.seed[i]);
                    break;
                }
                float ax = vx / speed, ay = vy / speed, az = vz / speed;
                float len = half + speed * def.stretch * 0.5f;
                // side = axis x view direction
                float sx = ay * cz - az * cy, sy = az * cx - ax * cz, sz = ax * cy - ay * cx;
                float sl = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
                if (sl < 1e-5f) {
                    billboard(cx, cy, cz, half, p.rot[i], r, g, b, alpha, uv, life, p.seed[i]);
                    break;
                }
                sx = sx / sl * half;
                sy = sy / sl * half;
                sz = sz / sl * half;
                ax *= len;
                ay *= len;
                az *= len;
                // q.y = -1 at the tail, +1 at the head
                vertex(cx - sx - ax, cy - sy - ay, cz - sz - az, r, g, b, alpha, uv[0], uv[1], -1f, -1f, life, p.seed[i]);
                vertex(cx + sx - ax, cy + sy - ay, cz + sz - az, r, g, b, alpha, uv[2], uv[1], 1f, -1f, life, p.seed[i]);
                vertex(cx + sx + ax, cy + sy + ay, cz + sz + az, r, g, b, alpha, uv[2], uv[3], 1f, 1f, life, p.seed[i]);
                vertex(cx - sx + ax, cy - sy + ay, cz - sz + az, r, g, b, alpha, uv[0], uv[3], -1f, 1f, life, p.seed[i]);
                break;
            }
            case HORIZONTAL: {
                float c = (float) Math.cos(Math.toRadians(p.rot[i])) * half, s = (float) Math.sin(Math.toRadians(p.rot[i])) * half;
                // axes in the XZ plane
                float ax = c, az = s, bx = -s, bz = c;
                vertex(cx - ax - bx, cy, cz - az - bz, r, g, b, alpha, uv[0], uv[1], -1f, -1f, life, p.seed[i]);
                vertex(cx + ax - bx, cy, cz + az - bz, r, g, b, alpha, uv[2], uv[1], 1f, -1f, life, p.seed[i]);
                vertex(cx + ax + bx, cy, cz + az + bz, r, g, b, alpha, uv[2], uv[3], 1f, 1f, life, p.seed[i]);
                vertex(cx - ax + bx, cy, cz - az + bz, r, g, b, alpha, uv[0], uv[3], -1f, 1f, life, p.seed[i]);
                break;
            }
            case TRAIL:
                trail(rt, p, i, half * def.trailWidth, r, g, b, alpha, life);
                break;
            case BILLBOARD:
            default:
                billboard(cx, cy, cz, half, p.rot[i], r, g, b, alpha, uv, life, p.seed[i]);
        }
    }

    private static void billboard(float cx, float cy, float cz, float half, float rotDeg,
                                  float r, float g, float b, float a, float[] uv, float life, float seed) {
        float rx = F.rx, ry = F.ry, rz = F.rz, ux = F.ux, uy = F.uy, uz = F.uz;
        if (rotDeg != 0f) {
            float c = (float) Math.cos(Math.toRadians(rotDeg)), s = (float) Math.sin(Math.toRadians(rotDeg));
            float nrx = rx * c + ux * s, nry = ry * c + uy * s, nrz = rz * c + uz * s;
            float nux = ux * c - rx * s, nuy = uy * c - ry * s, nuz = uz * c - rz * s;
            rx = nrx; ry = nry; rz = nrz;
            ux = nux; uy = nuy; uz = nuz;
        }
        rx *= half; ry *= half; rz *= half;
        ux *= half; uy *= half; uz *= half;
        vertex(cx - rx - ux, cy - ry - uy, cz - rz - uz, r, g, b, a, uv[0], uv[1], -1f, -1f, life, seed);
        vertex(cx + rx - ux, cy + ry - uy, cz + rz - uz, r, g, b, a, uv[2], uv[1], 1f, -1f, life, seed);
        vertex(cx + rx + ux, cy + ry + uy, cz + rz + uz, r, g, b, a, uv[2], uv[3], 1f, 1f, life, seed);
        vertex(cx - rx + ux, cy - ry + uy, cz - rz + uz, r, g, b, a, uv[0], uv[3], -1f, 1f, life, seed);
    }

    /** Camera-facing ribbon along the latest positions; it thins and fades towards the tail. */
    private static void trail(EmitterRuntime rt, ParticlePool p, int i, float half,
                              float r, float g, float b, float a, float life) {
        int n = p.trailCount != null ? p.trailCount[i] : 0;
        if (n < 1) return;
        int points = n + 1; // interpolated head + recorded points
        float[] prevPoint = new float[3];
        float[] prevSide = new float[3];
        position(rt, p, i, prevPoint);
        float seed = p.seed[i];
        boolean havePrevSide = false;
        for (int k = 0; k < n; k++) {
            p.trailPoint(i, k, tB);
            toCamera(tB[0], tB[1], tB[2], tB);
            float dx = prevPoint[0] - tB[0], dy = prevPoint[1] - tB[1], dz = prevPoint[2] - tB[2];
            float mx = (prevPoint[0] + tB[0]) * 0.5f, my = (prevPoint[1] + tB[1]) * 0.5f, mz = (prevPoint[2] + tB[2]) * 0.5f;
            float sx = dy * mz - dz * my, sy = dz * mx - dx * mz, sz = dx * my - dy * mx;
            float sl = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
            if (sl < 1e-6f) continue;
            sx /= sl;
            sy /= sl;
            sz /= sl;
            if (!havePrevSide) {
                prevSide[0] = sx;
                prevSide[1] = sy;
                prevSide[2] = sz;
                havePrevSide = true;
            }
            float t0 = k / (float) points, t1 = (k + 1) / (float) points;
            float w0 = half * (1f - t0), w1 = half * (1f - t1);
            float a0 = a * (1f - t0), a1 = a * (1f - t1);
            // q.x across (-1..1), q.y along the trail (1 head -> -1 tail)
            float qy0 = 1f - 2f * t0, qy1 = 1f - 2f * t1;
            vertex(prevPoint[0] - prevSide[0] * w0, prevPoint[1] - prevSide[1] * w0, prevPoint[2] - prevSide[2] * w0, r, g, b, a0, 0f, t0, -1f, qy0, life, seed);
            vertex(prevPoint[0] + prevSide[0] * w0, prevPoint[1] + prevSide[1] * w0, prevPoint[2] + prevSide[2] * w0, r, g, b, a0, 1f, t0, 1f, qy0, life, seed);
            vertex(tB[0] + sx * w1, tB[1] + sy * w1, tB[2] + sz * w1, r, g, b, a1, 1f, t1, 1f, qy1, life, seed);
            vertex(tB[0] - sx * w1, tB[1] - sy * w1, tB[2] - sz * w1, r, g, b, a1, 0f, t1, -1f, qy1, life, seed);
            prevPoint[0] = tB[0];
            prevPoint[1] = tB[1];
            prevPoint[2] = tB[2];
            prevSide[0] = sx;
            prevSide[1] = sy;
            prevSide[2] = sz;
        }
    }

    private static void vertex(float x, float y, float z, float r, float g, float b, float a,
                               float u, float v, float qx, float qy, float life, float seed) {
        if (buffer.remaining() < FLOATS_PER_VERTEX) return;
        buffer.put(x).put(y).put(z).put(r).put(g).put(b).put(a).put(u).put(v).put(qx).put(qy).put(life).put(seed);
    }

    private static final float[] FULL_UV = {0f, 0f, 1f, 1f};

    /** Returns {u0, v0, u1, v1} of the current flipbook frame. */
    private static float[] flipbookUV(EmitterDef def, ParticlePool p, int i, float life) {
        int frames = def.flipCols * def.flipRows;
        if (frames <= 1) return FULL_UV;
        int frame;
        if (def.flipFps > 0f) {
            float start = def.flipRandomStart ? p.seed[i] * frames : 0f;
            frame = (int) (start + p.age[i] * def.flipFps) % frames;
        } else {
            frame = Math.min(frames - 1, (int) (life * frames));
        }
        int col = frame % def.flipCols, row = frame / def.flipCols;
        float du = 1f / def.flipCols, dv = 1f / def.flipRows;
        float u0 = col * du, v0 = row * dv;
        return new float[]{u0, v0 + dv, u0 + du, v0};
    }

    private static float worldLight(EmitterRuntime rt, ParticlePool p, int i, World world) {
        double wx, wy, wz;
        if (rt.def.localSpace) {
            wx = VFXRenderContext.camX + F.baseX + p.x[i];
            wy = VFXRenderContext.camY + F.baseY + p.y[i];
            wz = VFXRenderContext.camZ + F.baseZ + p.z[i];
        } else {
            wx = rt.getAnchorX() + p.x[i];
            wy = rt.getAnchorY() + p.y[i];
            wz = rt.getAnchorZ() + p.z[i];
        }
        int bx = (int) Math.floor(wx), by = (int) Math.floor(wy), bz = (int) Math.floor(wz);
        if (by < 0 || by > 255) return 1f;
        // Light as the scene sees it: the max of block light and sky light darkened by the time of day
        int packed = world.getLightBrightnessForSkyBlocks(bx, by, bz, 0);
        float block = ((packed >> 4) & 0xF) / 15f;
        float sky = ((packed >> 20) & 0xF) / 15f * world.getSunBrightness(F.partial);
        float light = Math.max(block, sky);
        return 0.06f + 0.94f * light * light;
    }

    // ------------------------------------------------------------------

    /** Draw order from farthest to nearest for non-additive blends. */
    private static int[] sortOrder(EmitterRuntime rt) {
        if (rt.def.material.getBlend().isAdditive()) return null;
        ParticlePool p = rt.pool;
        int n = p.count;
        if (n < 2) return null;
        if (sortKeys.length < n) sortKeys = new long[Math.max(n, sortKeys.length * 2)];
        for (int i = 0; i < n; i++) {
            position(rt, p, i, tA);
            float d = tA[0] * tA[0] + tA[1] * tA[1] + tA[2] * tA[2];
            // decreasing key on distance: flip the bits of the positive float
            long key = ((long) (Integer.MAX_VALUE - Float.floatToIntBits(d)) << 32) | (i & 0xffffffffL);
            sortKeys[i] = key;
        }
        Arrays.sort(sortKeys, 0, n);
        int[] order = new int[n];
        for (int i = 0; i < n; i++) order[i] = (int) (sortKeys[i] & 0xffffffffL);
        return order;
    }

    private static void ensureCapacity(int vertices) {
        int needed = vertices * FLOATS_PER_VERTEX;
        if (buffer.capacity() < needed) {
            int cap = buffer.capacity();
            while (cap < needed) cap *= 2;
            buffer = BufferUtils.createFloatBuffer(cap);
        }
    }

    private static void draw(int vertices) {
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);
        GL11.glEnableClientState(GL11.GL_VERTEX_ARRAY);
        GL11.glEnableClientState(GL11.GL_COLOR_ARRAY);
        buffer.position(0);
        GL11.glVertexPointer(3, STRIDE, buffer);
        buffer.position(3);
        GL11.glColorPointer(4, STRIDE, buffer);
        GL13.glClientActiveTexture(GL13.GL_TEXTURE0);
        GL11.glEnableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
        buffer.position(7);
        GL11.glTexCoordPointer(2, STRIDE, buffer);
        GL13.glClientActiveTexture(GL13.GL_TEXTURE1);
        GL11.glEnableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
        buffer.position(9);
        GL11.glTexCoordPointer(4, STRIDE, buffer);

        GL11.glDrawArrays(GL11.GL_QUADS, 0, vertices);

        GL11.glDisableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
        GL13.glClientActiveTexture(GL13.GL_TEXTURE0);
        GL11.glDisableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
        GL11.glDisableClientState(GL11.GL_COLOR_ARRAY);
        GL11.glDisableClientState(GL11.GL_VERTEX_ARRAY);
        buffer.position(0);
    }

    /**
     * Camera-facing ribbon along a camera-relative polyline (pts[3*i..]), from the head (i=0) to the tail.
     * Width, colour and alpha along the length (t = 0 head, 1 tail) are already evaluated per point.
     * Must be called with the matrix in camera space.
     */
    public static void drawRibbon(float[] pts, int n, float[] halfWidths, float[] rgba,
                                  org.darkoro.zerosmod.vfx.client.vfx.VFXMaterial material, EmitterDef.Sprite sprite,
                                  float progress, float timeSeconds) {
        if (n < 2) return;
        ensureCapacity((n - 1) * 4);
        buffer.clear();
        float sideX0 = 0f, sideY0 = 0f, sideZ0 = 0f;
        for (int k = 0; k < n; k++) {
            // side at point k: perpendicular to the local segment and to the view direction
            int a = Math.max(0, k - 1), b = Math.min(n - 1, k + 1);
            float dx = pts[a * 3] - pts[b * 3], dy = pts[a * 3 + 1] - pts[b * 3 + 1], dz = pts[a * 3 + 2] - pts[b * 3 + 2];
            float px = pts[k * 3], py = pts[k * 3 + 1], pz = pts[k * 3 + 2];
            float sx = dy * pz - dz * py, sy = dz * px - dx * pz, sz = dx * py - dy * px;
            float sl = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
            if (sl > 1e-6f) {
                sx /= sl;
                sy /= sl;
                sz /= sl;
            } else {
                sx = sideX0;
                sy = sideY0;
                sz = sideZ0;
            }
            if (k > 0) {
                int j = k - 1;
                float w0 = halfWidths[j], w1 = halfWidths[k];
                float t0 = j / (float) (n - 1), t1 = k / (float) (n - 1);
                float qy0 = 1f - 2f * t0, qy1 = 1f - 2f * t1;
                float ax = pts[j * 3], ay = pts[j * 3 + 1], az = pts[j * 3 + 2];
                vertex(ax - sideX0 * w0, ay - sideY0 * w0, az - sideZ0 * w0, rgba[j * 4], rgba[j * 4 + 1], rgba[j * 4 + 2], rgba[j * 4 + 3], 0f, t0, -1f, qy0, t0, 0f);
                vertex(ax + sideX0 * w0, ay + sideY0 * w0, az + sideZ0 * w0, rgba[j * 4], rgba[j * 4 + 1], rgba[j * 4 + 2], rgba[j * 4 + 3], 1f, t0, 1f, qy0, t0, 0f);
                vertex(px + sx * w1, py + sy * w1, pz + sz * w1, rgba[k * 4], rgba[k * 4 + 1], rgba[k * 4 + 2], rgba[k * 4 + 3], 1f, t1, 1f, qy1, t1, 0f);
                vertex(px - sx * w1, py - sy * w1, pz - sz * w1, rgba[k * 4], rgba[k * 4 + 1], rgba[k * 4 + 2], rgba[k * 4 + 3], 0f, t1, -1f, qy1, t1, 0f);
            }
            sideX0 = sx;
            sideY0 = sy;
            sideZ0 = sz;
        }
        int vertices = buffer.position() / FLOATS_PER_VERTEX;
        if (vertices == 0) return;
        buffer.flip();
        boolean distort = material.isDistortion();
        if (distort && !VFXRenderContext.canWriteDistortion()) return;
        ShaderProgram shader = material.begin(distort ? "particle_distort" : "particle", progress, timeSeconds);
        try {
            if (shader != null) {
                shader.setInt("u_sprite", sprite.ordinal());
                shader.setFloat("u_coreBoost", 0.6f);
                shader.setInt("u_fog", GL11.glIsEnabled(GL11.GL_FOG) ? 1 : 0);
            } else {
                GL11.glDisable(GL11.GL_TEXTURE_2D);
            }
            draw(vertices);
        } finally {
            material.end(shader);
        }
    }

    /** Solid debris: one mesh per particle (fixed function), lit by the world. */
    private static void renderMeshes(EmitterRuntime rt, float timeSeconds, float progress, World world) {
        EmitterDef def = rt.def;
        ParticlePool p = rt.pool;
        ShaderProgram shader = def.material.begin(null, progress, timeSeconds);
        try {
            if (shader == null) GL11.glDisable(GL11.GL_TEXTURE_2D);
            for (int i = 0; i < p.count; i++) {
                float life = lifeFrac(p, i);
                float size = p.size[i] * (def.sizeOverLife != null ? def.sizeOverLife.eval1(life) : 1f);
                if (size <= 0.0001f) continue;
                float alpha = def.alphaOverLife != null ? def.alphaOverLife.eval1(life) : 1f;
                float k = def.intensity * (def.lit && world != null ? worldLight(rt, p, i, world) : 1f);
                position(rt, p, i, tA);
                GL11.glPushMatrix();
                GL11.glTranslatef(tA[0], tA[1], tA[2]);
                GL11.glRotatef(p.rot[i] + p.seed[i] * 360f, 0.3f + p.seed[i], 1f, 0.2f);
                GL11.glScalef(size, size, size);
                GL11.glColor4f(p.r[i] * k, p.g[i] * k, p.b[i] * k, Math.min(1f, alpha));
                MeshCache.renderByName(def.meshType);
                GL11.glPopMatrix();
            }
        } finally {
            def.material.end(shader);
        }
    }
}
