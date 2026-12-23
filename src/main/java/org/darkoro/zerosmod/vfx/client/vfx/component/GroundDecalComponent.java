package org.darkoro.zerosmod.vfx.client.vfx.component;

import org.darkoro.zerosmod.vfx.client.render.MeshCache;
import org.darkoro.zerosmod.vfx.client.render.RenderState;
import org.darkoro.zerosmod.vfx.client.render.ShaderProgram;
import org.darkoro.zerosmod.vfx.client.vfx.Easing;
import org.darkoro.zerosmod.vfx.client.vfx.VFXComponent;
import org.darkoro.zerosmod.vfx.client.vfx.VFXInstance;
import org.darkoro.zerosmod.vfx.client.vfx.VFXManager;
import org.lwjgl.opengl.GL11;

/**
 * Ground decal component projected onto the terrain (craters and cracks of molten energy).
 * Stays stamped on the ground without destroying blocks and fades out gradually.
 */
public class GroundDecalComponent implements VFXComponent {

    private float startRadius = 0.5f;
    private float endRadius = 6.0f;
    private Easing radiusEasing = Easing.OUT_EXPO;

    private float startAlpha = 1.0f;
    private float endAlpha = 0.0f;
    private Easing alphaEasing = Easing.IN_QUAD;

    private float[] color = new float[]{1.0f, 0.2f, 0.85f}; // Hakai magenta by default
    private double offsetY = 0.025; // Above the block to avoid Z-fighting

    public GroundDecalComponent(float startRadius, float endRadius) {
        this.startRadius = startRadius;
        this.endRadius = endRadius;
    }

    @Override
    public void tick(VFXInstance instance) {
    }

    @Override
    public void render(VFXInstance instance, float partialTicks, float progress) {
        float currentRadius = radiusEasing.interpolate(startRadius, endRadius, progress) * instance.getScaleModifier();
        float currentAlpha = alphaEasing.interpolate(startAlpha, endAlpha, progress);

        float r = color[0], g = color[1], b = color[2];
        int override = instance.getColorOverride();
        if (override != -1) {
            r = ((override >> 16) & 0xFF) / 255.0f;
            g = ((override >> 8) & 0xFF) / 255.0f;
            b = (override & 0xFF) / 255.0f;
        }

        RenderState.begin(RenderState.BlendMode.NORMAL, false, false);
        ShaderProgram shader = null;
        try {
            shader = VFXManager.getInstance().getShader("decal_cracks");
            if (shader != null) {
                shader.use();
                shader.setFloat("u_progress", progress);
                shader.setVec3("u_color", r, g, b);
                shader.setFloat("u_alpha", currentAlpha);
            }

            GL11.glPushMatrix();
            try {
                GL11.glTranslated(0.0, offsetY, 0.0);
                // Rotate the horizontal quad onto the floor plane
                GL11.glRotatef(90.0f, 1.0f, 0.0f, 0.0f);
                GL11.glScalef(currentRadius * 2.0f, currentRadius * 2.0f, 1.0f);

                MeshCache.renderQuad();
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

    public GroundDecalComponent setColor(float r, float g, float b) {
        this.color = new float[]{r, g, b};
        return this;
    }

    public GroundDecalComponent setRadius(Easing easing, float start, float end) {
        this.radiusEasing = easing;
        this.startRadius = start;
        this.endRadius = end;
        return this;
    }

    public GroundDecalComponent setAlpha(Easing easing, float start, float end) {
        this.alphaEasing = easing;
        this.startAlpha = start;
        this.endAlpha = end;
        return this;
    }
}
