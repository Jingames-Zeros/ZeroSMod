package org.darkoro.zerosmod.vfx.client.vfx.component;

import org.darkoro.zerosmod.vfx.client.render.BloomRenderer;
import org.darkoro.zerosmod.vfx.client.render.MeshCache;
import org.darkoro.zerosmod.vfx.client.render.RenderState;
import org.darkoro.zerosmod.vfx.client.render.SceneColorHelper;
import org.darkoro.zerosmod.vfx.client.render.ShaderProgram;
import org.darkoro.zerosmod.vfx.client.vfx.VFXComponent;
import org.darkoro.zerosmod.vfx.client.vfx.VFXInstance;
import org.darkoro.zerosmod.vfx.client.vfx.VFXManager;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;

import java.nio.ByteBuffer;

/**
 * 3D gravitational lensing component (Einstein spacetime curvature).
 * Anchored in the 3D space of the Minecraft world, it captures the background and bends the light
 * of the blocks, sky and surroundings around the singularity,
 * preserving the real 3D sphere of the event horizon and natural depth testing.
 */
public class GravitationalLensingComponent implements VFXComponent {

    private static int screenTextureId = -1;
    private static int lastWidth = -1;
    private static int lastHeight = -1;

    private float worldScale = 8.5f;
    private float distortionStrength = 0.45f;
    private double offsetY = 0.0;

    public GravitationalLensingComponent(float worldScale, float distortionStrength) {
        this.worldScale = worldScale;
        this.distortionStrength = distortionStrength;
    }

    public GravitationalLensingComponent(float worldScale) {
        this(worldScale, 0.45f);
    }

    @Override
    public void tick(VFXInstance instance) {
    }

    @Override
    public void render(VFXInstance instance, float partialTicks, float progress) {
        // Avoid a duplicate capture during the bloom pass to maximise performance
        if (BloomRenderer.isCapturing()) return;

        Minecraft mc = Minecraft.getMinecraft();
        int width = mc.displayWidth;
        int height = mc.displayHeight;

        if (width <= 0 || height <= 0) return;

        Entity viewEntity = mc.renderViewEntity;
        if (viewEntity == null) return;

        SceneColorHelper.capture();

        // Isolated rendering in 3D space: depth test on for correct occlusion by foreground blocks
        RenderState.begin(RenderState.BlendMode.NORMAL, false, false);
        ShaderProgram shader = null;
        try {
            SceneColorHelper.bindToUnit(0);

            shader = VFXManager.getInstance().getShader("gravitational_lens");
            if (shader != null) {
                shader.use();
                shader.setInt("u_screenTexture", 0);
                shader.setVec2("u_screenSize", width, height);
                shader.setFloat("u_strength", distortionStrength);
                shader.setFloat("u_time", (instance.getAge() + partialTicks) * 0.05f);
            }

            GL11.glPushMatrix();
            try {
                GL11.glTranslated(0.0, offsetY, 0.0);

                // Camera-facing alignment in 3D space (Minecraft's frustum handles culling naturally)
                GL11.glRotatef(-viewEntity.rotationYaw, 0.0f, 1.0f, 0.0f);
                GL11.glRotatef(viewEntity.rotationPitch, 1.0f, 0.0f, 0.0f);

                // Size of the gravitational field
                float quadScale = worldScale * instance.getScaleModifier() * 2.0f;
                GL11.glScalef(quadScale, quadScale, quadScale);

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

    public GravitationalLensingComponent setWorldScale(float worldScale) {
        this.worldScale = worldScale;
        return this;
    }

    public GravitationalLensingComponent setDistortionStrength(float distortionStrength) {
        this.distortionStrength = distortionStrength;
        return this;
    }

    public GravitationalLensingComponent setOffsetY(double offsetY) {
        this.offsetY = offsetY;
        return this;
    }

    @Override
    public RenderLayer getRenderLayer() {
        return RenderLayer.SCENE_EFFECT;
    }
}
