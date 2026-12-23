package org.darkoro.zerosmod.vfx.client.render;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Dedicated manager of hardware 3D textures (GL12.GL_TEXTURE_3D) for Minecraft 1.7.10 / LWJGL 2.
 * Pre-generates seamless 4-channel RGBA volumes (R: gradient/Perlin, G: value, B: cellular/Voronoi, A: warped/octave)
 * that replace heavy iterative procedural ALU loops (hash31, fbm3D, warped3D) in the shaders
 * (blast_dome, energy_beam, billow_smoke) with a single trilinear hardware sample.
 */
public class Texture3DManager {
    public static final int SIZE = 32;
    private static final int PERIOD = 16;
    private static int noiseTextureId = -1;
    private static boolean initialized = false;

    public static synchronized int getNoiseTextureId() {
        if (!initialized) {
            initTexture();
        }
        return noiseTextureId;
    }

    private static void initTexture() {
        initialized = true;
        try {
            ByteBuffer buffer = bakeNoiseVolume(SIZE, PERIOD);

            noiseTextureId = GL11.glGenTextures();
            GL11.glBindTexture(GL12.GL_TEXTURE_3D, noiseTextureId);

            GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_REPEAT);
            GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_WRAP_T, GL11.GL_REPEAT);
            GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL12.GL_TEXTURE_WRAP_R, GL11.GL_REPEAT);

            GL12.glTexImage3D(GL12.GL_TEXTURE_3D, 0, GL11.GL_RGBA8,
                    SIZE, SIZE, SIZE, 0,
                    GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, buffer);

            GL11.glBindTexture(GL12.GL_TEXTURE_3D, 0);
        } catch (Throwable t) {
            noiseTextureId = -1;
        }
    }

    public static void bindToUnit(int unit) {
        int id = getNoiseTextureId();
        if (id <= 0) return;
        GL13.glActiveTexture(GL13.GL_TEXTURE0 + unit);
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, id);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
    }

    public static void unbind(int unit) {
        GL13.glActiveTexture(GL13.GL_TEXTURE0 + unit);
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, 0);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
    }

    /**
     * Binds the u_noise3D uniform to the Texture3DManager's texture unit 2.
     */
    public static void setupShaderNoiseUniform(ShaderProgram shader) {
        if (shader == null) return;
        shader.setInt("u_noise3D", 2);
    }

    /**
     * Generates the tiling 3D noise volume with 4 independent RGBA channels.
     */
    public static ByteBuffer bakeNoiseVolume(int size, int period) {
        ByteBuffer buf = ByteBuffer.allocateDirect(size * size * size * 4).order(ByteOrder.nativeOrder());
        float scale = (float) period / (float) size;

        for (int z = 0; z < size; z++) {
            float fz = z * scale;
            for (int y = 0; y < size; y++) {
                float fy = y * scale;
                for (int x = 0; x < size; x++) {
                    float fx = x * scale;

                    // Channel R: seamless gradient noise (-1..1 -> 0..255)
                    float r = sampleGradient(fx, fy, fz, period);
                    int byteR = Math.max(0, Math.min(255, (int) ((r * 0.5f + 0.5f) * 255.0f)));

                    // Channel G: seamless value noise (0..1 -> 0..255)
                    float g = sampleValue(fx, fy, fz, period);
                    int byteG = Math.max(0, Math.min(255, (int) (g * 255.0f)));

                    // Channel B: seamless Voronoi / cellular F1 (0..1 -> 0..255)
                    float b = sampleVoronoi(fx, fy, fz, period);
                    int byteB = Math.max(0, Math.min(255, (int) (b * 255.0f)));

                    // Channel A: high-frequency secondary octave noise (0..1 -> 0..255)
                    float a = sampleOctave(fx, fy, fz, period);
                    int byteA = Math.max(0, Math.min(255, (int) (a * 255.0f)));

                    buf.put((byte) byteR);
                    buf.put((byte) byteG);
                    buf.put((byte) byteB);
                    buf.put((byte) byteA);
                }
            }
        }
        buf.flip();
        return buf;
    }

    private static float hash3D(int x, int y, int z, int period, int seed) {
        int px = ((x % period) + period) % period;
        int py = ((y % period) + period) % period;
        int pz = ((z % period) + period) % period;
        int n = px + py * 57 + pz * 131 + seed * 1013;
        n = (n << 13) ^ n;
        return (1.0f - ((n * (n * n * 15731 + 789221) + 1376312589) & 0x7fffffff) / 1073741824.0f) * 0.5f + 0.5f;
    }

    private static float sampleValue(float x, float y, float z, int period) {
        int x0 = (int) Math.floor(x), x1 = x0 + 1;
        int y0 = (int) Math.floor(y), y1 = y0 + 1;
        int z0 = (int) Math.floor(z), z1 = z0 + 1;

        float fx = x - x0, fy = y - y0, fz = z - z0;
        float u = fx * fx * (3.0f - 2.0f * fx);
        float v = fy * fy * (3.0f - 2.0f * fy);
        float w = fz * fz * (3.0f - 2.0f * fz);

        float c000 = hash3D(x0, y0, z0, period, 1);
        float c100 = hash3D(x1, y0, z0, period, 1);
        float c010 = hash3D(x0, y1, z0, period, 1);
        float c110 = hash3D(x1, y1, z0, period, 1);
        float c001 = hash3D(x0, y0, z1, period, 1);
        float c101 = hash3D(x1, y0, z1, period, 1);
        float c011 = hash3D(x0, y1, z1, period, 1);
        float c111 = hash3D(x1, y1, z1, period, 1);

        float x00 = c000 + u * (c100 - c000);
        float x10 = c010 + u * (c110 - c010);
        float x01 = c001 + u * (c101 - c001);
        float x11 = c011 + u * (c111 - c011);

        float y0m = x00 + v * (x10 - x00);
        float y1m = x01 + v * (x11 - x01);

        return y0m + w * (y1m - y0m);
    }

    private static float sampleGradient(float x, float y, float z, int period) {
        int x0 = (int) Math.floor(x), x1 = x0 + 1;
        int y0 = (int) Math.floor(y), y1 = y0 + 1;
        int z0 = (int) Math.floor(z), z1 = z0 + 1;

        float fx = x - x0, fy = y - y0, fz = z - z0;
        float u = fx * fx * fx * (fx * (fx * 6.0f - 15.0f) + 10.0f);
        float v = fy * fy * fy * (fy * (fy * 6.0f - 15.0f) + 10.0f);
        float w = fz * fz * fz * (fz * (fz * 6.0f - 15.0f) + 10.0f);

        float d000 = gradDot(x0, y0, z0, fx, fy, fz, period, 5);
        float d100 = gradDot(x1, y0, z0, fx - 1, fy, fz, period, 5);
        float d010 = gradDot(x0, y1, z0, fx, fy - 1, fz, period, 5);
        float d110 = gradDot(x1, y1, z0, fx - 1, fy - 1, fz, period, 5);
        float d001 = gradDot(x0, y0, z1, fx, fy, fz - 1, period, 5);
        float d101 = gradDot(x1, y0, z1, fx - 1, fy, fz - 1, period, 5);
        float d011 = gradDot(x0, y1, z1, fx, fy - 1, fz - 1, period, 5);
        float d111 = gradDot(x1, y1, z1, fx - 1, fy - 1, fz - 1, period, 5);

        float x00 = d000 + u * (d100 - d000);
        float x10 = d010 + u * (d110 - d010);
        float x01 = d001 + u * (d101 - d001);
        float x11 = d011 + u * (d111 - d011);

        float y0m = x00 + v * (x10 - x00);
        float y1m = x01 + v * (x11 - x01);

        return y0m + w * (y1m - y0m);
    }

    private static float gradDot(int ix, int iy, int iz, float dx, float dy, float dz, int period, int seed) {
        float hx = hash3D(ix, iy, iz, period, seed) * 2.0f - 1.0f;
        float hy = hash3D(ix, iy, iz, period, seed + 17) * 2.0f - 1.0f;
        float hz = hash3D(ix, iy, iz, period, seed + 31) * 2.0f - 1.0f;
        float len = (float) Math.sqrt(hx * hx + hy * hy + hz * hz);
        if (len < 0.0001f) return 0.0f;
        return (hx * dx + hy * dy + hz * dz) / len;
    }

    private static float sampleVoronoi(float x, float y, float z, int period) {
        int ix = (int) Math.floor(x);
        int iy = (int) Math.floor(y);
        int iz = (int) Math.floor(z);

        float minDist = 10.0f;
        for (int dz = -1; dz <= 1; dz++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dx = -1; dx <= 1; dx++) {
                    int cx = ix + dx;
                    int cy = iy + dy;
                    int cz = iz + dz;
                    float ox = hash3D(cx, cy, cz, period, 42);
                    float oy = hash3D(cx, cy, cz, period, 89);
                    float oz = hash3D(cx, cy, cz, period, 137);

                    float rx = (cx + ox) - x;
                    float ry = (cy + oy) - y;
                    float rz = (cz + oz) - z;

                    float dist = (float) Math.sqrt(rx * rx + ry * ry + rz * rz);
                    if (dist < minDist) {
                        minDist = dist;
                    }
                }
            }
        }
        return Math.min(1.0f, minDist * 0.8f);
    }

    private static float sampleOctave(float x, float y, float z, int period) {
        float n1 = sampleValue(x * 2.0f, y * 2.0f, z * 2.0f, period) * 0.5f;
        float n2 = sampleValue(x * 4.0f, y * 4.0f, z * 4.0f, period) * 0.25f;
        return n1 + n2;
    }
}
