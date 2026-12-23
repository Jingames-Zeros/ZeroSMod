package org.darkoro.zerosmod.vfx.client.vfx.component;

import org.darkoro.zerosmod.vfx.client.render.DepthCaptureHelper;
import org.darkoro.zerosmod.vfx.client.render.MeshCache;
import org.darkoro.zerosmod.vfx.client.render.RenderState;
import org.darkoro.zerosmod.vfx.client.render.ShaderProgram;
import org.darkoro.zerosmod.vfx.client.render.pipeline.VFXRenderContext;
import org.darkoro.zerosmod.vfx.client.render.Texture3DManager;
import org.darkoro.zerosmod.vfx.client.vfx.Easing;
import org.darkoro.zerosmod.vfx.client.vfx.VFXComponent;
import org.darkoro.zerosmod.vfx.client.vfx.ValueSpec;
import org.darkoro.zerosmod.vfx.client.vfx.VFXInstance;
import org.darkoro.zerosmod.vfx.client.vfx.VFXManager;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;

/**
 * Component rendering animated 3D meshes (energy spheres, aura shells, rings, billboards)
 * with support for custom GLSL shaders, scale/alpha curves, rotations and camera-facing billboards.
 */
public class MeshComponent implements VFXComponent {

    public enum MeshType {
        SPHERE,
        AURA_CYLINDER,
        AURA_CAPSULE,
        STAR_FLAME,
        LOW_POLY_ROCK,
        RING,
        THIN_RING,
        DOME,
        DISC,
        BEAM_TUBE,
        QUAD,
        BILLBOARD_QUAD,
        ACCRETION_DISK,
        CUBE,
        BOX,
        CYLINDER,
        CONE,
        PLANE
    }

    private MeshType meshType = MeshType.SPHERE;
    private String shaderName;
    private ResourceLocation texture;

    // Non-uniform 3D scale
    private float startScaleX = 1.0f, startScaleY = 1.0f, startScaleZ = 1.0f;
    private float endScaleX = 1.0f, endScaleY = 1.0f, endScaleZ = 1.0f;
    private Easing scaleEasing = Easing.LINEAR;

    // Pivot offset (local rotation and scaling pivot)
    private float pivotX = 0.0f, pivotY = 0.0f, pivotZ = 0.0f;

    // Cloner / array modifier (MoGraph Cinema 4D style)
    private int arrayCount = 1;
    private float arrayStepPosX = 0.0f, arrayStepPosY = 0.0f, arrayStepPosZ = 0.0f;
    private float arrayStepRotPitch = 0.0f, arrayStepRotYaw = 0.0f, arrayStepRotRoll = 0.0f;
    private float arrayStepScaleX = 0.0f, arrayStepScaleY = 0.0f, arrayStepScaleZ = 0.0f;
    private float arrayPhaseDelay = 0.0f;

    // Universal multi-layer shader parameters
    private float[] hotCoreColor = null;
    private float[] rimColor = null;
    private float rimPower = 3.0f;
    private float noiseSpeed = 1.0f;
    private float noiseScale = 2.0f;
    private float bloomMultiplier = 1.5f;
    private boolean invertedCore = false;
    private float filamentStrength = 0.85f;
    private float distortionStrength = 0.12f;
    private float celBands = 3.0f;
    private float steppedFps = 0.0f;
    private float erode = 0.28f;
    private float billow = 0.16f;
    private float contact = 0.65f;

    private float startAlpha = 1.0f;
    private float endAlpha = 1.0f;
    private Easing alphaEasing = Easing.LINEAR;

    private float[] startColor = new float[]{1.0f, 1.0f, 1.0f};
    private float[] endColor = new float[]{1.0f, 1.0f, 1.0f};
    private Easing colorEasing = Easing.LINEAR;

    private float rotationSpeedYaw = 0.0f;
    private float rotationSpeedPitch = 0.0f;
    private float rotationSpeedRoll = 0.0f;

    private float initialYaw = 0.0f;
    private float initialPitch = 0.0f;
    private float initialRoll = 0.0f;

    private double offsetX = 0.0;
    private double offsetY = 0.0;
    private double offsetZ = 0.0;

    private boolean billboard = false;

    private RenderState.BlendMode blendMode = RenderState.BlendMode.ADDITIVE;
    private boolean depthMask = false;
    private boolean cullFace = false;

    public MeshComponent() {
        this(MeshType.SPHERE);
    }

    public MeshComponent(MeshType meshType) {
        this.meshType = meshType;
        if (meshType == MeshType.BILLBOARD_QUAD) {
            this.billboard = true;
        }
    }

    @Override
    public void tick(VFXInstance instance) {
    }

    @Override
    public boolean sharesRenderState() {
        return true;
    }

    @Override
    public void render(VFXInstance instance, float partialTicks, float progress) {
        float renderProgress = progress;
        float timeTicks = instance.getAge() + partialTicks;

        // Quantized Stepped Sakuga Timing ("On 2s" / 12-16 FPS vs 60 FPS smooth)
        if (steppedFps > 0.0f) {
            float stepTicks = 20.0f / steppedFps;
            timeTicks = (float) (Math.floor(timeTicks / stepTicks) * stepTicks);
            if (instance.getMaxAge() > 0) {
                float effectiveTicks = instance.isLooping() ? (timeTicks % (float) instance.getMaxAge()) : timeTicks;
                renderProgress = Math.max(0.0f, Math.min(1.0f, effectiveTicks / (float) instance.getMaxAge()));
            }
        }

        float currentAlpha = alphaEasing.interpolate(startAlpha, endAlpha, renderProgress);

        float r = colorEasing.interpolate(startColor[0], endColor[0], renderProgress);
        float g = colorEasing.interpolate(startColor[1], endColor[1], renderProgress);
        float b = colorEasing.interpolate(startColor[2], endColor[2], renderProgress);

        if (alphaSpec != null) {
            currentAlpha = Math.max(0.0f, alphaSpec.eval(renderProgress)[0]);
        }
        if (colorSpec != null) {
            colorSpec.evalInto(renderProgress, SCRATCH4);
            r = SCRATCH4[0];
            g = SCRATCH4[1];
            b = SCRATCH4[2];
        }
        if (tint.isActive()) {
            SCRATCH3[0] = r;
            SCRATCH3[1] = g;
            SCRATCH3[2] = b;
            tint.apply(instance, SCRATCH3);
            r = SCRATCH3[0];
            g = SCRATCH3[1];
            b = SCRATCH3[2];
        }

        // If the instance has a colour override
        int override = instance.getColorOverride();
        if (override != -1) {
            r = ((override >> 16) & 0xFF) / 255.0f;
            g = ((override >> 8) & 0xFF) / 255.0f;
            b = (override & 0xFF) / 255.0f;
        }

        // Distortion-only mesh (material.distortion): writes the air offset, not colour
        boolean distortMode = meshDistortion > 0f;
        if (distortMode && !org.darkoro.zerosmod.vfx.client.render.pipeline.VFXRenderContext.canWriteDistortion()) return;

        // Data-driven size and placement (expressions over the instance variables)
        float dynX = 1f, dynY = 1f, dynZ = 1f;
        if (scaleSpec != null) {
            scaleSpec.evalInto(renderProgress, SCRATCH4);
            dynX = SCRATCH4[0];
            dynY = scaleSpec.getDimension() >= 3 ? SCRATCH4[1] : dynX;
            dynZ = scaleSpec.getDimension() >= 3 ? SCRATCH4[2] : dynX;
        }
        double offX = offsetX, offY = offsetY, offZ = offsetZ;
        if (offsetSpec != null) {
            offsetSpec.evalInto(renderProgress, SCRATCH4);
            offX = SCRATCH4[0];
            offY = offsetSpec.getDimension() >= 3 ? SCRATCH4[1] : 0f;
            offZ = offsetSpec.getDimension() >= 3 ? SCRATCH4[2] : 0f;
        }

        RenderState.begin(distortMode ? RenderState.BlendMode.ADDITIVE : blendMode, depthMask && !distortMode, cullFace);
        ShaderProgram shader = null;
        try {
            if (towardCamera != null) {
                applyTowardCamera(instance, partialTicks, towardCamera.eval1(renderProgress) * instance.getScaleModifier());
            }
            if (texture != null) {
                GL11.glEnable(GL11.GL_TEXTURE_2D);
                Minecraft.getMinecraft().getTextureManager().bindTexture(texture);
            }

            if (shaderName != null || distortMode) {
            String effectiveShader = distortMode ? "distort_mesh" : shaderName;
            if ("default".equalsIgnoreCase(effectiveShader) || "none".equalsIgnoreCase(effectiveShader)) {
                if (hotCoreColor != null || rimColor != null) {
                    effectiveShader = "celestial_void";
                } else {
                    effectiveShader = null;
                }
            }
            if (effectiveShader != null) {
                shader = VFXManager.getInstance().getShader(effectiveShader);
            }
            if (shader != null) {
                shader.use();
                shader.setFloat("u_time", timeTicks * 0.05f);
                shader.setFloat("u_progress", renderProgress);
                shader.setVec4("u_color", r, g, b, currentAlpha);
                shader.setFloat("u_distortion", meshDistortion);
                shader.setInt("u_texture", 0);

                if (hotCoreColor != null) {
                    shader.setVec3("u_hotCoreColor", hotCoreColor[0], hotCoreColor[1], hotCoreColor[2]);
                }
                if (rimColor != null) {
                    shader.setVec3("u_rimColor", rimColor[0], rimColor[1], rimColor[2]);
                }
                shader.setFloat("u_rimPower", rimPower);
                shader.setFloat("u_noiseSpeed", noiseSpeed);
                shader.setFloat("u_noiseScale", noiseScale);
                shader.setFloat("u_bloomMultiplier", bloomMultiplier);
                shader.setFloat("u_invertedCore", invertedCore ? 1.0f : 0.0f);
                shader.setFloat("u_filamentStrength", filamentStrength);
                shader.setFloat("u_distortionStrength", distortionStrength);
                shader.setFloat("u_celBands", celBands);
                shader.setFloat("u_steppedFps", steppedFps);
                shader.setFloat("u_erode", erode);
                shader.setFloat("u_billow", billow);
                shader.setFloat("u_contact", contact);

                DepthCaptureHelper.setupShaderDepthUniforms(shader, softFade >= 0f ? softFade : 0.8f);
                DepthCaptureHelper.bindToUnit(1);
                Texture3DManager.setupShaderNoiseUniform(shader);

                // Custom uniforms and textures declared in the JSON ("material")
                applyCustomUniforms(shader, renderProgress);

                Entity viewEntity = Minecraft.getMinecraft().renderViewEntity;
                if (viewEntity != null && (shader.hasUniform("u_viewElevation") || shader.hasUniform("u_viewAzimuth")
                    || shader.hasUniform("u_camDistance") || shader.hasUniform("u_meshScale"))) {
                    double camX = viewEntity.lastTickPosX + (viewEntity.posX - viewEntity.lastTickPosX) * partialTicks;
                    double camY = viewEntity.lastTickPosY + (viewEntity.posY - viewEntity.lastTickPosY) * partialTicks + viewEntity.getEyeHeight();
                    double camZ = viewEntity.lastTickPosZ + (viewEntity.posZ - viewEntity.lastTickPosZ) * partialTicks;

                    double objX = instance.getCurrentX() + offsetX;
                    double objY = instance.getCurrentY() + offsetY;
                    double objZ = instance.getCurrentZ() + offsetZ;

                    double dx = camX - objX;
                    double dy = camY - objY;
                    double dz = camZ - objZ;
                    double distXZ = Math.sqrt(dx * dx + dz * dz);
                    double dist3D = Math.sqrt(distXZ * distXZ + dy * dy);

                    float theta = (float) Math.atan2(dy, Math.max(0.001, distXZ));
                    float phi = (float) Math.atan2(dz, dx);

                    shader.setFloat("u_viewElevation", theta);
                    shader.setFloat("u_viewAzimuth", phi);
                    shader.setFloat("u_camDistance", (float) dist3D);
                    shader.setFloat("u_meshScale", Math.max(0.001f, (scaleSpec != null ? dynZ : startScaleZ) * instance.getScaleModifier()));
                }
            }
        }

        if (shader == null) ShaderProgram.release(); // fixed function: a shared run may still have a program bound

        // Iterate the array / cloner modifier replicas
        int count = Math.max(1, arrayCount);
        for (int i = 0; i < count; i++) {
            float instProgress = renderProgress;
            if (arrayPhaseDelay > 0.0f && instance.getMaxAge() > 0) {
                float delayFraction = (i * arrayPhaseDelay) / (float) instance.getMaxAge();
                instProgress = renderProgress - delayFraction;
                if (instance.isLooping()) {
                    while (instProgress < 0.0f) instProgress += 1.0f;
                } else {
                    instProgress = Math.max(0.0f, Math.min(1.0f, instProgress));
                }
            }

            float baseX = scaleSpec != null ? dynX : scaleEasing.interpolate(startScaleX, endScaleX, instProgress);
            float baseY = scaleSpec != null ? dynY : scaleEasing.interpolate(startScaleY, endScaleY, instProgress);
            float baseZ = scaleSpec != null ? dynZ : scaleEasing.interpolate(startScaleZ, endScaleZ, instProgress);
            float scX = baseX * instance.getScaleModifier() + (i * arrayStepScaleX);
            float scY = baseY * instance.getScaleModifier() + (i * arrayStepScaleY);
            float scZ = baseZ * instance.getScaleModifier() + (i * arrayStepScaleZ);
            float instAlpha = alphaSpec != null ? Math.max(0f, alphaSpec.eval1(instProgress))
                : alphaEasing.interpolate(startAlpha, endAlpha, instProgress);

            GL11.glPushMatrix();
            try {
                GL11.glTranslated(offX + (i * arrayStepPosX), offY + (i * arrayStepPosY), offZ + (i * arrayStepPosZ));

            if (billboard) {
                Entity viewEntity = Minecraft.getMinecraft().renderViewEntity;
                if (viewEntity != null) {
                    GL11.glRotatef(-viewEntity.rotationYaw, 0.0f, 1.0f, 0.0f);
                    GL11.glRotatef(viewEntity.rotationPitch, 1.0f, 0.0f, 0.0f);
                }
                GL11.glRotatef(initialRoll + rotationSpeedRoll * timeTicks + (i * arrayStepRotRoll), 0.0f, 0.0f, 1.0f);
            } else {
                GL11.glRotatef(initialYaw + rotationSpeedYaw * timeTicks + (i * arrayStepRotYaw), 0.0f, 1.0f, 0.0f);
                GL11.glRotatef(initialPitch + rotationSpeedPitch * timeTicks + (i * arrayStepRotPitch), 1.0f, 0.0f, 0.0f);
                GL11.glRotatef(initialRoll + rotationSpeedRoll * timeTicks + (i * arrayStepRotRoll), 0.0f, 0.0f, 1.0f);
            }

            if (pivotX != 0.0f || pivotY != 0.0f || pivotZ != 0.0f) {
                GL11.glTranslatef(pivotX, pivotY, pivotZ);
            }

            GL11.glScalef(Math.max(0.0001f, scX), Math.max(0.0001f, scY), Math.max(0.0001f, scZ));

            if (pivotX != 0.0f || pivotY != 0.0f || pivotZ != 0.0f) {
                GL11.glTranslatef(-pivotX, -pivotY, -pivotZ);
            }

            GL11.glColor4f(r, g, b, instAlpha);

            switch (meshType) {
                case CUBE:
                case BOX:
                    MeshCache.renderCube();
                    break;
                case CYLINDER:
                    MeshCache.renderCylinder();
                    break;
                case CONE:
                    MeshCache.renderCone();
                    break;
                case PLANE:
                    MeshCache.renderPlane();
                    break;
                case SPHERE:
                    MeshCache.renderSphere(sphereRadiusPixels(instance, partialTicks, renderProgress, offX, offY, offZ,
                        Math.max(scX, Math.max(scY, scZ))));
                    break;
                case AURA_CYLINDER:
                    MeshCache.renderAuraCylinder();
                    break;
                case AURA_CAPSULE:
                    MeshCache.renderAuraCapsule();
                    break;
                case STAR_FLAME:
                    MeshCache.renderStarFlame();
                    break;
                case LOW_POLY_ROCK:
                    MeshCache.renderLowPolyRock();
                    break;
                case RING:
                    MeshCache.renderRing();
                    break;
                case THIN_RING:
                    MeshCache.renderThinRing();
                    break;
                case DOME:
                    MeshCache.renderDome();
                    break;
                case DISC:
                    MeshCache.renderDisc();
                    break;
                case BEAM_TUBE:
                    MeshCache.renderBeamTube();
                    break;
                case QUAD:
                    MeshCache.renderQuad();
                    break;
                case BILLBOARD_QUAD:
                    MeshCache.renderBillboardQuad();
                    break;
                case ACCRETION_DISK:
                    MeshCache.renderAccretionDisk();
                    break;
            }

            } finally {
                GL11.glPopMatrix();
            }
        }

        } finally {
            if (shader != null) {
                // In a shared run the next component still needs the scene depth on unit 1
                if (!RenderState.isShared()) DepthCaptureHelper.unbind(1);
                unbindCustomTextures();
                ShaderProgram.releaseAfterComponent();
            }
            RenderState.end();
        }
    }

    /**
     * Upper bound of the on-screen radius of a sphere, in pixels, to choose its tessellation: the distance is measured
     * to the nearest point it can reach. Array replicas and spheres around the camera count as large.
     */
    private float sphereRadiusPixels(VFXInstance instance, float partialTicks, float progress, double offX, double offY,
                                     double offZ, float radius) {
        if (arrayCount > 1) return Float.MAX_VALUE;
        double nearest = VFXRenderContext.cameraDistance(instance.getRenderX(partialTicks) - VFXRenderContext.camX,
            instance.getRenderY(partialTicks) - VFXRenderContext.camY,
            instance.getRenderZ(partialTicks) - VFXRenderContext.camZ);
        nearest -= Math.sqrt(offX * offX + offY * offY + offZ * offZ) + radius;
        nearest -= (Math.abs(pivotX) + Math.abs(pivotY) + Math.abs(pivotZ)) * (1 + radius);
        if (towardCamera != null) nearest -= Math.abs(towardCamera.eval1(progress) * instance.getScaleModifier());
        return VFXRenderContext.pixels(radius, nearest);
    }

    // ------------------------------------------------------------------
    // Custom material: arbitrary uniforms and textures from JSON
    // ------------------------------------------------------------------

    private static final int FIRST_CUSTOM_TEXTURE_UNIT = org.darkoro.zerosmod.vfx.client.vfx.VFXMaterial.FIRST_CUSTOM_UNIT;

    private ValueSpec alphaSpec;
    private ValueSpec colorSpec;

    /** Alpha computed from keyframes/expression (takes precedence over setAlpha). */
    public MeshComponent setAlphaSpec(ValueSpec spec) {
        this.alphaSpec = spec;
        return this;
    }

    /** RGB colour computed from keyframes/expression (takes precedence over setColor). */
    public MeshComponent setColorSpec(ValueSpec spec) {
        this.colorSpec = spec;
        return this;
    }

    private final java.util.Map<String, ValueSpec> customUniforms = new java.util.LinkedHashMap<>();
    private final java.util.Map<String, ResourceLocation> customTextures = new java.util.LinkedHashMap<>();

    private void applyCustomUniforms(ShaderProgram shader, float progress) {
        for (java.util.Map.Entry<String, ValueSpec> e : customUniforms.entrySet()) {
            float[] v = e.getValue().eval(progress);
            switch (v.length) {
                case 1: shader.setFloat(e.getKey(), v[0]); break;
                case 2: shader.setVec2(e.getKey(), v[0], v[1]); break;
                case 3: shader.setVec3(e.getKey(), v[0], v[1], v[2]); break;
                default: shader.setVec4(e.getKey(), v[0], v[1], v[2], v.length > 3 ? v[3] : 1.0f); break;
            }
        }
        int unit = FIRST_CUSTOM_TEXTURE_UNIT;
        for (java.util.Map.Entry<String, ResourceLocation> e : customTextures.entrySet()) {
            GL13.glActiveTexture(GL13.GL_TEXTURE0 + unit);
            Minecraft.getMinecraft().getTextureManager().bindTexture(e.getValue());
            shader.setInt(e.getKey(), unit);
            unit++;
        }
        if (!customTextures.isEmpty()) {
            GL13.glActiveTexture(GL13.GL_TEXTURE0);
        }
    }

    private void unbindCustomTextures() {
        int unit = FIRST_CUSTOM_TEXTURE_UNIT;
        for (int i = 0; i < customTextures.size(); i++, unit++) {
            GL13.glActiveTexture(GL13.GL_TEXTURE0 + unit);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
        }
        if (!customTextures.isEmpty()) {
            GL13.glActiveTexture(GL13.GL_TEXTURE0);
        }
    }

    /** Adds an animatable uniform (1-4 components) passed to the shader every frame. */
    public MeshComponent setCustomUniform(String name, ValueSpec value) {
        this.customUniforms.put(name, value);
        return this;
    }

    /** Adds an extra texture, exposed to the shader as a sampler2D with the given name. */
    public MeshComponent setCustomTexture(String samplerName, ResourceLocation location) {
        this.customTextures.put(samplerName, location);
        return this;
    }

    public MeshComponent setBillboard(boolean billboard) {
        this.billboard = billboard;
        return this;
    }

    public MeshComponent setShader(String shaderName) {
        this.shaderName = shaderName;
        return this;
    }

    public MeshComponent setTexture(ResourceLocation texture) {
        this.texture = texture;
        return this;
    }

    public MeshComponent setScale(Easing easing, float start, float end) {
        this.scaleEasing = easing;
        this.startScaleX = start; this.startScaleY = start; this.startScaleZ = start;
        this.endScaleX = end; this.endScaleY = end; this.endScaleZ = end;
        return this;
    }

    public MeshComponent setScale3D(Easing easing, float sx1, float sy1, float sz1, float sx2, float sy2, float sz2) {
        this.scaleEasing = easing;
        this.startScaleX = sx1; this.startScaleY = sy1; this.startScaleZ = sz1;
        this.endScaleX = sx2; this.endScaleY = sy2; this.endScaleZ = sz2;
        return this;
    }

    public MeshComponent setPivot(float x, float y, float z) {
        this.pivotX = x;
        this.pivotY = y;
        this.pivotZ = z;
        return this;
    }

    public MeshComponent setArrayModifier(int count, float stepX, float stepY, float stepZ,
                                          float stepPitch, float stepYaw, float stepRoll,
                                          float stepScaleX, float stepScaleY, float stepScaleZ,
                                          float phaseDelay) {
        this.arrayCount = Math.max(1, count);
        this.arrayStepPosX = stepX; this.arrayStepPosY = stepY; this.arrayStepPosZ = stepZ;
        this.arrayStepRotPitch = stepPitch; this.arrayStepRotYaw = stepYaw; this.arrayStepRotRoll = stepRoll;
        this.arrayStepScaleX = stepScaleX; this.arrayStepScaleY = stepScaleY; this.arrayStepScaleZ = stepScaleZ;
        this.arrayPhaseDelay = phaseDelay;
        return this;
    }

    public MeshComponent setUniversalShaderProps(float[] hotCore, float[] rim, float rimPower,
                                                 float noiseSpeed, float noiseScale, float bloomMult) {
        this.hotCoreColor = hotCore;
        this.rimColor = rim;
        this.rimPower = rimPower;
        this.noiseSpeed = noiseSpeed;
        this.noiseScale = noiseScale;
        this.bloomMultiplier = bloomMult;
        return this;
    }

    public MeshComponent setUniversalShaderProps(float[] hotCore, float[] rim, float rimPower,
                                                 float noiseSpeed, float noiseScale, float bloomMult,
                                                 boolean invertedCore, float filamentStrength) {
        this.hotCoreColor = hotCore;
        this.rimColor = rim;
        this.rimPower = rimPower;
        this.noiseSpeed = noiseSpeed;
        this.noiseScale = noiseScale;
        this.bloomMultiplier = bloomMult;
        this.invertedCore = invertedCore;
        this.filamentStrength = filamentStrength;
        return this;
    }

    public MeshComponent setInvertedCore(boolean invertedCore) {
        this.invertedCore = invertedCore;
        return this;
    }

    public boolean isInvertedCore() {
        return invertedCore;
    }

    public MeshComponent setFilamentStrength(float filamentStrength) {
        this.filamentStrength = filamentStrength;
        return this;
    }

    public float getFilamentStrength() {
        return filamentStrength;
    }

    public MeshComponent setDistortionStrength(float distortionStrength) {
        this.distortionStrength = distortionStrength;
        return this;
    }

    public float getDistortionStrength() {
        return distortionStrength;
    }

    public MeshComponent setCelBands(float celBands) {
        this.celBands = celBands;
        return this;
    }

    public float getCelBands() {
        return celBands;
    }

    public MeshComponent setAlpha(Easing easing, float start, float end) {
        this.alphaEasing = easing;
        this.startAlpha = start;
        this.endAlpha = end;
        return this;
    }

    public MeshComponent setColor(float r, float g, float b) {
        return setColor(Easing.LINEAR, r, g, b, r, g, b);
    }

    public MeshComponent setColor(Easing easing, float r1, float g1, float b1, float r2, float g2, float b2) {
        this.colorEasing = easing;
        this.startColor = new float[]{r1, g1, b1};
        this.endColor = new float[]{r2, g2, b2};
        return this;
    }

    public MeshComponent setRotationSpeed(float yaw, float pitch, float roll) {
        this.rotationSpeedYaw = yaw;
        this.rotationSpeedPitch = pitch;
        this.rotationSpeedRoll = roll;
        return this;
    }

    public MeshComponent setInitialRotation(float yaw, float pitch, float roll) {
        this.initialYaw = yaw;
        this.initialPitch = pitch;
        this.initialRoll = roll;
        return this;
    }

    public MeshComponent setOffset(double x, double y, double z) {
        this.offsetX = x;
        this.offsetY = y;
        this.offsetZ = z;
        return this;
    }

    public MeshComponent setBlendMode(RenderState.BlendMode mode) {
        this.blendMode = mode;
        return this;
    }

    public MeshComponent setCullFace(boolean cullFace) {
        this.cullFace = cullFace;
        return this;
    }

    public MeshComponent setDepthMask(boolean depthMask) {
        this.depthMask = depthMask;
        return this;
    }

    public int getArrayCount() { return arrayCount; }
    public float getStartScaleX() { return startScaleX; }
    public float getStartScaleY() { return startScaleY; }
    public float getStartScaleZ() { return startScaleZ; }
    public float getEndScaleX() { return endScaleX; }
    public float getEndScaleY() { return endScaleY; }
    public float getEndScaleZ() { return endScaleZ; }

    public MeshType getMeshType() { return meshType; }
    public String getShader() { return shaderName; }
    public String getShaderName() { return shaderName; }
    public double getOffsetX() { return offsetX; }
    public double getOffsetY() { return offsetY; }
    public double getOffsetZ() { return offsetZ; }

    public float getSteppedFps() { return steppedFps; }
    public MeshComponent setSteppedFps(float steppedFps) {
        this.steppedFps = steppedFps;
        return this;
    }

    public float getBloomMultiplier() { return bloomMultiplier; }
    public MeshComponent setBloomMultiplier(float bloomMultiplier) {
        this.bloomMultiplier = bloomMultiplier;
        return this;
    }

    public float getErode() { return erode; }
    public MeshComponent setErode(float erode) {
        this.erode = erode;
        return this;
    }

    public float getBillow() { return billow; }
    public MeshComponent setBillow(float billow) {
        this.billow = billow;
        return this;
    }

    public float getContact() { return contact; }
    public MeshComponent setContact(float contact) {
        this.contact = contact;
        return this;
    }

    public MeshComponent setBlastDomeProps(float erode, float billow, float contact) {
        this.erode = erode;
        this.billow = billow;
        this.contact = contact;
        return this;
    }

    /** Explicit glow weight (material.glow); NaN = automatic from the blend. */
    private float glowOverride = Float.NaN;
    /** Fade distance against surfaces (material.softFade); negative = shader default. */
    private float softFade = -1f;

    public MeshComponent setGlowOverride(float glow) {
        this.glowOverride = glow;
        return this;
    }

    public MeshComponent setSoftFade(float softFade) {
        this.softFade = softFade;
        return this;
    }

    /** Distortion strength (material.distortion): the mesh becomes an invisible lens of air. */
    private float meshDistortion = 0f;

    public MeshComponent setMeshDistortion(float strength) {
        this.meshDistortion = Math.max(0f, strength);
        return this;
    }

    public float getMeshDistortion() {
        return meshDistortion;
    }

    // ------------------------------------------------------------------
    // Data-driven geometry, tint, camera push and glow-only output
    // ------------------------------------------------------------------

    private static final float[] SCRATCH3 = new float[3];
    private static final float[] SCRATCH4 = new float[4];

    private ValueSpec scaleSpec;
    private ValueSpec offsetSpec;
    private ValueSpec towardCamera;
    private org.darkoro.zerosmod.vfx.client.vfx.VFXTint tint = org.darkoro.zerosmod.vfx.client.vfx.VFXTint.OFF;
    private boolean glowOnly = false;

    /** Scale evaluated every frame (1 component = uniform, 3 = x/y/z), multiplied by the instance scale. */
    public MeshComponent setScaleSpec(ValueSpec spec) {
        this.scaleSpec = spec;
        return this;
    }

    public ValueSpec getScaleSpec() {
        return scaleSpec;
    }

    /** Offset evaluated every frame (3 components; 1 component = x only). */
    public MeshComponent setOffsetSpec(ValueSpec spec) {
        this.offsetSpec = spec;
        return this;
    }

    /**
     * Moves the mesh this many blocks (times the instance scale) towards the camera before drawing, so a core
     * placed inside depth-writing geometry of another renderer stays visible.
     */
    public MeshComponent setTowardCamera(ValueSpec spec) {
        this.towardCamera = spec;
        return this;
    }

    public ValueSpec getTowardCamera() {
        return towardCamera;
    }

    public MeshComponent setTint(org.darkoro.zerosmod.vfx.client.vfx.VFXTint tint) {
        this.tint = tint == null ? org.darkoro.zerosmod.vfx.client.vfx.VFXTint.OFF : tint;
        return this;
    }

    public org.darkoro.zerosmod.vfx.client.vfx.VFXTint getTint() {
        return tint;
    }

    public MeshComponent setGlowOnly(boolean glowOnly) {
        this.glowOnly = glowOnly;
        return this;
    }

    @Override
    public boolean isGlowOnly() {
        return glowOnly && meshDistortion <= 0f;
    }

    /** Translates the current (instance-local) matrix by {@code blocks} along the instance-to-camera direction. */
    private static void applyTowardCamera(VFXInstance instance, float partialTicks, float blocks) {
        if (blocks == 0f) return;
        Entity view = Minecraft.getMinecraft().renderViewEntity;
        if (view == null) return;
        double camX = view.lastTickPosX + (view.posX - view.lastTickPosX) * partialTicks;
        double camY = view.lastTickPosY + (view.posY - view.lastTickPosY) * partialTicks + view.getEyeHeight();
        double camZ = view.lastTickPosZ + (view.posZ - view.lastTickPosZ) * partialTicks;
        double vx = camX - instance.getRenderX(partialTicks);
        double vy = camY - instance.getRenderY(partialTicks);
        double vz = camZ - instance.getRenderZ(partialTicks);
        double len = Math.sqrt(vx * vx + vy * vy + vz * vz);
        if (len < 1.0e-4) return;
        // Never push past (or onto) the camera
        double d = Math.min(blocks, len * 0.8) / len;
        float[] local = toLocal((float) (vx * d), (float) (vy * d), (float) (vz * d),
            instance.getInterpolatedYaw(partialTicks), instance.getInterpolatedPitch(partialTicks),
            instance.getInterpolatedRoll(partialTicks));
        GL11.glTranslatef(local[0], local[1], local[2]);
    }

    /**
     * World-axis vector into the instance frame (inverse of yaw about Y, then pitch about X, then roll about Z).
     * Public for tests.
     */
    public static float[] toLocal(float x, float y, float z, float yawDeg, float pitchDeg, float rollDeg) {
        if (yawDeg != 0f) {
            double a = Math.toRadians(-yawDeg);
            float c = (float) Math.cos(a), s = (float) Math.sin(a);
            float nx = x * c + z * s, nz = -x * s + z * c;
            x = nx;
            z = nz;
        }
        if (pitchDeg != 0f) {
            double a = Math.toRadians(-pitchDeg);
            float c = (float) Math.cos(a), s = (float) Math.sin(a);
            float ny = y * c - z * s, nz = y * s + z * c;
            y = ny;
            z = nz;
        }
        if (rollDeg != 0f) {
            double a = Math.toRadians(-rollDeg);
            float c = (float) Math.cos(a), s = (float) Math.sin(a);
            float nx = x * c - y * s, ny = x * s + y * c;
            x = nx;
            y = ny;
        }
        return new float[]{x, y, z};
    }

    @Override
    public float getGlowWeight() {
        if (meshDistortion > 0f) return 0f;
        if (!Float.isNaN(glowOverride)) return glowOverride;
        return isEmissive() ? 1.0f : 0.0f;
    }

    @Override
    public boolean isEmissive() {
        if (!Float.isNaN(glowOverride)) return glowOverride > 0f;
        return blendMode == RenderState.BlendMode.ADDITIVE ||
               blendMode == RenderState.BlendMode.SCREEN ||
               blendMode == RenderState.BlendMode.PREMULTIPLIED_ALPHA ||
               bloomMultiplier > 0.05f;
    }

    @Override
    public RenderLayer getRenderLayer() {
        if (meshDistortion > 0f) return RenderLayer.DISTORTION;
        return depthMask && !blendMode.isAdditive() ? RenderLayer.OPAQUE : RenderLayer.TRANSLUCENT;
    }
}
