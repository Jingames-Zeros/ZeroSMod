package org.darkoro.zerosmod.vfx.client.render;

import org.darkoro.zerosmod.vfx.VFXEngine;
import org.darkoro.zerosmod.vfx.client.render.pipeline.VFXRenderContext;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;

/**
 * Safe OpenGL state manager.
 * Fully isolates VFX rendering from Minecraft's pipeline,
 * avoiding graphical glitches with blocks, entities, OptiFine shaders or other mods.
 */
public class RenderState {

    private static int depth = 0;
    private static boolean loggedUnderflow = false;

    /**
     * Shared state: one full save/restore of the GL attributes around a run of components instead of one per
     * component (that save/restore was about 30% of the CPU time spent drawing effects).
     * {@code -Dzerosmod.vfx.sharedState=false} goes back to one per component.
     */
    public static boolean sharedStateEnabled = !"false".equalsIgnoreCase(System.getProperty("zerosmod.vfx.sharedState"));
    private static boolean shared = false;
    /** Texture bound to unit 0 when the shared run started: every component of the run finds it again. */
    private static int sharedTexture = 0;

    /**
     * Blend modes. In the HDR layer the target alpha records how much of the scene is covered:
     * additive modes cover nothing (alpha unchanged), "over" modes cover by their alpha.
     */
    public enum BlendMode {
        NORMAL(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA),
        ADDITIVE(GL11.GL_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO, GL11.GL_ONE),
        MULTIPLY(GL11.GL_DST_COLOR, GL11.GL_ZERO, GL11.GL_ZERO, GL11.GL_ONE),
        SCREEN(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_COLOR, GL11.GL_ZERO, GL11.GL_ONE),
        PREMULTIPLIED_ALPHA(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);

        public final int src;
        public final int dst;
        public final int srcAlpha;
        public final int dstAlpha;

        BlendMode(int src, int dst, int srcAlpha, int dstAlpha) {
            this.src = src;
            this.dst = dst;
            this.srcAlpha = srcAlpha;
            this.dstAlpha = dstAlpha;
        }

        /** Applies the blend: in the HDR layer with separate alpha (coverage), otherwise the classic one. */
        public void apply() {
            if (VFXRenderContext.isLayerActive()) {
                GL14.glBlendFuncSeparate(src, dst, srcAlpha, dstAlpha);
            } else {
                GL11.glBlendFunc(src, dst);
            }
        }

        public boolean isAdditive() {
            return this == ADDITIVE || this == SCREEN;
        }

        public static BlendMode parse(String name, BlendMode def) {
            if (name == null) return def;
            String n = name.trim().toUpperCase();
            if (n.equals("ADD")) return ADDITIVE;
            if (n.equals("ALPHA") || n.equals("BLEND")) return NORMAL;
            if (n.equals("PREMULTIPLIED") || n.equals("PREMULT")) return PREMULTIPLIED_ALPHA;
            try {
                return valueOf(n);
            } catch (IllegalArgumentException e) {
                return def;
            }
        }
    }

    /**
     * Starts a run of components that {@link org.darkoro.zerosmod.vfx.client.vfx.VFXComponent#sharesRenderState()
     * share the render state}: the attributes are saved once here and restored by {@link #endShared()}. Inside the run
     * {@link #begin} only sets the state it needs, which it always sets in full.
     */
    public static void beginShared() {
        if (shared || depth > 0) return;
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        sharedTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        shared = true;
    }

    /** Ends the run started by {@link #beginShared()} and restores the state it found. */
    public static void endShared() {
        if (!shared) return;
        endAll();
        shared = false;
        ShaderProgram.release();
        GL11.glPopAttrib();
    }

    public static boolean isShared() {
        return shared;
    }

    /**
     * Starts a VFX rendering phase isolating the OpenGL state.
     */
    public static void begin(BlendMode blendMode, boolean depthMask, boolean cullFace) {
        // Save the current OpenGL state (in a shared run it is already saved; nested phases always save theirs)
        if (!shared || depth > 0) GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glPushMatrix();
        depth++;

        // Disable vanilla lighting to make the effect self-lit (fullbright / ki emission)
        GL11.glDisable(GL11.GL_LIGHTING);

        // Disable vanilla alpha test (Minecraft leaves GL_GREATER 0.1 on, which hard-clips soft fades and premultiplied edges)
        GL11.glDisable(GL11.GL_ALPHA_TEST);

        // Enable transparency with the requested blend mode
        GL11.glEnable(GL11.GL_BLEND);
        blendMode.apply();

        // Depth test always on, but the depth mask can be disabled to avoid sorting artefacts
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glDepthMask(depthMask);

        // Back-face culling (for auras we often want to see the inside too: double-sided)
        if (cullFace) {
            GL11.glEnable(GL11.GL_CULL_FACE);
        } else {
            GL11.glDisable(GL11.GL_CULL_FACE);
        }

        // Enable 2D textures
        GL11.glEnable(GL11.GL_TEXTURE_2D);

        // Reset the colour to opaque white
        GL11.glColor4f(1.0f, 1.0f, 1.0f, 1.0f);
    }

    /**
     * Fully restores the previous OpenGL state.
     */
    public static void end() {
        if (depth <= 0) {
            if (!loggedUnderflow) {
                loggedUnderflow = true;
                VFXEngine.LOGGER.error("[VFX] end() called without a matching begin()! (depth=" + depth + ")", new Throwable());
            }
            return;
        }
        depth--;
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPopMatrix();
        if (!shared || depth > 0) {
            GL11.glPopAttrib();
        } else {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, sharedTexture);
        }
    }

    public static int getDepth() {
        return depth;
    }

    /** Closes every state left open (recovery after an exception halfway through a component). */
    public static void endAll() {
        while (depth > 0) {
            end();
        }
    }

    private static final boolean GL_DEBUG = Boolean.getBoolean("zerosmod.vfx.glDebug");

    /** With -Dzerosmod.vfx.glDebug=true logs the first GL error after an engine step. */
    public static void checkGl(String where) {
        if (!GL_DEBUG) return;
        int err = GL11.glGetError();
        if (err != GL11.GL_NO_ERROR) {
            VFXEngine.LOGGER.error("[VFX] GL ERROR 0x" + Integer.toHexString(err) + " after: " + where);
        }
    }
}
