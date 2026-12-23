package org.darkoro.zerosmod.vfx.client.render.pipeline;

import org.darkoro.zerosmod.vfx.VFXEngine;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.shader.Framebuffer;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.ContextCapabilities;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GLContext;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;

/**
 * Render targets of the effects: a framebuffer with three floating-point colours and Minecraft's
 * world depth shared (effects are occluded by blocks and can write depth).
 *
 * <ul>
 *   <li>{@link #COLOR}: premultiplied effect colour, alpha = scene coverage (RGBA16F).</li>
 *   <li>{@link #GLOW}: what emits light, bloom source (RGBA16F), written in the same draw as the colour.</li>
 *   <li>{@link #DISTORTION}: screen-space offset (xy) accumulated by the air distortions.</li>
 * </ul>
 * Requires OpenGL 3.0; if missing, {@link #isSupported()} is false and the engine draws directly onto the scene.
 */
public final class VFXRenderTargets {

    public static final int COLOR = 0;
    public static final int GLOW = 1;
    public static final int DISTORTION = 2;

    private static final int COUNT = 3;

    private int fbo = -1;
    private final int[] textures = {-1, -1, -1};
    private int width = -1;
    private int height = -1;
    private boolean failed = false;

    /** Created on first use, so the class can be loaded without LWJGL (headless tests). */
    private IntBuffer drawBuffers;

    private IntBuffer drawBuffers() {
        if (drawBuffers == null) drawBuffers = BufferUtils.createIntBuffer(COUNT);
        return drawBuffers;
    }

    private static Boolean supported;

    public static boolean isSupported() {
        if (supported == null) {
            try {
                ContextCapabilities caps = GLContext.getCapabilities();
                supported = caps != null && caps.OpenGL30 && OpenGlHelper.isFramebufferEnabled();
            } catch (Throwable t) {
                supported = false;
            }
        }
        return supported && OpenGlHelper.isFramebufferEnabled();
    }

    public boolean hasFailed() {
        return failed;
    }

    /**
     * Prepares the targets for the current frame (recreating them if the window changed) and clears them.
     * @return false if unavailable: the caller must use the direct path.
     */
    public boolean prepare() {
        if (failed || !isSupported()) return false;
        Framebuffer main = Minecraft.getMinecraft().getFramebuffer();
        if (main == null || main.framebufferObject < 0 || main.depthBuffer < 0) return false;

        int w = main.framebufferTextureWidth;
        int h = main.framebufferTextureHeight;
        if (w <= 0 || h <= 0) return false;

        if (fbo < 0 || w != width || h != height) {
            if (!allocate(w, h, main.depthBuffer)) {
                failed = true;
                release();
                VFXEngine.LOGGER.warn("[VFX] HDR pipeline not available on this GPU: using direct rendering.");
                return false;
            }
        }

        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fbo);
        // Attached again every frame: when the window is resized Minecraft recreates its depth buffer, usually with the
        // same id, and the old one would stay attached here with whatever it last held (a menu hides every effect)
        attachDepth(main.depthBuffer);
        selectAll();
        GL11.glClearColor(0f, 0f, 0f, 0f);
        GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);
        selectColorAndGlow();
        return true;
    }

    private boolean allocate(int w, int h, int depthRenderbuffer) {
        release();
        try {
            fbo = GL30.glGenFramebuffers();
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fbo);
            for (int i = 0; i < COUNT; i++) {
                textures[i] = GL11.glGenTextures();
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, textures[i]);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
                GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_RGBA16F, w, h, 0, GL11.GL_RGBA, GL11.GL_FLOAT, (ByteBuffer) null);
                GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0 + i, GL11.GL_TEXTURE_2D, textures[i], 0);
            }
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
            attachDepth(depthRenderbuffer);

            selectAll();
            int status = GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER);
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
            if (status != GL30.GL_FRAMEBUFFER_COMPLETE) {
                VFXEngine.LOGGER.warn("[VFX] Incomplete VFX framebuffer (status 0x" + Integer.toHexString(status) + ")");
                return false;
            }
            width = w;
            height = h;
            return true;
        } catch (Throwable t) {
            VFXEngine.LOGGER.warn("[VFX] Allocation of the VFX targets failed", t);
            try {
                GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
            } catch (Throwable ignored) {}
            return false;
        }
    }

    public void release() {
        if (fbo >= 0) {
            GL30.glDeleteFramebuffers(fbo);
            fbo = -1;
        }
        for (int i = 0; i < COUNT; i++) {
            if (textures[i] >= 0) {
                GL11.glDeleteTextures(textures[i]);
                textures[i] = -1;
            }
        }
        width = height = -1;
    }

    private static void attachDepth(int depthRenderbuffer) {
        GL30.glFramebufferRenderbuffer(GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL30.GL_RENDERBUFFER, depthRenderbuffer);
    }

    public void bind() {
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fbo);
    }

    private void select(int... attachments) {
        IntBuffer buf = drawBuffers();
        buf.clear();
        for (int a : attachments) buf.put(GL30.GL_COLOR_ATTACHMENT0 + a);
        buf.flip();
        GL20.glDrawBuffers(buf);
    }

    public void selectAll() {
        select(COLOR, GLOW, DISTORTION);
    }

    /** Colour + glow: the normal case for an effect. */
    public void selectColorAndGlow() {
        select(COLOR, GLOW);
    }

    /** Colour only: for fixed-function draws that must not glow. */
    public void selectColorOnly() {
        select(COLOR);
    }

    /**
     * Glow only: output 1 of the shaders (the glow) goes to the glow target and output 0 (the colour) is
     * discarded, so a component adds a halo without changing the colour image.
     */
    public void selectGlowOnly() {
        IntBuffer buf = drawBuffers();
        buf.clear();
        buf.put(GL11.GL_NONE);
        buf.put(GL30.GL_COLOR_ATTACHMENT0 + GLOW);
        buf.flip();
        GL20.glDrawBuffers(buf);
    }

    /** Distortion only: distortion shaders write the offset in rg. */
    public void selectDistortion() {
        select(DISTORTION);
    }

    public int texture(int which) {
        return textures[which];
    }

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }
}
