package org.darkoro.zerosmod.vfx.client.vfx.component;

import org.darkoro.zerosmod.vfx.client.render.DepthCaptureHelper;
import org.darkoro.zerosmod.vfx.client.render.MeshCache;
import org.darkoro.zerosmod.vfx.client.render.RenderState;
import org.darkoro.zerosmod.vfx.client.render.ShaderProgram;
import org.darkoro.zerosmod.vfx.client.vfx.Easing;
import org.darkoro.zerosmod.vfx.client.vfx.VFXComponent;
import org.darkoro.zerosmod.vfx.client.vfx.VFXInstance;
import org.darkoro.zerosmod.vfx.client.vfx.VFXManager;
import org.lwjgl.opengl.GL11;

/**
 * Component for ring shockwaves expanding quickly on the ground or in the air.
 */
public class ShockwaveComponent implements VFXComponent {

    private float startRadius = 0.5f;
    private float endRadius = 6.0f;
    private Easing radiusEasing = Easing.OUT_QUAD;

    private float startAlpha = 1.0f;
    private float endAlpha = 0.0f;
    private Easing alphaEasing = Easing.IN_QUAD;

    private float[] color = new float[]{1.0f, 0.9f, 0.5f};
    private double offsetY = 0.05; // Slightly above the block to avoid Z-fighting with the terrain

    public ShockwaveComponent() {}

    @Override
    public void tick(VFXInstance instance) {
    }

    @Override
    public void render(VFXInstance instance, float partialTicks, float progress) {
        float currentRadius = radiusEasing.interpolate(startRadius, endRadius, progress) * instance.getScaleModifier();
        float currentAlpha = alphaEasing.interpolate(startAlpha, endAlpha, progress);

        float r = color[0];
        float g = color[1];
        float b = color[2];
        if (tint.isActive()) {
            float[] rgb = {r, g, b};
            tint.apply(instance, rgb);
            r = rgb[0];
            g = rgb[1];
            b = rgb[2];
        }

        int override = instance.getColorOverride();
        if (override != -1) {
            r = ((override >> 16) & 0xFF) / 255.0f;
            g = ((override >> 8) & 0xFF) / 255.0f;
            b = (override & 0xFF) / 255.0f;
        }

        RenderState.begin(RenderState.BlendMode.ADDITIVE, false, false);
        ShaderProgram shader = null;
        try {
            shader = VFXManager.getInstance().getShader("shockwave");
            if (shader != null) {
                shader.use();
                shader.setFloat("u_progress", progress);
                shader.setVec4("u_color", r, g, b, currentAlpha);
                DepthCaptureHelper.setupShaderDepthUniforms(shader, 0.5f);
            }

            GL11.glPushMatrix();
            try {
                GL11.glTranslated(0.0, offsetY, 0.0);
                GL11.glScalef(currentRadius, 1.0f, currentRadius);

                GL11.glColor4f(r, g, b, currentAlpha);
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

    public ShockwaveComponent setRadius(Easing easing, float start, float end) {
        this.radiusEasing = easing;
        this.startRadius = start;
        this.endRadius = end;
        return this;
    }

    public ShockwaveComponent setAlpha(Easing easing, float start, float end) {
        this.alphaEasing = easing;
        this.startAlpha = start;
        this.endAlpha = end;
        return this;
    }

    public ShockwaveComponent setColor(float r, float g, float b) {
        this.color = new float[]{r, g, b};
        return this;
    }

    private org.darkoro.zerosmod.vfx.client.vfx.VFXTint tint = org.darkoro.zerosmod.vfx.client.vfx.VFXTint.OFF;

    /** Binds the ring colour to an instance tint ({@code "tint"}/{@code "tintMix"}). */
    public ShockwaveComponent setTint(org.darkoro.zerosmod.vfx.client.vfx.VFXTint tint) {
        this.tint = tint == null ? org.darkoro.zerosmod.vfx.client.vfx.VFXTint.OFF : tint;
        return this;
    }

    public ShockwaveComponent setOffsetY(double offsetY) {
        this.offsetY = offsetY;
        return this;
    }

    public double getOffsetY() {
        return offsetY;
    }

    public float getStartRadius() {
        return startRadius;
    }

    public float getEndRadius() {
        return endRadius;
    }

    public float[] getColor() {
        return color;
    }

    @Override
    public boolean isEmissive() {
        return true;
    }
}
