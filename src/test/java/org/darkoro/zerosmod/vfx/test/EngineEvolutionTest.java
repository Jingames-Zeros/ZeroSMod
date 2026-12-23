package org.darkoro.zerosmod.vfx.test;

import org.darkoro.zerosmod.vfx.client.render.BloomRenderer;
import org.darkoro.zerosmod.vfx.client.render.RenderState;
import org.darkoro.zerosmod.vfx.client.render.ShaderProgram;
import org.darkoro.zerosmod.vfx.client.render.pipeline.VFXPostStack;
import org.darkoro.zerosmod.vfx.client.vfx.VFXBlueprint;
import org.darkoro.zerosmod.vfx.client.vfx.VFXClientBlueprintCompiler;
import org.darkoro.zerosmod.vfx.client.vfx.VFXComponent;
import org.darkoro.zerosmod.vfx.client.vfx.VFXInstance;

import java.util.ArrayList;
import java.util.List;

/**
 * Tests for the engine evolution (HDR pipeline, materials, modular particles, post volumes).
 * Run after {@link VFXSchematicTest}; no OpenGL context required.
 */
public final class EngineEvolutionTest {

    private static final List<String> passed = new ArrayList<>();

    public static int runAll() {
        passed.clear();
        run("glowInjectionRewritesFragColor", EngineEvolutionTest::glowInjectionRewritesFragColor);
        run("glowInjectionUsesNamedGlow", EngineEvolutionTest::glowInjectionUsesNamedGlow);
        run("glowInjectionLeavesMrtShadersAlone", EngineEvolutionTest::glowInjectionLeavesMrtShadersAlone);
        run("bloomLevelWeightsConserveEnergy", EngineEvolutionTest::bloomLevelWeightsConserveEnergy);
        run("blendModesTrackCoverage", EngineEvolutionTest::blendModesTrackCoverage);
        run("statefulComponentsArePrivatePerInstance", EngineEvolutionTest::statefulComponentsArePrivatePerInstance);
        run("postStackCombinesAndConsumes", EngineEvolutionTest::postStackCombinesAndConsumes);
        run("emitterParsesFullDefinition", EngineEvolutionTest::emitterParsesFullDefinition);
        run("emitterRateAndBursts", EngineEvolutionTest::emitterRateAndBursts);
        run("emitterGravityAndLifetime", EngineEvolutionTest::emitterGravityAndLifetime);
        run("emitterDeathAndCollisionEventsSpawnChildren", EngineEvolutionTest::emitterDeathAndCollisionEventsSpawnChildren);
        run("emitterTrailRecordsHistory", EngineEvolutionTest::emitterTrailRecordsHistory);
        run("emitterKillVolumeAndAttract", EngineEvolutionTest::emitterKillVolumeAndAttract);
        run("emitterUnknownModuleIsReportedNotFatal", EngineEvolutionTest::emitterUnknownModuleIsReportedNotFatal);
        run("emitterComponentLingersUntilParticlesDie", EngineEvolutionTest::emitterComponentLingersUntilParticlesDie);
        run("curlNoiseIsDivergenceFree", EngineEvolutionTest::curlNoiseIsDivergenceFree);
        run("showcaseEffectsCompile", EngineEvolutionTest::showcaseEffectsCompile);
        run("postTrailSocketAndBeatsParse", EngineEvolutionTest::postTrailSocketAndBeatsParse);
        run("materialDistortionRoutesToDistortionLayer", EngineEvolutionTest::materialDistortionRoutesToDistortionLayer);
        run("qualityGateSkipsComponents", EngineEvolutionTest::qualityGateSkipsComponents);
        run("blueprintSpinRotatesInstance", EngineEvolutionTest::blueprintSpinRotatesInstance);
        return passed.size();
    }

    static void postTrailSocketAndBeatsParse() {
        org.darkoro.zerosmod.vfx.client.vfx.VFXDiagnostics.clear();
        VFXBlueprint bp = VFXClientBlueprintCompiler.compile("{\"id\":\"t_misc\",\"socket\":\"right_hand\",\"followRotation\":true,"
            + "\"components\":["
            + "{\"type\":\"post\",\"exposure\":{\"keys\":[[0,2],[1,0]]},\"tint\":[1,0.9,0.8],\"radius\":10},"
            + "{\"type\":\"trail\",\"length\":10,\"width\":0.4,\"colorOverLength\":{\"gradient\":[[0,1,1,1],[1,1,0,0]]}},"
            + "{\"type\":\"impact_frame\",\"beats\":[[\"HATCHED_STAR\",2],[\"FLASH_WHITE\",1],[\"NOPE\",1]],\"maxDistance\":40}]}");
        check(bp.getComponents().size() == 3, "three components: " + org.darkoro.zerosmod.vfx.client.vfx.VFXDiagnostics.getIssues());
        check(bp.getSocket() == org.darkoro.zerosmod.vfx.client.vfx.VFXSocket.RIGHT_HAND, "socket");
        check("look".equals(bp.getFollowRotation()), "followRotation true = look");
        check(bp.getComponents().get(0) instanceof org.darkoro.zerosmod.vfx.client.vfx.component.PostVolumeComponent, "post");
        check(bp.getComponents().get(1) instanceof org.darkoro.zerosmod.vfx.client.vfx.component.TrailComponent, "trail");
        org.darkoro.zerosmod.vfx.client.vfx.component.ImpactFrameTriggerComponent imp =
            (org.darkoro.zerosmod.vfx.client.vfx.component.ImpactFrameTriggerComponent) bp.getComponents().get(2);
        check(imp.getBeats() != null && imp.getBeats().size() == 2, "valid beats read, the unknown one dropped");
        check(org.darkoro.zerosmod.vfx.client.vfx.VFXDiagnostics.getIssues().toString().contains("NOPE"), "unknown beat reported");
        check(org.darkoro.zerosmod.vfx.client.vfx.VFXSocket.parse("bogus") == null, "unknown socket -> null");
    }

    static void materialDistortionRoutesToDistortionLayer() {
        VFXBlueprint bp = VFXClientBlueprintCompiler.compile("{\"id\":\"t_dist\",\"components\":["
            + "{\"type\":\"mesh\",\"material\":{\"distortion\":0.04}},"
            + "{\"type\":\"emitter\",\"material\":{\"distortion\":0.03}},"
            + "{\"type\":\"mesh\",\"material\":{\"blend\":\"normal\",\"depthWrite\":true,\"glow\":0}},"
            + "{\"type\":\"heat_distortion\",\"strength\":0.1},"
            + "{\"type\":\"heat_distortion\",\"strength\":0.1,\"tintAlpha\":0.3}]}");
        List<VFXComponent> c = bp.getComponents();
        check(c.get(0).getRenderLayer() == VFXComponent.RenderLayer.DISTORTION && c.get(0).getGlowWeight() == 0f, "distortion mesh");
        check(c.get(1).getRenderLayer() == VFXComponent.RenderLayer.DISTORTION && c.get(1).getGlowWeight() == 0f, "distortion particles");
        check(c.get(2).getRenderLayer() == VFXComponent.RenderLayer.OPAQUE && c.get(2).getGlowWeight() == 0f, "opaque mesh without glow");
        check(c.get(3).getRenderLayer() == VFXComponent.RenderLayer.DISTORTION, "untinted heat: single pass");
        check(c.get(4).getRenderLayer() == VFXComponent.RenderLayer.SCENE_EFFECT, "tinted heat: legacy refraction");
    }

    static void qualityGateSkipsComponents() {
        org.darkoro.zerosmod.vfx.client.VFXSettings.Quality saved = org.darkoro.zerosmod.vfx.client.VFXSettings.quality;
        try {
            org.darkoro.zerosmod.vfx.client.VFXSettings.quality = org.darkoro.zerosmod.vfx.client.VFXSettings.Quality.LOW;
            VFXBlueprint bp = VFXClientBlueprintCompiler.compile("{\"id\":\"t_q\",\"components\":["
                + "{\"type\":\"mesh\"},{\"type\":\"mesh\",\"minQuality\":\"HIGH\"},{\"type\":\"mesh\",\"enabled\":false}]}");
            check(bp.getComponents().size() == 1, "at LOW only the essential components remain");
            org.darkoro.zerosmod.vfx.client.VFXSettings.quality = org.darkoro.zerosmod.vfx.client.VFXSettings.Quality.ULTRA;
            bp = VFXClientBlueprintCompiler.compile("{\"id\":\"t_q\",\"components\":["
                + "{\"type\":\"mesh\"},{\"type\":\"mesh\",\"minQuality\":\"HIGH\"}]}");
            check(bp.getComponents().size() == 2, "everything at ULTRA");
        } finally {
            org.darkoro.zerosmod.vfx.client.VFXSettings.quality = saved;
        }
    }

    static void blueprintSpinRotatesInstance() {
        VFXBlueprint bp = VFXClientBlueprintCompiler.compile("{\"id\":\"t_spin\",\"duration\":100,\"spin\":[40,0,0],\"components\":[]}");
        VFXInstance inst = new VFXInstance(bp, null, 0, 0, 0);
        for (int i = 0; i < 10; i++) inst.tick();
        near(20.0, inst.getYaw(), 1e-3, "40 degrees/s for half a second");
    }

    // ------------------------------------------------------------------
    // Particles
    // ------------------------------------------------------------------

    private static com.google.gson.JsonObject json(String s) {
        return new com.google.gson.JsonParser().parse(s).getAsJsonObject();
    }

    private static org.darkoro.zerosmod.vfx.client.vfx.particle.EmitterRuntime runtime(String def) {
        org.darkoro.zerosmod.vfx.client.vfx.particle.EmitterDef d = org.darkoro.zerosmod.vfx.client.vfx.particle.EmitterDef.parse(json(def), "test");
        org.darkoro.zerosmod.vfx.client.vfx.particle.EmitterRuntime rt = new org.darkoro.zerosmod.vfx.client.vfx.particle.EmitterRuntime(d, 42L);
        rt.setTransform(100.0, 64.0, -50.0, 0f, 0f, 0f, 1f, 0, 0, 0);
        return rt;
    }

    static void emitterParsesFullDefinition() {
        org.darkoro.zerosmod.vfx.client.vfx.particle.EmitterDef d = org.darkoro.zerosmod.vfx.client.vfx.particle.EmitterDef.parse(json(
            "{\"capacity\":77,\"spawn\":{\"rate\":30,\"bursts\":[[0,5],[10,7]],\"duration\":40},"
                + "\"shape\":{\"type\":\"ring\",\"radius\":2,\"axis\":[0,0,1]},"
                + "\"velocity\":{\"mode\":\"cone\",\"speed\":[1,3]},\"life\":[0.5,1],\"size\":0.3,"
                + "\"color\":{\"random\":[[1,0,0],[0,0,1]]},\"intensity\":2,"
                + "\"modules\":[{\"type\":\"gravity\"},{\"type\":\"collide_ground\"},{\"type\":\"vortex\",\"enabled\":false}],"
                + "\"sizeOverLife\":{\"keys\":[[0,0],[1,1]]},\"colorOverLife\":{\"gradient\":[[0,1,1,1],[1,1,0,0]]},"
                + "\"render\":{\"mode\":\"trail\",\"trailLength\":6,\"flipbook\":{\"cols\":4,\"rows\":2,\"fps\":12}},"
                + "\"material\":{\"blend\":\"normal\",\"glow\":0.5,\"softFade\":0.2}}"), "t");
        check(d.capacity == 77, "capacity");
        check(d.bursts.length == 2 && d.bursts[1][1] == 7, "bursts");
        check(d.spawnTicks == 40, "spawn duration");
        check(d.shape == org.darkoro.zerosmod.vfx.client.vfx.particle.EmitterDef.ShapeType.RING, "shape");
        check(d.velocityMode == org.darkoro.zerosmod.vfx.client.vfx.particle.EmitterDef.VelocityMode.CONE, "velocity mode");
        check(d.colorB != null, "random colour");
        check(d.forces.size() == 1 && d.afterIntegrate.size() == 1, "modules: disabled one skipped, collision after integration");
        check(d.renderMode == org.darkoro.zerosmod.vfx.client.vfx.particle.EmitterDef.RenderMode.TRAIL && d.trailLength == 6, "trail");
        check(d.sprite == org.darkoro.zerosmod.vfx.client.vfx.particle.EmitterDef.Sprite.SPARK, "trails use the spark sprite by default");
        check(d.flipCols == 4 && d.flipRows == 2, "flipbook");
        near(0.5, d.material.glowWeight(), 1e-6, "explicit glow");
        check(d.material.getBlend() == RenderState.BlendMode.NORMAL, "blend");
        check(d.colorOverLife.getDimension() == 3, "rgb gradient");
    }

    static void emitterRateAndBursts() {
        org.darkoro.zerosmod.vfx.client.vfx.particle.EmitterRuntime rt = runtime(
            "{\"capacity\":1000,\"spawn\":{\"rate\":40,\"bursts\":[[0,10],[5,20]]},\"life\":100}");
        rt.tick(null, 0f, true); // tick 0: burst 10 + 40*0.05 = 2
        check(rt.pool.count == 12, "initial burst + rate (found " + rt.pool.count + ")");
        for (int i = 0; i < 5; i++) rt.tick(null, 0f, true); // ticks 1..5: +2 each, burst at 5
        check(rt.pool.count == 12 + 10 + 20, "burst at tick 5 (found " + rt.pool.count + ")");
        rt.tick(null, 0f, false);
        check(rt.pool.count == 42, "no new particles without spawning");
    }

    static void emitterGravityAndLifetime() {
        org.darkoro.zerosmod.vfx.client.vfx.particle.EmitterRuntime rt = runtime(
            "{\"spawn\":{\"bursts\":[[0,1]]},\"velocity\":{\"mode\":\"none\"},\"life\":1.0,"
                + "\"modules\":[{\"type\":\"gravity\",\"g\":10}]}");
        rt.tick(null, 0f, true);
        // after 1 step: v = -0.5, y = -0.025 (semi-implicit Euler)
        near(-0.5, rt.pool.vy[0], 1e-5, "velocity after one gravity step");
        near(-0.025, rt.pool.y[0], 1e-5, "position after one step");
        for (int i = 0; i < 19; i++) rt.tick(null, 0f, false);
        check(rt.pool.count == 0, "dies after 1 second (20 ticks)");
        check(!rt.isAlive(), "emitter exhausted");
    }

    static void emitterDeathAndCollisionEventsSpawnChildren() {
        org.darkoro.zerosmod.vfx.client.vfx.particle.EmitterRuntime rt = runtime(
            "{\"capacity\":10,\"spawn\":{\"bursts\":[[0,4]]},\"velocity\":{\"mode\":\"direction\",\"direction\":[0,-1,0],\"speed\":10},"
                + "\"life\":0.2,\"modules\":[{\"type\":\"collide_ground\",\"height\":-0.2,\"bounce\":0.5}],"
                + "\"events\":[{\"on\":\"collision\",\"count\":2,\"maxPerParticle\":1,\"emitter\":{\"capacity\":100,\"life\":5}},"
                + "{\"on\":\"death\",\"count\":3,\"emitter\":{\"capacity\":100,\"life\":5}}]}");
        rt.tick(null, 0f, true); // y = -0.5 -> hits the floor at -0.2
        check(rt.children.get(0).pool.count == 8, "2 children for each of the 4 collisions (found " + rt.children.get(0).pool.count + ")");
        near(-0.2, rt.pool.y[0], 1e-5, "put back on the floor");
        check(rt.pool.vy[0] > 0f, "bounces upwards");
        for (int i = 0; i < 4; i++) rt.tick(null, 0f, false);
        check(rt.pool.count == 0, "genitori morti");
        check(rt.children.get(1).pool.count == 12, "3 children for each death (found " + rt.children.get(1).pool.count + ")");
        check(rt.isAlive(), "the children keep the emitter alive");
    }

    static void emitterTrailRecordsHistory() {
        org.darkoro.zerosmod.vfx.client.vfx.particle.EmitterRuntime rt = runtime(
            "{\"spawn\":{\"bursts\":[[0,1]]},\"velocity\":{\"mode\":\"direction\",\"direction\":[1,0,0],\"speed\":20},"
                + "\"life\":10,\"render\":{\"mode\":\"trail\",\"trailLength\":4}}");
        for (int i = 0; i < 6; i++) rt.tick(null, 0f, true);
        check(rt.pool.trailCount[0] == 4, "the trail is capped at its length");
        float[] head = new float[3], older = new float[3];
        rt.pool.trailPoint(0, 0, head);
        rt.pool.trailPoint(0, 1, older);
        near(1.0, head[0] - older[0], 1e-4, "consecutive points are v*dt apart");
        near(rt.pool.x[0], head[0], 1e-5, "the most recent point is the current position");
    }

    static void emitterKillVolumeAndAttract() {
        org.darkoro.zerosmod.vfx.client.vfx.particle.EmitterRuntime rt = runtime(
            "{\"spawn\":{\"bursts\":[[0,50]]},\"shape\":{\"type\":\"sphere\",\"radius\":3,\"shell\":true},"
                + "\"velocity\":{\"mode\":\"none\"},\"life\":100,"
                + "\"modules\":[{\"type\":\"attract\",\"strength\":200,\"killRadius\":0.5}]}");
        check(rt.pool.count == 0, "nothing before the first tick");
        for (int i = 0; i < 40; i++) rt.tick(null, 0f, true);
        check(rt.pool.count < 50, "the attractor absorbs particles (alive: " + rt.pool.count + ")");

        org.darkoro.zerosmod.vfx.client.vfx.particle.EmitterRuntime box = runtime(
            "{\"spawn\":{\"bursts\":[[0,30]]},\"shape\":{\"type\":\"box\",\"size\":[2,2,2]},\"velocity\":{\"mode\":\"none\"},"
                + "\"life\":100,\"modules\":[{\"type\":\"kill_volume\",\"shape\":\"box\",\"size\":[4,4,4]}]}");
        box.tick(null, 0f, true);
        check(box.pool.count == 0, "all inside the kill volume");
    }

    static void emitterUnknownModuleIsReportedNotFatal() {
        org.darkoro.zerosmod.vfx.client.vfx.VFXDiagnostics.clear();
        org.darkoro.zerosmod.vfx.client.vfx.particle.EmitterDef d = org.darkoro.zerosmod.vfx.client.vfx.particle.EmitterDef.parse(json(
            "{\"modules\":[{\"type\":\"gravty\"},{\"type\":\"drag\",\"k\":\"tanto\"},{\"type\":\"drag\"}]}"), "fx");
        check(d.forces.size() == 1, "only the valid module remains");
        String issues = org.darkoro.zerosmod.vfx.client.vfx.VFXDiagnostics.getIssues().toString();
        check(issues.contains("did you mean 'gravity'"), "typo suggestion: " + issues);
        check(issues.contains("modules[1]"), "path of the broken module: " + issues);
    }

    static void emitterComponentLingersUntilParticlesDie() {
        String js = "{\"id\":\"t_linger\",\"duration\":4,\"components\":[{\"type\":\"emitter\",\"spawn\":{\"rate\":200},"
            + "\"life\":1.0,\"velocity\":{\"mode\":\"none\"}}]}";
        VFXBlueprint bp = VFXClientBlueprintCompiler.compile(js);
        VFXInstance inst = new VFXInstance(bp, null, 0, 0, 0);
        org.darkoro.zerosmod.vfx.client.vfx.component.EmitterComponent em =
            (org.darkoro.zerosmod.vfx.client.vfx.component.EmitterComponent) inst.getComponents().get(0);
        for (int i = 0; i < 4; i++) inst.tick();
        int alive = em.getParticleCount(inst);
        check(alive > 0, "particles spawned");
        inst.tick(); // end of the effect: starts lingering
        check(!inst.isDead() && inst.isLingering(), "the instance lingers while particles are alive");
        int after = em.getParticleCount(inst);
        check(after <= alive, "no new particles while lingering");
        for (int i = 0; i < 30 && !inst.isDead(); i++) inst.tick();
        check(inst.isDead(), "dies when the particles run out");
    }

    static void curlNoiseIsDivergenceFree() {
        float[] a = new float[3], b = new float[3];
        float e = 0.01f;
        for (int k = 0; k < 20; k++) {
            float x = k * 0.37f, y = k * 0.11f + 0.5f, z = -k * 0.23f;
            org.darkoro.zerosmod.vfx.client.vfx.particle.CurlNoise.curl(x + e, y, z, a);
            org.darkoro.zerosmod.vfx.client.vfx.particle.CurlNoise.curl(x - e, y, z, b);
            float dx = (a[0] - b[0]) / (2 * e);
            org.darkoro.zerosmod.vfx.client.vfx.particle.CurlNoise.curl(x, y + e, z, a);
            org.darkoro.zerosmod.vfx.client.vfx.particle.CurlNoise.curl(x, y - e, z, b);
            float dy = (a[1] - b[1]) / (2 * e);
            org.darkoro.zerosmod.vfx.client.vfx.particle.CurlNoise.curl(x, y, z + e, a);
            org.darkoro.zerosmod.vfx.client.vfx.particle.CurlNoise.curl(x, y, z - e, b);
            float dz = (a[2] - b[2]) / (2 * e);
            float scale = Math.abs(dx) + Math.abs(dy) + Math.abs(dz);
            near(0.0, dx + dy + dz, 0.05 * scale + 0.02, "divergence of the curl field");
        }
    }

    static void showcaseEffectsCompile() throws Exception {
        java.io.File dir = new java.io.File("src/main/resources/assets/zerosmod/vfx/effects");
        java.io.File[] files = dir.listFiles((d, n) -> n.startsWith("showcase_") && n.endsWith(".json"));
        check(files != null && files.length >= 3, "showcase effects present");
        for (java.io.File f : files) {
            org.darkoro.zerosmod.vfx.client.vfx.VFXDiagnostics.clear();
            String src = new String(java.nio.file.Files.readAllBytes(f.toPath()), java.nio.charset.StandardCharsets.UTF_8);
            VFXBlueprint bp = VFXClientBlueprintCompiler.compile(src);
            check(!bp.getComponents().isEmpty(), f.getName() + " has components");
            check(org.darkoro.zerosmod.vfx.client.vfx.VFXDiagnostics.getIssues().isEmpty(),
                f.getName() + " without warnings: " + org.darkoro.zerosmod.vfx.client.vfx.VFXDiagnostics.getIssues());
        }
    }

    private interface Body {
        void run() throws Exception;
    }

    private static void run(String name, Body body) {
        try {
            body.run();
        } catch (Throwable t) {
            throw new AssertionError("[FAIL] " + name + ": " + t, t);
        }
        passed.add(name);
        System.out.println("[PASS] " + name);
    }

    static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    static void near(double expected, double actual, double eps, String message) {
        if (Math.abs(expected - actual) > eps) {
            throw new AssertionError(message + " (expected " + expected + ", found " + actual + ")");
        }
    }

    // ------------------------------------------------------------------

    static void glowInjectionRewritesFragColor() {
        String src = "#version 120\n#extension GL_OES_standard_derivatives : enable\n"
            + "uniform vec4 u_color;\n// void main() in a comment does not count\n"
            + "void main() {\n    if (u_color.a < 0.01) discard;\n    gl_FragColor = u_color;\n}\n";
        String out = ShaderProgram.injectGlowOutput(src);
        check(!out.contains("gl_FragColor"), "gl_FragColor must be replaced");
        check(out.contains("void uvfx_userMain()"), "the author's main is renamed");
        check(out.contains("gl_FragData[0] = uvfx_FragColor"), "colour goes to target 0");
        check(out.contains("gl_FragData[1] = vec4(uvfx_FragColor.rgb * u_uvfxGlow"), "without UVFX_GLOW the colour glows");
        check(out.indexOf("#extension") < out.indexOf("vec4 uvfx_FragColor"), "declarations after the #extension lines");
        check(out.lastIndexOf("void main()") > out.indexOf("void uvfx_userMain()") && out.contains("// void main() in a comment"), "the new main calls the author's");
    }

    static void glowInjectionUsesNamedGlow() {
        String src = ShaderProgram.preprocessFragmentSource("#version 120\nvoid main() {\n    UVFX_GLOW(vec3(2.0));\n    gl_FragColor = vec4(1.0);\n}\n");
        String out = ShaderProgram.injectGlowOutput(src);
        check(out.contains("gl_FragData[1] = vec4(uvfx_glowRgb * u_uvfxGlow"), "with UVFX_GLOW only the named part glows");
    }

    static void glowInjectionLeavesMrtShadersAlone() {
        String src = "#version 120\nvoid main() {\n    gl_FragData[0] = vec4(1.0);\n}\n";
        check(src.equals(ShaderProgram.injectGlowOutput(src)), "an MRT shader is left untouched");
    }

    static void bloomLevelWeightsConserveEnergy() {
        for (int levels = 1; levels <= 6; levels++) {
            for (float scatter = 0f; scatter <= 0.95f; scatter += 0.05f) {
                float[] w = BloomRenderer.levelWeights(levels, scatter);
                float sum = 0f;
                for (float v : w) {
                    check(v >= 0f, "non-negative weights");
                    sum += v;
                }
                near(1.0, sum, 1e-4, "bloom weights must sum to 1");
            }
        }
    }

    static void blendModesTrackCoverage() {
        // Additive: does not cover the scene (target alpha unchanged)
        check(RenderState.BlendMode.ADDITIVE.srcAlpha == org.lwjgl.opengl.GL11.GL_ZERO, "additive writes no coverage");
        check(RenderState.BlendMode.ADDITIVE.dstAlpha == org.lwjgl.opengl.GL11.GL_ONE, "additive keeps the coverage");
        // Over: coverage = a + A(1-a)
        check(RenderState.BlendMode.NORMAL.srcAlpha == org.lwjgl.opengl.GL11.GL_ONE, "over adds its own alpha");
        check(RenderState.BlendMode.parse("add", null) == RenderState.BlendMode.ADDITIVE, "alias 'add'");
        check(RenderState.BlendMode.parse("alpha", null) == RenderState.BlendMode.NORMAL, "alias 'alpha'");
        check(RenderState.BlendMode.parse("??", RenderState.BlendMode.SCREEN) == RenderState.BlendMode.SCREEN, "default");
    }

    static void statefulComponentsArePrivatePerInstance() {
        String json = "{\"id\":\"t_state\",\"duration\":20,\"components\":["
            + "{\"type\":\"particle\",\"spawnRate\":3},"
            + "{\"type\":\"mesh\",\"meshType\":\"SPHERE\"}]}";
        VFXBlueprint bp = VFXClientBlueprintCompiler.compile(json);
        VFXInstance a = new VFXInstance(bp, null, 0, 0, 0);
        VFXInstance b = new VFXInstance(bp, null, 0, 0, 0);
        List<VFXComponent> ca = a.getComponents();
        List<VFXComponent> cb = b.getComponents();
        check(ca.size() == 2 && cb.size() == 2, "same number of components");
        check(ca.get(0) != cb.get(0), "particles (stateful) are private copies");
        check(ca.get(1) == cb.get(1), "the mesh (stateless) stays shared");
        check(a.getSequence() < b.getSequence(), "increasing creation sequence");
    }

    static void postStackCombinesAndConsumes() {
        VFXPostStack stack = VFXPostStack.get();
        stack.evaluate(); // clear any leftovers
        VFXPostStack.Contribution flash = new VFXPostStack.Contribution();
        flash.exposureStops = 1f;
        flash.weight = 1f;
        VFXPostStack.Contribution gray = new VFXPostStack.Contribution();
        gray.saturation = -1f;
        gray.weight = 0.5f;
        stack.submit(flash);
        stack.submit(gray);
        VFXPostStack.Settings s = stack.evaluate();
        check(s.active, "active with contributions");
        near(2.0, s.exposure, 1e-4, "+1 stop doubles");
        near(0.5, s.saturation, 1e-4, "half-weight desaturation");
        check(!stack.evaluate().active, "contributions last a single frame");
    }
}
