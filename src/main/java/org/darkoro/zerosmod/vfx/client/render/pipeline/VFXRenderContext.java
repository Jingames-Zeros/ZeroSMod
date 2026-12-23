package org.darkoro.zerosmod.vfx.client.render.pipeline;

/**
 * Shared state of the VFX frame in progress, read by {@link org.darkoro.zerosmod.vfx.client.render.RenderState}
 * and {@link org.darkoro.zerosmod.vfx.client.render.ShaderProgram} without components having to know about it.
 */
public final class VFXRenderContext {

    /** True while effects are drawn into the HDR targets (alpha = scene coverage). */
    private static boolean layerActive = false;

    /** Glow weight of the component being drawn (0 = does not emit). */
    private static float glowWeight = 0f;

    private VFXRenderContext() {}

    public static boolean isLayerActive() {
        return layerActive;
    }

    /** True if distortions can write into the offset target this frame. */
    public static boolean canWriteDistortion() {
        return layerActive && org.darkoro.zerosmod.vfx.client.VFXSettings.distortion;
    }

    static void setLayerActive(boolean active) {
        layerActive = active;
    }

    /** Frame counter, advanced once per rendered frame (see {@link #nextFrame()}). */
    private static int frame;

    public static int getFrame() {
        return frame;
    }

    /** Starts a new frame (called at the start of every render tick). */
    public static void nextFrame() {
        frame++;
    }

    public static float getGlowWeight() {
        return glowWeight;
    }

    public static void setGlowWeight(float weight) {
        glowWeight = weight;
    }

    // ------------------------------------------------------------------
    // Frame camera (interpolated feet position of the view entity) and projection
    // ------------------------------------------------------------------

    public static double camX, camY, camZ;
    /** Projection matrix elements used to linearise depth: P[10] and P[14]. */
    public static float projA = -1.0001f, projB = -0.1f;
    public static int screenWidth = 1, screenHeight = 1;
    public static float partialTicks;

    private static final java.nio.FloatBuffer MATRIX = java.nio.ByteBuffer.allocateDirect(64)
        .order(java.nio.ByteOrder.nativeOrder()).asFloatBuffer();

    /** Updates camera and projection at the start of the VFX frame (a single matrix read). */
    public static void captureFrame(double x, double y, double z, float partial, int width, int height) {
        camX = x;
        camY = y;
        camZ = z;
        partialTicks = partial;
        screenWidth = Math.max(1, width);
        screenHeight = Math.max(1, height);
        try {
            MATRIX.clear();
            org.lwjgl.opengl.GL11.glGetFloat(org.lwjgl.opengl.GL11.GL_PROJECTION_MATRIX, MATRIX);
            MATRIX.get(PROJECTION);
            projA = PROJECTION[10];
            projB = PROJECTION[14];
            MATRIX.clear();
            org.lwjgl.opengl.GL11.glGetFloat(org.lwjgl.opengl.GL11.GL_MODELVIEW_MATRIX, MATRIX);
            MATRIX.get(MODELVIEW);
            matricesValid = true;
        } catch (Throwable ignored) {}
    }

    private static final float[] PROJECTION = new float[16];
    private static final float[] MODELVIEW = new float[16];
    private static boolean matricesValid;

    /**
     * Projects a camera-relative point (world - camera) onto the screen.
     * @param out receives {u, v} in 0..1 (origin bottom-left)
     * @return false if the point is behind the camera or the matrices are unknown
     */
    public static boolean projectToScreen(double dx, double dy, double dz, float[] out) {
        if (!matricesValid) return false;
        float[] m = MODELVIEW, p = PROJECTION;
        float ex = (float) (m[0] * dx + m[4] * dy + m[8] * dz + m[12]);
        float ey = (float) (m[1] * dx + m[5] * dy + m[9] * dz + m[13]);
        float ez = (float) (m[2] * dx + m[6] * dy + m[10] * dz + m[14]);
        float ew = (float) (m[3] * dx + m[7] * dy + m[11] * dz + m[15]);
        float cx = p[0] * ex + p[4] * ey + p[8] * ez + p[12] * ew;
        float cy = p[1] * ex + p[5] * ey + p[9] * ez + p[13] * ew;
        float cw = p[3] * ex + p[7] * ey + p[11] * ez + p[15] * ew;
        if (cw <= 0.01f) return false;
        out[0] = cx / cw * 0.5f + 0.5f;
        out[1] = cy / cw * 0.5f + 0.5f;
        return true;
    }

    /** Distance in blocks from the real camera (third person included) to a point relative to the view entity's feet. */
    public static double cameraDistance(double dx, double dy, double dz) {
        float[] m = MODELVIEW;
        double ex = m[0] * dx + m[4] * dy + m[8] * dz + m[12];
        double ey = m[1] * dx + m[5] * dy + m[9] * dz + m[13];
        double ez = m[2] * dx + m[6] * dy + m[10] * dz + m[14];
        return Math.sqrt(ex * ex + ey * ey + ez * ez);
    }

    /** Size in pixels of {@code blocks} seen from {@code distance} blocks away; huge when unknown or at the camera. */
    public static float pixels(float blocks, double distance) {
        if (!matricesValid || distance <= 0.05) return Float.MAX_VALUE;
        return (float) (blocks * Math.abs(PROJECTION[5]) * screenHeight * 0.5 / distance);
    }

    /** Linear depth (distance along the view) from a depth buffer value 0..1. */
    public static float linearDepth(float depth01) {
        float ndc = depth01 * 2f - 1f;
        return projB / (ndc + projA);
    }
}
