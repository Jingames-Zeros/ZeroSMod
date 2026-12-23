package org.darkoro.zerosmod.vfx.client.vfx.component;

import org.darkoro.zerosmod.vfx.client.render.BloomRenderer;
import org.darkoro.zerosmod.vfx.client.render.MeshCache;
import org.darkoro.zerosmod.vfx.client.render.RenderState;
import org.darkoro.zerosmod.vfx.client.render.SceneColorHelper;
import org.darkoro.zerosmod.vfx.client.render.ShaderProgram;
import org.darkoro.zerosmod.vfx.client.render.pipeline.VFXRenderContext;
import org.darkoro.zerosmod.vfx.client.vfx.Easing;
import org.darkoro.zerosmod.vfx.client.vfx.VFXComponent;
import org.darkoro.zerosmod.vfx.client.vfx.VFXInstance;
import org.darkoro.zerosmod.vfx.client.vfx.VFXManager;
import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.GL11;

/**
 * Component for optical distortion and background refraction (heat haze / shockwave refraction).
 * Captures the world frame and bends the view rays behind the effect to create
 * the optical illusion of a shockwave or extreme heat.
 */
public class DistortionComponent implements VFXComponent {

    private static int screenTextureId = -1;
    private static int lastWidth = -1;
    private static int lastHeight = -1;

    private float startRadius = 0.5f;
    private float endRadius = 9.0f;
    private Easing radiusEasing = Easing.OUT_QUAD;
    private float distortionStrength = 0.045f;
    private double offsetY = 0.1;

    public DistortionComponent(float startRadius, float endRadius, float strength) {
        this.startRadius = startRadius;
        this.endRadius = endRadius;
        this.distortionStrength = strength;
    }

    @Override
    public void tick(VFXInstance instance) {
    }

    @Override
    public void render(VFXInstance instance, float partialTicks, float progress) {
        if (BloomRenderer.isCapturing()) return;

        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null) return;
        int width = mc.displayWidth;
        int height = mc.displayHeight;

        if (width <= 0 || height <= 0) return;

        boolean offsetPass = VFXRenderContext.canWriteDistortion();
        if (!offsetPass) {
            SceneColorHelper.capture();
            SceneColorHelper.bindToUnit(0);
        }

        float currentRadius = radiusEasing.interpolate(startRadius, endRadius, progress) * instance.getScaleModifier();

        RenderState.begin(offsetPass ? RenderState.BlendMode.ADDITIVE : RenderState.BlendMode.NORMAL, false, false);
        ShaderProgram shader = null;
        try {
            shader = VFXManager.getInstance().getShader(offsetPass ? "distortion_offset" : "distortion");
            if (shader != null) {
                shader.use();
                shader.setInt("u_screenTexture", 0);
                shader.setVec2("u_screenSize", width, height);
                shader.setFloat("u_strength", distortionStrength);
                shader.setFloat("u_progress", progress);
            }

            GL11.glPushMatrix();
            try {
                GL11.glTranslated(0.0, offsetY, 0.0);
                GL11.glScalef(currentRadius, 1.0f, currentRadius);

                MeshCache.renderRing();
            } finally {
                GL11.glPopMatrix();
            }
        } finally {
            if (shader != null) {
                ShaderProgram.release();
            }
            RenderState.end();
        }
    }

    public float getStartRadius() {
        return startRadius;
    }

    public float getEndRadius() {
        return endRadius;
    }

    public float getStrength() {
        return distortionStrength;
    }

    public double getOffsetY() {
        return offsetY;
    }

    @Override
    public RenderLayer getRenderLayer() {
        return RenderLayer.DISTORTION;
    }
}
