package org.darkoro.zerosmod.vfx.client.render;

import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;

import java.nio.ByteBuffer;

/**
 * Central manager for capturing and reusing the on-screen world texture (scene colour).
 * Removes the repeated synchronous glCopyTexSubImage2D stalls that happened when several
 * distortion components (DistortionComponent, HeatDistortion, Lensing) and post-processing filters
 * duplicated the capture within the same frame.
 */
public class SceneColorHelper {
    private static int sceneTexId = -1;
    private static int allocatedW = -1;
    private static int allocatedH = -1;
    private static boolean capturedThisFrame = false;
    private static long lastCapturedFrameIndex = -1;
    private static boolean enabled = true;

    public static void prepareTexture(int w, int h) {
        if (sceneTexId == -1 || allocatedW != w || allocatedH != h) {
            if (sceneTexId != -1) {
                GL11.glDeleteTextures(sceneTexId);
            }

            sceneTexId = GL11.glGenTextures();
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, sceneTexId);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);

            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGB, w, h, 0, GL11.GL_RGB, GL11.GL_UNSIGNED_BYTE, (ByteBuffer) null);
            allocatedW = w;
            allocatedH = h;
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
        }
    }

    /**
     * Resets the capture flag at the start of a new frame.
     */
    public static void resetFrame() {
        capturedThisFrame = false;
    }

    /**
     * Captures the current scene colour exactly ONCE per frame, reusing
     * the texture for every later distortion or compositing request in the same frame.
     */
    public static void capture() {
        if (!enabled) return;
        if (capturedThisFrame) return;

        try {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc == null || mc.displayWidth <= 0 || mc.displayHeight <= 0) return;

            int w = mc.displayWidth;
            int h = mc.displayHeight;
            prepareTexture(w, h);

            GL11.glBindTexture(GL11.GL_TEXTURE_2D, sceneTexId);
            GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, w, h);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);

            capturedThisFrame = true;
        } catch (Throwable t) {
            enabled = false;
        }
    }

    /**
     * Forces the capture even if already captured this frame (useful between separate passes).
     */
    public static void forceCapture() {
        capturedThisFrame = false;
        capture();
    }

    /**
     * Binds the texture to the requested texture unit.
     */
    public static void bindToUnit(int textureUnit) {
        if (!enabled || sceneTexId == -1) return;
        GL13.glActiveTexture(GL13.GL_TEXTURE0 + textureUnit);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, sceneTexId);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
    }

    public static void unbind(int textureUnit) {
        GL13.glActiveTexture(GL13.GL_TEXTURE0 + textureUnit);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
    }

    public static int getTextureId() {
        return sceneTexId;
    }

    public static boolean isCapturedThisFrame() {
        return capturedThisFrame;
    }
}
