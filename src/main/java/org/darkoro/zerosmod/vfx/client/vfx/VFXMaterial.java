package org.darkoro.zerosmod.vfx.client.vfx;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.darkoro.zerosmod.vfx.client.render.RenderState;
import org.darkoro.zerosmod.vfx.client.render.ShaderProgram;
import org.darkoro.zerosmod.vfx.client.render.pipeline.VFXRenderContext;
import org.darkoro.zerosmod.vfx.client.VFXSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * How something looks, separate from what is drawn: shader, blend, glow, depth, fading against
 * surfaces and animatable parameters. The same JSON block applies to meshes, emitters and trails:
 *
 * <pre>
 * "material": {
 *   "shader": "particle",            // or "namespace:name" from a resource pack
 *   "blend": "ADDITIVE",             // NORMAL, ADDITIVE, PREMULTIPLIED, SCREEN, MULTIPLY
 *   "glow": 1.5,                     // how much ends up in the bloom (0 = none)
 *   "softFade": 0.4,                 // blocks over which it fades against surfaces
 *   "depthWrite": false, "depthTest": true, "cull": false,
 *   "texture": "mymod:textures/fx/smoke.png",
 *   "params": { "rimPower": 3, "hotCoreColor": [1, 0.9, 0.6] },     // -&gt; uniform u_rimPower, u_hotCoreColor
 *   "uniforms": { "u_pulse": "0.5 + 0.5 * sin(t * 20)" },          // exact names
 *   "textures": { "u_mask": "mymod:textures/fx/mask.png" }
 * }
 * </pre>
 * Every parameter is a {@link ValueSpec}: constant, start/end, keyframes or an expression over progress.
 */
public final class VFXMaterial {

    /** Texture units reserved by the engine: 0 main, 1 scene depth, 2 3D noise. */
    public static final int FIRST_CUSTOM_UNIT = 3;

    private String shader;
    private RenderState.BlendMode blend = RenderState.BlendMode.ADDITIVE;
    /** Glow weight; NaN = automatic (1 for additive blends, 0 otherwise). */
    private float glow = Float.NaN;
    private float softFade = 0f;
    /** Air distortion strength (background offset); 0 = normal material. */
    private float distortion = 0f;
    private boolean depthWrite = false;
    private boolean depthTest = true;
    private boolean cull = false;
    private ResourceLocation texture;
    private final Map<String, ValueSpec> uniforms = new LinkedHashMap<>();
    private final Map<String, ResourceLocation> textures = new LinkedHashMap<>();

    public VFXMaterial() {}

    public VFXMaterial(String shader, RenderState.BlendMode blend) {
        this.shader = shader;
        this.blend = blend;
    }

    /** Reads the "material" block, overriding only the fields present. */
    public VFXMaterial read(JsonObject m) {
        if (m == null) return this;
        if (JsonFields.has(m, "shader")) shader = m.get("shader").getAsString();
        if (JsonFields.has(m, "blend")) blend = RenderState.BlendMode.parse(m.get("blend").getAsString(), blend);
        if (JsonFields.has(m, "blendMode")) blend = RenderState.BlendMode.parse(m.get("blendMode").getAsString(), blend);
        if (JsonFields.has(m, "glow")) glow = Math.max(0f, JsonFields.f(m, "glow", 1f));
        if (JsonFields.has(m, "emissive")) glow = Math.max(0f, JsonFields.f(m, "emissive", 1f));
        softFade = Math.max(0f, JsonFields.f(m, "softFade", softFade));
        distortion = Math.max(0f, JsonFields.f(m, "distortion", distortion));
        depthWrite = JsonFields.b(m, "depthWrite", depthWrite);
        depthTest = JsonFields.b(m, "depthTest", depthTest);
        cull = JsonFields.b(m, "cull", cull);
        glowOnly = JsonFields.b(m, "glowOnly", glowOnly);
        if (JsonFields.has(m, "texture")) texture = new ResourceLocation(m.get("texture").getAsString());

        JsonObject params = JsonFields.obj(m, "params");
        if (params != null) {
            for (Map.Entry<String, JsonElement> e : params.entrySet()) {
                String name = e.getKey().startsWith("u_") ? e.getKey() : "u_" + e.getKey();
                putUniform(name, e.getValue());
            }
        }
        JsonObject raw = JsonFields.obj(m, "uniforms");
        if (raw != null) {
            for (Map.Entry<String, JsonElement> e : raw.entrySet()) putUniform(e.getKey(), e.getValue());
        }
        JsonObject tex = JsonFields.obj(m, "textures");
        if (tex != null) {
            for (Map.Entry<String, JsonElement> e : tex.entrySet()) {
                try {
                    textures.put(e.getKey(), new ResourceLocation(e.getValue().getAsString()));
                } catch (Exception ex) {
                    VFXDiagnostics.warn("material.textures." + e.getKey(), "texture ignored: " + ex.getMessage());
                }
            }
        }
        return this;
    }

    private void putUniform(String name, JsonElement value) {
        try {
            uniforms.put(name, ValueSpec.parse(value));
        } catch (Exception ex) {
            VFXDiagnostics.warn("material." + name, "parameter ignored: " + ex.getMessage());
        }
    }

    // ------------------------------------------------------------------
    // Use while drawing
    // ------------------------------------------------------------------

    /**
     * Sets up the GL state and the shader. Must always be closed by {@link #end(ShaderProgram)}.
     * @param defaultShader shader when the material names none (may be null: fixed function)
     * @return the active shader, or null
     */
    public ShaderProgram begin(String defaultShader, float progress, float timeSeconds) {
        // Distortions add up their offsets: always additive, never write depth
        RenderState.begin(distortion > 0f ? RenderState.BlendMode.ADDITIVE : blend, depthWrite && distortion <= 0f, cull);
        if (!depthTest) GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDisable(GL11.GL_ALPHA_TEST);

        if (texture != null) {
            Minecraft.getMinecraft().getTextureManager().bindTexture(texture);
        }

        String name = shader != null ? shader : defaultShader;
        ShaderProgram program = name != null ? VFXManager.getInstance().getShader(name) : null;
        if (program == null) {
            ShaderProgram.release(); // fixed function: a shared run may still have the previous program bound
            return null;
        }

        program.use();
        program.setFloat("u_time", timeSeconds);
        program.setFloat("u_progress", progress);
        program.setInt("u_texture", 0);
        program.setInt("u_hasTexture", texture != null ? 1 : 0);
        program.setInt("u_depthTexture", 1);
        program.setInt("u_noise3D", 2);
        program.setVec2("u_screenResolution", VFXRenderContext.screenWidth, VFXRenderContext.screenHeight);
        program.setVec2("u_projParams", VFXRenderContext.projA, VFXRenderContext.projB);
        program.setFloat("u_softDistance", VFXSettings.softParticles ? softFade : 0f);
        program.setFloat("u_distortion", distortion);

        for (Map.Entry<String, ValueSpec> e : uniforms.entrySet()) {
            float[] v = e.getValue().eval(progress);
            switch (v.length) {
                case 1: program.setFloat(e.getKey(), v[0]); break;
                case 2: program.setVec2(e.getKey(), v[0], v[1]); break;
                case 3: program.setVec3(e.getKey(), v[0], v[1], v[2]); break;
                default: program.setVec4(e.getKey(), v[0], v[1], v[2], v[3]); break;
            }
        }
        int unit = FIRST_CUSTOM_UNIT;
        for (Map.Entry<String, ResourceLocation> e : textures.entrySet()) {
            GL13.glActiveTexture(GL13.GL_TEXTURE0 + unit);
            Minecraft.getMinecraft().getTextureManager().bindTexture(e.getValue());
            program.setInt(e.getKey(), unit);
            unit++;
        }
        if (!textures.isEmpty()) GL13.glActiveTexture(GL13.GL_TEXTURE0);
        return program;
    }

    public void end(ShaderProgram program) {
        if (!textures.isEmpty()) {
            for (int i = 0; i < textures.size(); i++) {
                GL13.glActiveTexture(GL13.GL_TEXTURE0 + FIRST_CUSTOM_UNIT + i);
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
            }
            GL13.glActiveTexture(GL13.GL_TEXTURE0);
        }
        if (program != null) ShaderProgram.releaseAfterComponent();
        RenderState.end();
    }

    // ------------------------------------------------------------------

    public float glowWeight() {
        if (distortion > 0f) return 0f;
        if (!Float.isNaN(glow)) return glow;
        return blend.isAdditive() || blend == RenderState.BlendMode.PREMULTIPLIED_ALPHA ? 1f : 0f;
    }

    public boolean hasExplicitGlow() {
        return !Float.isNaN(glow);
    }

    public RenderState.BlendMode getBlend() {
        return blend;
    }

    public VFXMaterial setBlend(RenderState.BlendMode blend) {
        this.blend = blend;
        return this;
    }

    public VFXMaterial setGlow(float glow) {
        this.glow = glow;
        return this;
    }

    public VFXMaterial setSoftFade(float softFade) {
        this.softFade = softFade;
        return this;
    }

    public VFXMaterial setDepthWrite(boolean depthWrite) {
        this.depthWrite = depthWrite;
        return this;
    }

    public VFXMaterial setShader(String shader) {
        this.shader = shader;
        return this;
    }

    public String getShader() {
        return shader;
    }

    public float getSoftFade() {
        return softFade;
    }

    public boolean isDepthWrite() {
        return depthWrite;
    }

    public boolean isCull() {
        return cull;
    }

    public ResourceLocation getTexture() {
        return texture;
    }

    public Map<String, ValueSpec> getUniforms() {
        return Collections.unmodifiableMap(uniforms);
    }

    public Map<String, ResourceLocation> getTextures() {
        return Collections.unmodifiableMap(textures);
    }

    public VFXComponent.RenderLayer layer() {
        if (distortion > 0f) return VFXComponent.RenderLayer.DISTORTION;
        return depthWrite && !blend.isAdditive() ? VFXComponent.RenderLayer.OPAQUE : VFXComponent.RenderLayer.TRANSLUCENT;
    }

    public float getDistortion() {
        return distortion;
    }

    public VFXMaterial setDistortion(float distortion) {
        this.distortion = distortion;
        return this;
    }

    public boolean isDistortion() {
        return distortion > 0f;
    }

    /** Writes only the glow target (soft halo without changing the colour image); skipped without HDR targets. */
    private boolean glowOnly = false;

    public boolean isGlowOnly() {
        return glowOnly && distortion <= 0f;
    }

    public VFXMaterial setGlowOnly(boolean glowOnly) {
        this.glowOnly = glowOnly;
        return this;
    }
}
