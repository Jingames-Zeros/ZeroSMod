package org.darkoro.zerosmod.vfx.client.render;

import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.shader.Framebuffer;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GLContext;

import java.nio.ByteBuffer;

/**
 * High-precision HDR framebuffer with floating-point support (GL_RGBA16F / GL_R11F_G11F_B10F).
 * Prevents destructive 8-bit LDR clamping during very high luminance passes,
 * with a safe fallback to GL_RGBA8 on legacy GPUs or limited contexts.
 */
public class HDRFramebuffer extends Framebuffer {

    private static Boolean hdrSupported = null;
    private final boolean preferHdr;
    private boolean isAllocatedHdr = false;

    public HDRFramebuffer(int width, int height, boolean useDepth) {
        this(width, height, useDepth, true);
    }

    public HDRFramebuffer(int width, int height, boolean useDepth, boolean preferHdr) {
        super(width, height, useDepth);
        this.preferHdr = preferHdr;
        reallocateHdrTexture();
    }

    public static boolean isHdrSupported() {
        if (hdrSupported == null) {
            try {
                if (GLContext.getCapabilities() != null) {
                    hdrSupported = GLContext.getCapabilities().OpenGL30 || GLContext.getCapabilities().GL_ARB_texture_float;
                } else {
                    hdrSupported = false;
                }
            } catch (Throwable t) {
                hdrSupported = false;
            }
        }
        return hdrSupported != null && hdrSupported;
    }

    /**
     * Reallocates the framebuffer colour texture, replacing the LDR RGBA8 with floating-point RGBA16F.
     */
    public void reallocateHdrTexture() {
        if (!preferHdr || !isHdrSupported() || this.framebufferObject < 0) {
            isAllocatedHdr = false;
            return;
        }

        try {
            if (this.framebufferTexture > -1) {
                GL11.glDeleteTextures(this.framebufferTexture);
                this.framebufferTexture = -1;
            }

            this.framebufferTexture = GL11.glGenTextures();
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, this.framebufferTexture);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);

            // Bind the target FBO for the colour attachment operation
            OpenGlHelper.func_153171_g(OpenGlHelper.field_153198_e, this.framebufferObject);

            // 1. Try the primary GL_RGBA16F floating-point allocation
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_RGBA16F,
                    this.framebufferTextureWidth, this.framebufferTextureHeight, 0,
                    GL11.GL_RGBA, GL11.GL_FLOAT, (ByteBuffer) null);

            // Attach to colour attachment 0 of the FBO (field_153200_g = GL_COLOR_ATTACHMENT0)
            OpenGlHelper.func_153188_a(OpenGlHelper.field_153198_e, OpenGlHelper.field_153200_g,
                    GL11.GL_TEXTURE_2D, this.framebufferTexture, 0);

            int status = OpenGlHelper.func_153167_i(OpenGlHelper.field_153198_e);
            if (status == OpenGlHelper.field_153202_i) { // field_153202_i = GL_FRAMEBUFFER_COMPLETE
                isAllocatedHdr = true;
            } else {
                // 2. Secondary fallback: high-precision GL_R11F_G11F_B10F
                GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_R11F_G11F_B10F,
                        this.framebufferTextureWidth, this.framebufferTextureHeight, 0,
                        GL11.GL_RGB, GL11.GL_FLOAT, (ByteBuffer) null);
                OpenGlHelper.func_153188_a(OpenGlHelper.field_153198_e, OpenGlHelper.field_153200_g,
                        GL11.GL_TEXTURE_2D, this.framebufferTexture, 0);

                status = OpenGlHelper.func_153167_i(OpenGlHelper.field_153198_e);
                if (status == OpenGlHelper.field_153202_i) {
                    isAllocatedHdr = true;
                } else {
                    // 3. Emergency fallback: standard GL_RGBA8 LDR
                    GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8,
                            this.framebufferTextureWidth, this.framebufferTextureHeight, 0,
                            GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (ByteBuffer) null);
                    OpenGlHelper.func_153188_a(OpenGlHelper.field_153198_e, OpenGlHelper.field_153200_g,
                            GL11.GL_TEXTURE_2D, this.framebufferTexture, 0);
                    isAllocatedHdr = false;
                }
            }

            GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
            OpenGlHelper.func_153171_g(OpenGlHelper.field_153198_e, 0);
        } catch (Throwable t) {
            isAllocatedHdr = false;
            try {
                OpenGlHelper.func_153171_g(OpenGlHelper.field_153198_e, 0);
            } catch (Throwable ignored) {}
        }
    }

    @Override
    public void createFramebuffer(int width, int height) {
        super.createFramebuffer(width, height);
        if (preferHdr) {
            reallocateHdrTexture();
        }
    }

    public boolean isAllocatedHdr() {
        return isAllocatedHdr;
    }
}
