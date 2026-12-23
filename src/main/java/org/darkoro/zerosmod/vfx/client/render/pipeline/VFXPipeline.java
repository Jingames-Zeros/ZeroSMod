package org.darkoro.zerosmod.vfx.client.render.pipeline;

import org.darkoro.zerosmod.vfx.VFXEngine;
import org.darkoro.zerosmod.vfx.client.VFXSettings;
import org.darkoro.zerosmod.vfx.client.render.BloomRenderer;
import org.darkoro.zerosmod.vfx.client.render.DepthCaptureHelper;
import org.darkoro.zerosmod.vfx.client.render.Texture3DManager;
import org.darkoro.zerosmod.vfx.client.render.RenderState;
import org.darkoro.zerosmod.vfx.client.render.ScreenQuad;
import org.darkoro.zerosmod.vfx.client.render.SceneColorHelper;
import org.darkoro.zerosmod.vfx.client.render.ShaderProgram;
import org.darkoro.zerosmod.vfx.client.vfx.VFXComponent;
import org.darkoro.zerosmod.vfx.client.vfx.VFXInstance;
import org.darkoro.zerosmod.vfx.client.vfx.VFXManager;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Effects frame: collects the components of every visible instance, sorts them across effects
 * (opaque, legacy refractions, translucent farthest to nearest, distortions) and draws them into the HDR targets;
 * then bloom and the final composite onto the scene in a single pass.
 * If the HDR targets are unavailable it draws directly onto the scene (without bloom).
 */
public final class VFXPipeline {

    private static final VFXPipeline INSTANCE = new VFXPipeline();

    public static VFXPipeline get() {
        return INSTANCE;
    }

    private final VFXRenderTargets targets = new VFXRenderTargets();
    private final List<DrawItem> items = new ArrayList<>();
    private int drawnLastFrame;
    private static final boolean TRACE = Boolean.getBoolean("zerosmod.vfx.trace");
    private int traceFrame;

    private VFXPipeline() {}

    /** One component of an instance, with the frame's sort key. */
    static final class DrawItem {
        VFXInstance instance;
        VFXComponent component;
        int componentIndex;
        VFXComponent.RenderLayer layer;
        double distanceSq;
        float glow;
        boolean glowOnly;
    }

    private static final Comparator<DrawItem> ORDER = new Comparator<DrawItem>() {
        @Override
        public int compare(DrawItem a, DrawItem b) {
            int l = a.layer.compareTo(b.layer);
            if (l != 0) return l;
            if (a.layer == VFXComponent.RenderLayer.TRANSLUCENT && a.instance != b.instance) {
                int d = Double.compare(b.distanceSq, a.distanceSq); // far -> near
                if (d != 0) return d;
            }
            if (a.instance != b.instance) return Long.compare(a.instance.getSequence(), b.instance.getSequence());
            return Integer.compare(a.componentIndex, b.componentIndex);
        }
    };

    private final List<DrawItem> pool = new ArrayList<>();

    private DrawItem obtain(int index) {
        while (pool.size() <= index) pool.add(new DrawItem());
        return pool.get(index);
    }

    public int getDrawnLastFrame() {
        return drawnLastFrame;
    }

    /** Components that threw while drawing since start-up (the engine keeps going; callers may react). */
    public int getRenderErrors() {
        return renderErrors;
    }

    private int renderErrors;

    /** Draws the visible components of {@code instances}. */
    public void render(List<VFXInstance> instances, float partialTicks) {
        Minecraft mc = Minecraft.getMinecraft();
        Entity view = mc.renderViewEntity;
        if (view == null) return;

        double camX = view.lastTickPosX + (view.posX - view.lastTickPosX) * partialTicks;
        double camY = view.lastTickPosY + (view.posY - view.lastTickPosY) * partialTicks;
        double camZ = view.lastTickPosZ + (view.posZ - view.lastTickPosZ) * partialTicks;

        // Drivers run here: an invisible or culled instance costs no GL work at all
        collect(instances, partialTicks, camX, camY + view.getEyeHeight(), camZ);
        if (items.isEmpty()) {
            drawnLastFrame = 0;
            return;
        }

        VFXRenderContext.captureFrame(camX, camY, camZ, partialTicks, mc.displayWidth, mc.displayHeight);
        // Scene depth (soft particles) and 3D noise shared by every material
        DepthCaptureHelper.capture();
        DepthCaptureHelper.bindToUnit(1);
        Texture3DManager.bindToUnit(2);
        boolean depthBound = true;

        boolean layer = false;
        try {
            if (VFXSettings.hdrPipeline && mainFramebufferBound(mc)) {
                // The scene must be captured before binding the targets: legacy refractions and the composite read it
                RenderState.checkGl("before vfx");
                SceneColorHelper.forceCapture();
                RenderState.checkGl("scene capture");
                layer = targets.prepare();
                RenderState.checkGl("prepare targets");
            }

            VFXRenderContext.setLayerActive(layer);
            try {
                drawItems(layer, partialTicks, camX, camY, camZ);
            } finally {
                RenderState.endShared(); // before leaving the targets: it also restores their draw buffers
                VFXRenderContext.setLayerActive(false);
                VFXRenderContext.setGlowWeight(0f);
                ShaderProgram.release();
                if (layer) {
                    mc.getFramebuffer().bindFramebuffer(true);
                }
            }
        } finally {
            if (depthBound) {
                DepthCaptureHelper.unbind(1);
                Texture3DManager.unbind(2);
            }
        }

        if (layer) {
            composite(mc);
        }
        drawnLastFrame = items.size();
        if (TRACE && (++traceFrame % 10) == 0) {
            int[] perLayer = new int[VFXComponent.RenderLayer.values().length];
            for (DrawItem it : items) perLayer[it.layer.ordinal()]++;
            VFXEngine.LOGGER.info("[VFX] [pipeline] layer=" + layer + " items=" + items.size() + " per layer="
                + java.util.Arrays.toString(perLayer));
        }
    }

    /**
     * The HDR targets share Minecraft's depth and are composited onto Minecraft's framebuffer: only valid when that
     * framebuffer is the one bound (not with OptiFine shaders or fast render, which draw the world elsewhere).
     */
    private static boolean mainFramebufferBound(Minecraft mc) {
        if (!VFXRenderTargets.isSupported()) return false;
        net.minecraft.client.shader.Framebuffer main = mc.getFramebuffer();
        if (main == null || main.framebufferObject < 0) return false;
        try {
            return GL11.glGetInteger(org.lwjgl.opengl.GL30.GL_FRAMEBUFFER_BINDING) == main.framebufferObject;
        } catch (Throwable t) {
            return false;
        }
    }

    private void collect(List<VFXInstance> instances, float partialTicks, double camX, double camY, double camZ) {
        items.clear();
        int n = 0;
        for (VFXInstance inst : instances) {
            if (inst.isDead()) continue;
            if (inst.getDriver() != null) inst.drive(partialTicks, true);
            if (!inst.isVisible()) continue;
            double dx = inst.getRenderX(partialTicks) - camX;
            double dy = inst.getRenderY(partialTicks) - camY;
            double dz = inst.getRenderZ(partialTicks) - camZ;
            double distSq = dx * dx + dy * dy + dz * dz;
            float cull = inst.getCullDistance();
            if (cull > 0f && distSq > (double) cull * cull) continue;
            org.darkoro.zerosmod.vfx.client.vfx.VFXBlueprint bp = inst.getBlueprint();
            List<VFXComponent> comps = inst.getComponents();
            for (int i = 0; i < comps.size(); i++) {
                VFXComponent c = comps.get(i);
                if (inst.isLingering() && !c.keepsAlive(inst)) continue;
                float maxDistance = bp != null ? bp.getMaxDistance(i) : 0f;
                if (maxDistance > 0f && distSq > (double) maxDistance * maxDistance) continue;
                VFXComponent.RenderLayer layer = c.getRenderLayer();
                if (layer == VFXComponent.RenderLayer.DISTORTION && !VFXSettings.distortion) continue;
                boolean glowOnly = c.isGlowOnly();
                float glow = VFXSettings.bloom ? c.getGlowWeight() : 0f;
                if (glowOnly && glow <= 0f) continue; // a halo with nothing to add
                DrawItem item = obtain(n++);
                item.instance = inst;
                item.component = c;
                item.componentIndex = i;
                item.layer = layer;
                item.distanceSq = distSq;
                item.glow = glow;
                item.glowOnly = glowOnly;
                items.add(item);
            }
        }
        Collections.sort(items, ORDER);
    }

    private void drawItems(boolean layer, float partialTicks, double camX, double camY, double camZ) {
        for (DrawItem item : items) {
            if (item.glowOnly && !layer) continue; // glow-only needs the glow target
            // Consecutive components that manage their own state share a single save/restore of the GL attributes
            if (RenderState.sharedStateEnabled && item.component.sharesRenderState()) {
                RenderState.beginShared();
            } else {
                RenderState.endShared();
            }
            if (layer) {
                if (item.glowOnly) {
                    targets.selectGlowOnly();
                } else if (item.layer == VFXComponent.RenderLayer.DISTORTION) {
                    // Distortion shaders write all three targets (optional light, no glow, offset)
                    targets.selectAll();
                } else if (item.glow > 0f) {
                    targets.selectColorAndGlow();
                } else {
                    targets.selectColorOnly();
                }
            }
            // Without HDR targets, distortion components fall back to legacy refraction by themselves (or draw nothing)
            VFXRenderContext.setGlowWeight(item.layer == VFXComponent.RenderLayer.DISTORTION ? 0f : item.glow);
            try {
                item.instance.renderComponent(item.component, partialTicks, camX, camY, camZ);
            } catch (Throwable t) {
                renderErrors++;
                VFXEngine.LOGGER.error("[VFX] Error rendering " + item.component.getClass().getSimpleName()
                    + " (" + item.instance.getBlueprint().getId() + ")", t);
                RenderState.endAll();
                RenderState.endShared(); // whatever state the component left behind is undone here
            }
        }
    }

    private void composite(Minecraft mc) {
        int w = targets.getWidth();
        int h = targets.getHeight();

        int bloomTex = -1;
        if (VFXSettings.bloom && VFXSettings.bloomIntensity > 0f) {
            bloomTex = BloomRenderer.process(targets.texture(VFXRenderTargets.GLOW), w, h, VFXSettings.bloomScatter);
            RenderState.checkGl("bloom");
            mc.getFramebuffer().bindFramebuffer(true);
        }

        ShaderProgram shader = VFXManager.getInstance().getShader("vfx_composite");
        if (shader == null || SceneColorHelper.getTextureId() < 0) return;

        VFXPostStack.Settings post = VFXPostStack.get().evaluate();

        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        try {
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDepthMask(false);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_FOG);
            GL11.glDisable(GL11.GL_ALPHA_TEST);
            GL11.glDisable(GL11.GL_BLEND);
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glColorMask(true, true, true, true);

            shader.use();
            shader.setInt("u_scene", 0);
            shader.setInt("u_vfx", 1);
            shader.setInt("u_bloom", 2);
            shader.setInt("u_distortion", 3);
            shader.setInt("u_hasBloom", bloomTex >= 0 ? 1 : 0);
            shader.setInt("u_hasDistortion", VFXSettings.distortion ? 1 : 0);
            shader.setFloat("u_bloomIntensity", VFXSettings.bloomIntensity);
            shader.setFloat("u_whitePoint", 2.5f);
            shader.setFloat("u_time", (float) ((System.nanoTime() / 1000000L) % 1000000L) / 1000.0f);
            shader.setVec2("u_resolution", w, h);

            shader.setInt("u_postActive", post.active ? 1 : 0);
            shader.setFloat("u_exposure", post.exposure);
            shader.setFloat("u_saturation", post.saturation);
            shader.setVec3("u_tint", post.tintR, post.tintG, post.tintB);
            shader.setFloat("u_vignette", post.vignette);
            shader.setFloat("u_chromatic", post.chromatic);
            shader.setVec2("u_focus", post.focusX, post.focusY);
            shader.setFloat("u_contrast", post.contrast);
            shader.setInt("u_debugView", VFXSettings.debugView);

            bind(0, SceneColorHelper.getTextureId());
            bind(1, targets.texture(VFXRenderTargets.COLOR));
            bind(2, bloomTex >= 0 ? bloomTex : 0);
            bind(3, targets.texture(VFXRenderTargets.DISTORTION));

            ScreenQuad.draw(w, h);
            RenderState.checkGl("composite");

            for (int unit = 3; unit >= 0; unit--) bind(unit, 0);
            ShaderProgram.release();
        } finally {
            GL11.glPopAttrib();
        }
        // Whatever comes next (impact frames, sketch) must re-read the final image
        SceneColorHelper.resetFrame();
    }

    private static void bind(int unit, int texture) {
        GL13.glActiveTexture(GL13.GL_TEXTURE0 + unit);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
        if (unit != 0) GL13.glActiveTexture(GL13.GL_TEXTURE0);
    }

    /** Releases the GPU resources (context change, shutdown). */
    public void release() {
        targets.release();
    }
}
