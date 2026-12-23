package org.darkoro.zerosmod.vfx.test;

import org.darkoro.zerosmod.vfx.client.VFXSettings;
import org.darkoro.zerosmod.vfx.client.vfx.Expression;
import org.darkoro.zerosmod.vfx.client.vfx.VFXBlueprint;
import org.darkoro.zerosmod.vfx.client.vfx.VFXClientBlueprintCompiler;
import org.darkoro.zerosmod.vfx.client.vfx.VFXComponent;
import org.darkoro.zerosmod.vfx.client.vfx.VFXDriver;
import org.darkoro.zerosmod.vfx.client.vfx.VFXInstance;
import org.darkoro.zerosmod.vfx.client.vfx.VFXManager;
import org.darkoro.zerosmod.vfx.client.vfx.VFXParams;
import org.darkoro.zerosmod.vfx.client.vfx.VFXTint;
import org.darkoro.zerosmod.vfx.client.vfx.ValueSpec;
import org.darkoro.zerosmod.vfx.client.vfx.component.EmitterComponent;
import org.darkoro.zerosmod.vfx.client.vfx.component.MeshComponent;
import org.darkoro.zerosmod.vfx.client.vfx.component.TrailComponent;
import org.darkoro.zerosmod.vfx.client.vfx.particle.EmitterDef;
import org.darkoro.zerosmod.vfx.client.vfx.particle.EmitterRuntime;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Engine additions used by the DBC visuals: instance variables in expressions, data-driven geometry, tints,
 * external drivers, distance culling, glow-only output, trail fade-out and the clean-up on clearAll.
 * No OpenGL context required.
 */
public final class EngineAdditionsTest {

    private static final List<String> passed = new ArrayList<>();

    public static int runAll() {
        passed.clear();
        run("expressionReadsInstanceVariables", EngineAdditionsTest::expressionReadsInstanceVariables);
        run("expressionUnknownVariableStillFails", EngineAdditionsTest::expressionUnknownVariableStillFails);
        run("registeredVariablesGetStableSlots", EngineAdditionsTest::registeredVariablesGetStableSlots);
        run("instanceVariablesAreCurrentWhileTicking", EngineAdditionsTest::instanceVariablesAreCurrentWhileTicking);
        run("meshScaleAndOffsetExpressionsParse", EngineAdditionsTest::meshScaleAndOffsetExpressionsParse);
        run("lineEndExpressionParses", EngineAdditionsTest::lineEndExpressionParses);
        run("tintMixMath", EngineAdditionsTest::tintMixMath);
        run("emitterSpawnColourFollowsTint", EngineAdditionsTest::emitterSpawnColourFollowsTint);
        run("componentMaxDistanceAndGlowOnlyParse", EngineAdditionsTest::componentMaxDistanceAndGlowOnlyParse);
        run("driverPoseVisibilityAndFinish", EngineAdditionsTest::driverPoseVisibilityAndFinish);
        run("collectSkipsInvisibleAndCulled", EngineAdditionsTest::collectSkipsInvisibleAndCulled);
        run("clearAllCallsOnRemove", EngineAdditionsTest::clearAllCallsOnRemove);
        run("trailRetractsAfterFinishAndResets", EngineAdditionsTest::trailRetractsAfterFinishAndResets);
        run("towardCameraLocalFrameInvertsRotation", EngineAdditionsTest::towardCameraLocalFrameInvertsRotation);
        run("trailNeverStartsAheadOfTheAnchor", EngineAdditionsTest::trailNeverStartsAheadOfTheAnchor);
        return passed.size();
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

    static void expressionReadsInstanceVariables() {
        Expression e = Expression.compile("0.14 * lenN + vis * (0.85 + 0.15 * sin(age * 0.0))");
        float[] values = new float[VFXParams.count()];
        values[VFXParams.LEN_N] = 10f;
        values[VFXParams.VIS] = 0.5f;
        float[] previous = VFXParams.swap(values);
        try {
            near(1.4 + 0.5 * 0.85, e.eval(0f), 1e-5, "lenN and vis read from the current values");
        } finally {
            VFXParams.swap(previous);
        }
        near(0.0, e.eval(0f), 1e-6, "without current values every variable is 0");
        check(Expression.compile("p + t + pi").eval(0.25f) > 3.6f, "p, t and pi unchanged");
    }

    static void expressionUnknownVariableStillFails() {
        try {
            Expression.compile("2 * nope");
            throw new AssertionError("unknown variable accepted");
        } catch (IllegalArgumentException expected) {
            check(expected.getMessage().contains("nope") && expected.getMessage().contains("lenN"),
                "message names the variable and lists the instance variables: " + expected.getMessage());
        }
    }

    static void registeredVariablesGetStableSlots() {
        int slot = VFXParams.register("testHeat");
        check(slot >= VFXParams.LIFE + 1, "custom names come after the built-ins");
        check(VFXParams.register("testHeat") == slot, "registering twice returns the same slot");
        check(VFXParams.slot("len") == VFXParams.LEN && VFXParams.slot("capture") == VFXParams.CAPTURE
            && VFXParams.slot("solid") == VFXParams.SOLID && VFXParams.slot("life") == VFXParams.LIFE, "built-in slots");
        try {
            VFXParams.register("pi");
            throw new AssertionError("reserved name accepted");
        } catch (IllegalArgumentException expected) {
            // ok
        }
        VFXInstance inst = new VFXInstance(VFXClientBlueprintCompiler.compile("{\"id\":\"t_vars\",\"components\":[]}"), null, 0, 0, 0);
        inst.setParam(slot, 3f);
        near(3.0, inst.getParam(slot), 0, "the instance array grows for late registrations");
    }

    static void instanceVariablesAreCurrentWhileTicking() {
        VFXBlueprint bp = VFXClientBlueprintCompiler.compile("{\"id\":\"t_rate\",\"duration\":100,\"loop\":true,\"components\":["
            + "{\"type\":\"emitter\",\"capacity\":500,\"spawn\":{\"rate\":\"lenN * 20\"},\"life\":5}]}");
        VFXInstance low = new VFXInstance(bp, null, 0, 0, 0).setParam(VFXParams.LEN_N, 1f);
        VFXInstance high = new VFXInstance(bp, null, 0, 0, 0).setParam(VFXParams.LEN_N, 10f);
        for (int i = 0; i < 20; i++) {
            low.tick();
            high.tick();
        }
        EmitterComponent em = (EmitterComponent) bp.getComponents().get(0);
        int a = em.getParticleCount(low);
        int b = em.getParticleCount(high);
        check(a >= 15 && a <= 25, "lenN = 1: about 20 particles per second, found " + a);
        check(b >= 150 && b <= 250, "lenN = 10: about 200 particles per second, found " + b);
    }

    static void meshScaleAndOffsetExpressionsParse() {
        VFXBlueprint bp = VFXClientBlueprintCompiler.compile("{\"id\":\"t_scale\",\"components\":["
            + "{\"type\":\"mesh\",\"meshType\":\"BEAM_TUBE\",\"scale\":{\"expr\":[\"0.14\",\"0.14\",\"lenN\"]},"
            + "\"offset\":{\"expr\":[\"0\",\"0\",\"len\"]},\"towardCamera\":0.35,\"tint\":\"primary\",\"tintMix\":0.2},"
            + "{\"type\":\"mesh\",\"scale\":\"0.15 + 0.35 * charge\"},"
            + "{\"type\":\"mesh\",\"scale\":{\"start\":0.2,\"end\":0.9}}]}");
        MeshComponent tube = (MeshComponent) bp.getComponents().get(0);
        check(tube.getScaleSpec() != null && tube.getScaleSpec().getDimension() == 3, "3-component scale expression");
        check(tube.getTowardCamera() != null, "towardCamera read");
        check(tube.getTint().slot == VFXTint.PRIMARY && Math.abs(tube.getTint().mix - 0.2f) < 1e-6, "tint read");
        float[] values = new float[VFXParams.count()];
        values[VFXParams.LEN_N] = 7f;
        values[VFXParams.CHARGE] = 1f;
        float[] previous = VFXParams.swap(values);
        try {
            float[] s = tube.getScaleSpec().eval(0f);
            near(7.0, s[2], 1e-6, "length axis follows lenN");
            MeshComponent ball = (MeshComponent) bp.getComponents().get(1);
            near(0.5, ball.getScaleSpec().eval1(0f), 1e-6, "uniform scale expression follows charge");
        } finally {
            VFXParams.swap(previous);
        }
        check(((MeshComponent) bp.getComponents().get(2)).getScaleSpec() == null, "start/end scales keep the old path");
        try {
            VFXClientBlueprintCompiler.compile("{\"id\":\"t_bad\",\"components\":[{\"type\":\"mesh\",\"scale\":{\"expr\":[\"1\",\"2\"]}}]}");
        } catch (Exception e) {
            throw new AssertionError("a broken component must not break the effect", e);
        }
    }

    static void lineEndExpressionParses() {
        EmitterDef d = EmitterDef.parse(new com.google.gson.JsonParser().parse(
            "{\"shape\":{\"type\":\"line\",\"end\":{\"expr\":[\"0\",\"0\",\"lenN\"]}},\"spawn\":{\"bursts\":[[0,50]]},\"life\":5,"
                + "\"velocity\":{\"mode\":\"none\"}}").getAsJsonObject(), "t");
        check(d.lineEndSpec != null && d.lineEndSpec.getDimension() == 3, "dynamic line end");
        float[] values = new float[VFXParams.count()];
        values[VFXParams.LEN_N] = 8f;
        float[] previous = VFXParams.swap(values);
        try {
            EmitterRuntime rt = new EmitterRuntime(d, 1L);
            rt.setTransform(0, 0, 0, 0, 0, 0, 1f, 0, 0, 0);
            rt.tick(null, 0f, true);
            float maxZ = 0f;
            for (int i = 0; i < rt.pool.count; i++) maxZ = Math.max(maxZ, rt.pool.z[i]);
            check(rt.pool.count == 50 && maxZ > 4f && maxZ <= 8.01f, "particles spread along the 8-block line, max z " + maxZ);
        } finally {
            VFXParams.swap(previous);
        }
    }

    static void tintMixMath() {
        float[] rgb = {1f, 1f, 1f};
        VFXTint.mixInto(rgb, new float[]{0f, 0.5f, 1f}, 0.25f);
        near(0.75, rgb[0], 1e-6, "r");
        near(0.875, rgb[1], 1e-6, "g");
        near(1.0, rgb[2], 1e-6, "b");
        VFXInstance inst = new VFXInstance(VFXClientBlueprintCompiler.compile("{\"id\":\"t_tint\",\"components\":[]}"), null, 0, 0, 0);
        check(inst.getTint(VFXTint.PRIMARY) == null, "no tint by default");
        inst.setTint(VFXTint.PRIMARY, 0xFF8000);
        float[] t = inst.getTint(VFXTint.PRIMARY);
        near(1.0, t[0], 1e-6, "red");
        near(128 / 255.0, t[1], 1e-6, "green");
        float[] white = {1f, 1f, 1f};
        new VFXTint(VFXTint.PRIMARY, 1f).apply(inst, white);
        near(0.0, white[2], 1e-6, "full mix takes the tint");
        float[] kept = {1f, 1f, 1f};
        new VFXTint(VFXTint.ACCENT, 1f).apply(inst, kept);
        near(1.0, kept[2], 1e-6, "an unset slot keeps the authored colour");
        inst.setTint(VFXTint.PRIMARY, -1);
        check(inst.getTint(VFXTint.PRIMARY) == null, "negative rgb clears");
        try {
            VFXTint.parseSlot("tertiary");
            throw new AssertionError("unknown tint accepted");
        } catch (IllegalArgumentException expected) {
            // ok
        }
    }

    static void emitterSpawnColourFollowsTint() {
        VFXBlueprint bp = VFXClientBlueprintCompiler.compile("{\"id\":\"t_etint\",\"duration\":40,\"components\":["
            + "{\"type\":\"emitter\",\"spawn\":{\"bursts\":[[0,5]]},\"life\":5,\"color\":[1,1,1],\"tint\":\"primary\",\"tintMix\":0.5}]}");
        VFXInstance inst = new VFXInstance(bp, null, 0, 0, 0);
        inst.setTint(VFXTint.PRIMARY, 0x0000FF);
        inst.tick();
        EmitterComponent em = (EmitterComponent) bp.getComponents().get(0);
        check(em.getParticleCount(inst) == 5, "burst spawned");
        // White mixed half-way towards blue
        EmitterRuntime rt = runtimeOf(em, inst);
        near(0.5, rt.pool.r[0], 1e-5, "red halved");
        near(1.0, rt.pool.b[0], 1e-5, "blue kept");
    }

    @SuppressWarnings("unchecked")
    private static EmitterRuntime runtimeOf(EmitterComponent em, VFXInstance inst) {
        try {
            Field f = EmitterComponent.class.getDeclaredField("runtimes");
            f.setAccessible(true);
            return ((java.util.Map<VFXInstance, EmitterRuntime>) f.get(em)).get(inst);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    static void componentMaxDistanceAndGlowOnlyParse() {
        VFXBlueprint bp = VFXClientBlueprintCompiler.compile("{\"id\":\"t_lod\",\"components\":["
            + "{\"type\":\"mesh\",\"maxDistance\":48},{\"type\":\"mesh\",\"material\":{\"glowOnly\":true,\"glow\":1}},"
            + "{\"type\":\"emitter\",\"material\":{\"glowOnly\":true}},{\"type\":\"trail\",\"material\":{\"glowOnly\":true}}]}");
        near(48, bp.getMaxDistance(0), 0, "per-component distance");
        near(0, bp.getMaxDistance(1), 0, "unlimited by default");
        near(0, bp.getMaxDistance(99), 0, "out of range is unlimited");
        check(!bp.getComponents().get(0).isGlowOnly(), "normal mesh");
        check(bp.getComponents().get(1).isGlowOnly() && bp.getComponents().get(2).isGlowOnly()
            && bp.getComponents().get(3).isGlowOnly(), "glowOnly on mesh, emitter and trail");
    }

    static void driverPoseVisibilityAndFinish() {
        VFXBlueprint bp = VFXClientBlueprintCompiler.compile("{\"id\":\"t_drv\",\"duration\":20,\"loop\":true,\"components\":[]}");
        VFXInstance inst = new VFXInstance(bp, null, 0, 0, 0);
        final boolean[] alive = {true};
        final int[] calls = new int[2];
        inst.setDriver(new VFXDriver() {
            @Override
            public boolean update(VFXInstance i, float pt, boolean frame) {
                calls[frame ? 1 : 0]++;
                if (frame) {
                    i.setFramePose(10, 20, 30, 45f, -10f);
                    i.setVisible(false);
                } else {
                    i.setTickPose(1, 2, 3, 90f, 5f);
                }
                return alive[0];
            }
        });
        inst.drive(1f, false);
        inst.tick();
        near(1, inst.getCurrentX(), 0, "tick pose");
        near(90, inst.getYaw(), 0, "tick yaw (no spin, no motion integration)");
        inst.drive(0.3f, true);
        near(10, inst.getRenderX(0.3f), 0, "frame pose overrides interpolation");
        near(45, inst.getInterpolatedYaw(0.3f), 0, "frame yaw");
        check(!inst.isVisible(), "driver hid it");
        alive[0] = false;
        inst.drive(1f, false);
        for (int i = 0; i < 3; i++) inst.tick();
        check(inst.isDead(), "a vanished source finishes the instance");
        check(calls[0] == 2 && calls[1] == 1, "driver calls counted");
    }

    static void collectSkipsInvisibleAndCulled() throws Exception {
        VFXSettings.Quality saved = VFXSettings.quality;
        VFXSettings.quality = VFXSettings.Quality.ULTRA;
        try {
            VFXBlueprint bp = VFXClientBlueprintCompiler.compile("{\"id\":\"t_col\",\"duration\":20,\"components\":["
                + "{\"type\":\"mesh\"},{\"type\":\"mesh\",\"maxDistance\":10}]}");
            VFXInstance near = new VFXInstance(bp, null, 5, 0, 0);
            VFXInstance far = new VFXInstance(bp, null, 50, 0, 0);
            VFXInstance hidden = new VFXInstance(bp, null, 1, 0, 0).setVisible(false);
            VFXInstance culled = new VFXInstance(bp, null, 30, 0, 0).setCullDistance(20f);
            Object pipeline = org.darkoro.zerosmod.vfx.client.render.pipeline.VFXPipeline.get();
            Method collect = pipeline.getClass().getDeclaredMethod("collect", List.class, float.class,
                double.class, double.class, double.class);
            collect.setAccessible(true);
            List<VFXInstance> list = new ArrayList<>();
            Collections.addAll(list, near, far, hidden, culled);
            collect.invoke(pipeline, list, 0f, 0.0, 0.0, 0.0);
            Field itemsField = pipeline.getClass().getDeclaredField("items");
            itemsField.setAccessible(true);
            int items = ((List<?>) itemsField.get(pipeline)).size();
            check(items == 3, "near: 2 components, far: 1 (maxDistance), hidden and culled: none; found " + items);
        } finally {
            VFXSettings.quality = saved;
        }
    }

    static void clearAllCallsOnRemove() {
        final int[] removed = {0};
        VFXBlueprint bp = new VFXBlueprint("t_clear").setDuration(100).addComponent(new VFXComponent() {
            @Override
            public void tick(VFXInstance instance) {
            }

            @Override
            public void render(VFXInstance instance, float partialTicks, float progress) {
            }

            @Override
            public void onRemove(VFXInstance instance) {
                removed[0]++;
            }
        });
        VFXManager.getInstance().clearAll();
        removed[0] = 0;
        VFXManager.getInstance().addInstance(new VFXInstance(bp, null, 0, 0, 0));
        VFXManager.getInstance().tick();
        VFXManager.getInstance().addInstance(new VFXInstance(bp, null, 0, 0, 0)); // still pending
        VFXManager.getInstance().clearAll();
        check(removed[0] == 2, "onRemove for live and pending instances, found " + removed[0]);
        check(!VFXManager.getInstance().hasActiveInstances(), "nothing left");
    }

    static void trailRetractsAfterFinishAndResets() throws Exception {
        VFXBlueprint bp = VFXClientBlueprintCompiler.compile("{\"id\":\"t_trail\",\"duration\":400,\"loop\":true,\"components\":["
            + "{\"type\":\"trail\",\"length\":6,\"minDistance\":0.01,\"resetDistance\":5}]}");
        TrailComponent trail = (TrailComponent) bp.getComponents().get(0);
        VFXInstance inst = new VFXInstance(bp, null, 0, 0, 0);
        for (int i = 0; i < 6; i++) {
            inst.setPosition(i * 0.5, 0, 0);
            inst.tick();
        }
        check(historyCount(trail, inst) == 6, "history filled");
        inst.setPosition(100, 0, 0);
        inst.tick();
        check(historyCount(trail, inst) == 1, "a teleport restarts the trail");
        for (int i = 0; i < 5; i++) {
            inst.setPosition(100 + i * 0.5, 0, 0);
            inst.tick();
        }
        inst.finish();
        int lingered = 0;
        while (!inst.isDead() && lingered < 50) {
            inst.tick();
            lingered++;
        }
        check(inst.isDead(), "the effect ends");
        check(lingered >= 6 && lingered <= 8, "the trail retracts over its length before dying, took " + lingered);
    }

    private static int historyCount(TrailComponent trail, VFXInstance inst) throws Exception {
        Field f = TrailComponent.class.getDeclaredField("histories");
        f.setAccessible(true);
        Object h = ((java.util.Map<?, ?>) f.get(trail)).get(inst);
        if (h == null) return 0;
        Field count = h.getClass().getDeclaredField("count");
        count.setAccessible(true);
        return count.getInt(h);
    }

    /**
     * A projectile moving +X one block per tick, drawn at partial 0.5: the anchor is at x = 9.5 while the newest tick
     * sample is already at 10. The ribbon must go anchor, 9, 8, ... and never reach forward to 10.
     */
    static void trailNeverStartsAheadOfTheAnchor() {
        int length = 4;
        double[] hist = new double[length * 3];
        // ring buffer: samples x = 7, 8, 9, 10 at slots 0..3, head = 3 (newest)
        for (int i = 0; i < 4; i++) hist[i * 3] = 7 + i;
        float[] out = new float[(4 + 1) * 3];
        int n = org.darkoro.zerosmod.vfx.client.vfx.component.TrailComponent.polyline(hist, 3, 4, length,
            9.5, 0, 0, 0, 0, 0, out);
        check(n == 4, "anchor plus the three older samples: " + n);
        near(9.5, out[0], 1e-6, "anchor first");
        near(9, out[3], 1e-6, "then the previous tick");
        near(7, out[9], 1e-6, "oldest last");
        for (int k = 1; k < n; k++) check(out[k * 3] < 9.5, "no point ahead of the anchor");
        // a single sample is still drawn (nothing older to replace it)
        n = org.darkoro.zerosmod.vfx.client.vfx.component.TrailComponent.polyline(hist, 0, 1, length, 7.5, 0, 0, 0, 0,
            0, out);
        check(n == 2 && out[3] == 7f, "one sample kept");
        // camera-relative output
        n = org.darkoro.zerosmod.vfx.client.vfx.component.TrailComponent.polyline(hist, 3, 2, length, 9.5, 0, 0, 1, 0,
            0, out);
        near(8.5, out[0], 1e-6, "relative to the camera");
    }

    static void towardCameraLocalFrameInvertsRotation() {
        // Rotate a local vector with the engine order (yaw about Y, pitch about X, roll about Z), then undo it
        float[] world = EmitterRuntime.rotate(0.3f, -0.4f, 0.8f, 37f, -21f, 12f);
        float[] local = MeshComponent.toLocal(world[0], world[1], world[2], 37f, -21f, 12f);
        near(0.3, local[0], 1e-5, "x");
        near(-0.4, local[1], 1e-5, "y");
        near(0.8, local[2], 1e-5, "z");
        check(ValueSpec.constant(1f).eval1(0f) == 1f, "sanity");
    }
}
