package org.darkoro.zerosmod.vfx.client.render;

import org.darkoro.zerosmod.vfx.client.VFXSettings;
import org.darkoro.zerosmod.vfx.client.vfx.VFXManager;
import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;

/**
 * Energy-conserving bloom over Jimenez's MIP chain (Call of Duty: Advanced Warfare, SIGGRAPH 2014).
 * <ul>
 *   <li>Source: the effects' GLOW target, written in the same draw as the colour (no second render).</li>
 *   <li>13-sample downsample, with a Karis average on the first level against "fireflies".</li>
 *   <li>3x3 tent upsample that <b>interpolates</b> each level with the next one (weight = scatter) instead of adding them:
 *       the weights still sum to 1, so the glow has the same energy as its source and does not wash out the screen.</li>
 * </ul>
 */
public class BloomRenderer {
    private static final int MAX_MIPS = 6;
    private static HDRFramebuffer[] mipFbos = new HDRFramebuffer[MAX_MIPS];
    private static int[] mipWidths = new int[MAX_MIPS];
    private static int[] mipHeights = new int[MAX_MIPS];
    private static int activeMipCount = 0;

    private static int lastWidth = -1;
    private static int lastHeight = -1;

    /** Kept for compatibility: with the multiple-target pipeline there is no separate capture any more. */
    private static boolean capturing = false;

    private static boolean checkFbos(int width, int height) {
        if (mipFbos[0] == null || width != lastWidth || height != lastHeight) {
            for (int i = 0; i < MAX_MIPS; i++) {
                if (mipFbos[i] != null) {
                    mipFbos[i].deleteFramebuffer();
                    mipFbos[i] = null;
                }
            }
            int currentW = Math.max(1, width / 2);
            int currentH = Math.max(1, height / 2);
            int count = 0;
            for (int i = 0; i < MAX_MIPS; i++) {
                mipWidths[i] = currentW;
                mipHeights[i] = currentH;
                mipFbos[i] = new HDRFramebuffer(currentW, currentH, false);
                mipFbos[i].setFramebufferFilter(GL11.GL_LINEAR);
                count++;
                if (currentW <= 16 || currentH <= 16) break;
                currentW = Math.max(1, currentW / 2);
                currentH = Math.max(1, currentH / 2);
            }
            activeMipCount = count;
            lastWidth = width;
            lastHeight = height;
            return true;
        }
        return false;
    }

    public static int calculateMipLevels(int width, int height) {
        int currentW = Math.max(1, width / 2);
        int currentH = Math.max(1, height / 2);
        int count = 0;
        for (int i = 0; i < MAX_MIPS; i++) {
            count++;
            if (currentW <= 16 || currentH <= 16) break;
            currentW = Math.max(1, currentW / 2);
            currentH = Math.max(1, currentH / 2);
        }
        return count;
    }

    /**
     * Weight with which each wider level is mixed into the previous one during the upsample.
     * With n levels the final glow is sum_k w_k * blur_k with sum w_k = 1.
     */
    public static float[] levelWeights(int levels, float scatter) {
        float[] w = new float[levels];
        float remaining = 1.0f;
        for (int k = 0; k < levels - 1; k++) {
            w[k] = remaining * (1.0f - scatter);
            remaining *= scatter;
        }
        w[levels - 1] = remaining;
        return w;
    }

    public static boolean isCapturing() {
        return capturing;
    }

    public static void setCapturing(boolean val) {
        capturing = val;
    }

    public static void forceReset() {
        capturing = false;
        try {
            ShaderProgram.release();
        } catch (Throwable ignored) {}
    }

    /**
     * Computes the bloom from the glow texture and returns the resulting texture (half resolution),
     * or -1 if the shaders are not available. Leaves the last level's framebuffer bound:
     * the caller must rebind its own target.
     */
    public static int process(int glowTexture, int width, int height, float scatter) {
        ShaderProgram downShader = VFXManager.getInstance().getShader("bloom_downsample");
        ShaderProgram upShader = VFXManager.getInstance().getShader("bloom_upsample");
        if (downShader == null || upShader == null || glowTexture < 0) return -1;

        if (checkFbos(width, height)) {
            // Creating the framebuffers leaves the default one bound: rebind the caller's target
            // before saving the attributes, or restoring the draw buffer (GL_BACK) on an FBO would be invalid.
            Minecraft.getMinecraft().getFramebuffer().bindFramebuffer(false);
        }
        RenderState.checkGl("bloom: mip allocation");
        if (activeMipCount <= 0) return -1;

        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        try {
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDepthMask(false);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_FOG);
            GL11.glDisable(GL11.GL_ALPHA_TEST);
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glColorMask(true, true, true, true);
            GL11.glDisable(GL11.GL_BLEND);

            // 1. Progressive downsample (13 taps, Karis on the first level)
            downShader.use();
            downShader.setInt("u_texture", 0);
            downShader.setFloat("u_karis", 1.0f);
            downShader.setFloat("u_threshold", VFXSettings.bloomThreshold);
            downShader.setFloat("u_knee", Math.max(0.01f, VFXSettings.bloomThreshold * 0.9f));
            downShader.setVec2("u_texelSize", 1.0f / width, 1.0f / height);
            mipFbos[0].bindFramebuffer(true);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, glowTexture);
            ScreenQuad.draw(mipWidths[0], mipHeights[0]);
            RenderState.checkGl("bloom: first downsample");

            downShader.setFloat("u_karis", 0.0f);
            for (int k = 1; k < activeMipCount; k++) {
                mipFbos[k].bindFramebuffer(true);
                downShader.setVec2("u_texelSize", 1.0f / mipWidths[k - 1], 1.0f / mipHeights[k - 1]);
                mipFbos[k - 1].bindFramebufferTexture();
                ScreenQuad.draw(mipWidths[k], mipHeights[k]);
            }

            // 2. Tent upsample: each level = mix(level, upsample(next), scatter)
            upShader.use();
            upShader.setInt("u_texture", 0);
            upShader.setFloat("u_radius", 1.0f);
            GL11.glEnable(GL11.GL_BLEND);
            GL14.glBlendColor(0f, 0f, 0f, Math.max(0f, Math.min(0.95f, scatter)));
            GL11.glBlendFunc(GL11.GL_CONSTANT_ALPHA, GL11.GL_ONE_MINUS_CONSTANT_ALPHA);
            for (int k = activeMipCount - 1; k >= 1; k--) {
                mipFbos[k - 1].bindFramebuffer(true);
                upShader.setVec2("u_texelSize", 1.0f / mipWidths[k], 1.0f / mipHeights[k]);
                mipFbos[k].bindFramebufferTexture();
                ScreenQuad.draw(mipWidths[k - 1], mipHeights[k - 1]);
            }
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
            ShaderProgram.release();
        } finally {
            GL11.glPopAttrib();
        }
        return mipFbos[0].framebufferTexture;
    }

    public static int getActiveMipCount() {
        return activeMipCount;
    }
}
