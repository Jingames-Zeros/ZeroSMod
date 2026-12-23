package org.darkoro.zerosmod.vfx.client.vfx;

import org.darkoro.zerosmod.vfx.client.render.ImpactFrameManager;
import org.darkoro.zerosmod.vfx.client.render.RenderState;
import org.darkoro.zerosmod.vfx.client.vfx.component.*;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;

import org.darkoro.zerosmod.vfx.schematic.VFXEffectSources;
import org.darkoro.zerosmod.vfx.schematic.VFXSchematicRegistry;

import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Central registry of VFX blueprints.
 * Sets up the built-in visual presets, inspired by the structure of CustomNPC+ and the look of Sparking! ZERO:
 * - dbz:energy_beam (continuous beam with windup charge, supersonic body flow, head, anchor and discharges)
 * - dbz:energy_disc (rotating Kienzan / Destructo Disc energy disc)
 * - dbz:energy_dome (cel-shaded hexagonal defence dome)
 * - dbz:hakai_ball (clean, refined Sphere of Destruction: cosmic black core, 3D corona, double rings)
 * - dbz:hakai_explosion (cataclysmic detonation with impact frame and optical distortion)
 * - dbz:sparking_aura_ssj (pure 360 volumetric aura without awkward overlays on the body)
 * - dbz:zanzoken_dash (dash with afterimages)
 */
public class VFXRegistry {
    /** Presets coded in Java plus the effects bundled in the jars (ZeroSMod, other mods, code registrations). */
    private static final Map<String, VFXBlueprint> registry = new HashMap<>();
    /** Resolved JSON of the bundled effects, kept to recompile them when the quality level changes. */
    private static final Map<String, String> bundledSources = new LinkedHashMap<>();
    /** Effects received from the server: they override the bundled ones until the next reset/disconnect. */
    private static final Map<String, VFXBlueprint> serverEffects = new HashMap<>();
    private static final Map<String, String> serverSources = new LinkedHashMap<>();

    public static synchronized void init() {
        registerDefaultPresets();
    }

    /** Registers a blueprint built in Java (kept across server syncs). */
    public static synchronized void register(String id, VFXBlueprint blueprint) {
        blueprint.setId(id);
        registry.put(id, blueprint);
    }

    /**
     * Compiles the effects bundled in the jars (ZeroSMod's built-ins, other mods' {@code zerosmod_vfx}
     * folders and code registrations). Called once all mods are initialised.
     *
     * @return number of compiled effects
     */
    public static synchronized int loadBundled() {
        if (registry.isEmpty()) {
            init();
        }
        for (String id : bundledSources.keySet()) {
            registry.remove(id);
        }
        bundledSources.clear();
        VFXSchematicRegistry resolver = new VFXSchematicRegistry();
        resolver.load(VFXEffectSources.bundled());
        int count = 0;
        for (Map.Entry<String, String> e : resolver.jsonById().entrySet()) {
            VFXBlueprint bp = compileSafely(e.getKey(), e.getValue());
            if (bp != null) {
                bundledSources.put(e.getKey(), e.getValue());
                register(e.getKey(), bp);
                count++;
            }
        }
        return count;
    }

    /** Adds or replaces an effect received from the server. */
    public static synchronized void applyServerEffect(String id, String json) {
        VFXBlueprint bp = compileSafely(id, json);
        if (bp != null) {
            bp.setId(id);
            serverEffects.put(id, bp);
            serverSources.put(id, json);
        }
    }

    /** Forgets the effects received from the server (new full sync or disconnect). */
    public static synchronized void clearServerEffects() {
        serverEffects.clear();
        serverSources.clear();
    }

    /** Recompiles every JSON effect, e.g. after a quality change (minQuality gates are applied at compile time). */
    public static synchronized void recompileAll() {
        for (Map.Entry<String, String> e : bundledSources.entrySet()) {
            VFXBlueprint bp = compileSafely(e.getKey(), e.getValue());
            if (bp != null) register(e.getKey(), bp);
        }
        for (Map.Entry<String, String> e : serverSources.entrySet()) {
            VFXBlueprint bp = compileSafely(e.getKey(), e.getValue());
            if (bp != null) {
                bp.setId(e.getKey());
                serverEffects.put(e.getKey(), bp);
            }
        }
    }

    private static VFXBlueprint compileSafely(String id, String json) {
        try {
            return VFXClientBlueprintCompiler.compile(json);
        } catch (Throwable t) {
            VFXDiagnostics.error(id, "could not compile the effect: " + t);
            return null;
        }
    }

    public static synchronized VFXBlueprint get(String id) {
        if (registry.isEmpty()) {
            init();
        }
        VFXBlueprint fromServer = serverEffects.get(id);
        return fromServer != null ? fromServer : registry.get(id);
    }

    public static synchronized boolean has(String id) {
        return serverEffects.containsKey(id) || registry.containsKey(id);
    }

    public static synchronized Set<String> getRegisteredIds() {
        Set<String> ids = new TreeSet<>(registry.keySet());
        ids.addAll(serverEffects.keySet());
        return ids;
    }

    public static synchronized Collection<VFXBlueprint> getAll() {
        Map<String, VFXBlueprint> all = new HashMap<>(registry);
        all.putAll(serverEffects);
        return all.values();
    }

    public static VFXInstance spawn(String id, World world, double x, double y, double z, float scale) {
        VFXBlueprint bp = get(id);
        if (bp != null) {
            VFXInstance inst = new VFXInstance(bp, world, x, y, z);
            inst.setScaleModifier(scale);
            VFXManager.getInstance().addInstance(inst);
            return inst;
        }
        return null;
    }

    public static VFXInstance attach(String id, Entity entity, float scale) {
        VFXBlueprint bp = get(id);
        if (bp != null) {
            VFXInstance inst = new VFXInstance(bp, entity);
            inst.setScaleModifier(scale);
            VFXManager.getInstance().addInstance(inst);
            return inst;
        }
        return null;
    }

    private static void registerDefaultPresets() {
        // =========================================================================
        // 1. CONTINUOUS ENERGY BEAM (Beam / Kamehameha / Laser - inspired by CNPC+)
        // =========================================================================
        register("dbz:energy_beam", new VFXBlueprint()
            .setDuration(45)
            .setLoop(false)
            .addComponent(CameraShakeComponent.continuous(0.08f))
            .addComponent(new BeamComponent(24.0f, 0.65f)
                .setColor(0.18f, 0.68f, 1.0f) // Classic light blue / cyan
                .setChargeTicks(12)
                .setHasHeadOrb(true)
                .setHasTailOrb(true)
                .setHasLightning(true))
        );

        // =========================================================================
        // 2. CUTTING DISC (Kienzan / Destructo Disc / Slicer - inspired by CNPC+)
        // =========================================================================
        register("dbz:energy_disc", new VFXBlueprint()
            .setDuration(50)
            .setLoop(true)
            .addComponent(new MeshComponent(MeshComponent.MeshType.DISC)
                .setShader("energy_disc")
                .setColor(1.0f, 0.90f, 0.15f)
                .setScale(Easing.LINEAR, 1.35f, 1.35f)
                .setRotationSpeed(0.0f, 16.0f, 0.0f)
                .setBlendMode(RenderState.BlendMode.ADDITIVE))
        );

        // =========================================================================
        // 3. DOME BARRIER (Ki Shield / Android 17 Barrier - inspired by CNPC+)
        // =========================================================================
        register("dbz:energy_dome", new VFXBlueprint()
            .setDuration(60)
            .setLoop(true)
            .addComponent(new MeshComponent(MeshComponent.MeshType.DOME)
                .setShader("energy_barrier")
                .setColor(0.20f, 0.85f, 0.45f) // Bright emerald green
                .setScale(Easing.OUT_QUAD, 0.3f, 3.2f)
                .setBlendMode(RenderState.BlendMode.ADDITIVE))
        );

        // =========================================================================
        // 4. HAKAI BALL (Sphere of Destruction - clean, slim and high quality)
        // =========================================================================
        register("dbz:hakai_ball", new VFXBlueprint()
            .setDuration(60)
            .setLoop(true)
            // Visceral, seismic vibration
            .addComponent(CameraShakeComponent.continuous(0.10f))

            // Core: pure abyssal obsidian black with cosmic veins and an ultra-sharp Fresnel rim
            .addComponent(new MeshComponent(MeshComponent.MeshType.SPHERE)
                .setShader("hakai_core")
                .setColor(1.0f, 0.04f, 0.82f)
                .setScale(Easing.LINEAR, 1.25f, 1.25f)
                .setRotationSpeed(0.8f, 0.5f, 0.3f)
                .setBlendMode(RenderState.BlendMode.NORMAL)
                .setDepthMask(true))

            // Roaring 3D plasma corona with spiked displacement
            .addComponent(new MeshComponent(MeshComponent.MeshType.SPHERE)
                .setShader("hakai_corona")
                .setColor(1.0f, 0.05f, 0.88f)
                .setScale(Easing.IN_OUT_QUAD, 1.30f, 1.40f)
                .setRotationSpeed(3.0f, 2.0f, 1.2f)
                .setBlendMode(RenderState.BlendMode.ADDITIVE))

            // Orbital accretion ring 1 (tilted 28 degrees, clockwise rotation)
            .addComponent(new MeshComponent(MeshComponent.MeshType.THIN_RING)
                .setShader("hakai_ring")
                .setColor(1.0f, 0.2f, 0.95f)
                .setScale(Easing.LINEAR, 1.85f, 1.85f)
                .setInitialRotation(0.0f, 28.0f, 18.0f)
                .setRotationSpeed(6.5f, 0.0f, 0.0f)
                .setBlendMode(RenderState.BlendMode.ADDITIVE))

            // Orbital accretion ring 2 (tilted -38 degrees, fast counter-rotation)
            .addComponent(new MeshComponent(MeshComponent.MeshType.THIN_RING)
                .setShader("hakai_ring")
                .setColor(0.9f, 0.1f, 0.9f)
                .setScale(Easing.LINEAR, 2.20f, 2.20f)
                .setInitialRotation(0.0f, -38.0f, -22.0f)
                .setRotationSpeed(-8.0f, 0.0f, 0.0f)
                .setBlendMode(RenderState.BlendMode.ADDITIVE))

            // Surface electric discharges wrapping the sphere
            .addComponent(new LightningComponent(10, 1.40f, 1.40f)
                .setSpherical(true)
                .setColor(0.98f, 0.12f, 0.92f)
                .setWidth(0.085f))

            // Cubic reality motes sucked towards the core
            .addComponent(new VelocityParticleComponent(5, 1.5f)
                .setParticleType(VelocityParticleComponent.ParticleType.REALITY_CUBE)
                .setSuction(true)
                .setSwirl(true)
                .setColor(0.95f, 0.1f, 0.9f))

            // Gravitational optical distortion (light bending behind the sphere)
            .addComponent(new DistortionComponent(0.8f, 3.0f, 0.065f))
        );

        // =========================================================================
        // 5. HAKAI EXPLOSION (cataclysmic detonation - clean and cinematic)
        // =========================================================================
        register("dbz:hakai_explosion", new VFXBlueprint()
            .setDuration(50)
            .setLoop(false)
            // Sakuga impact frame (4-frame Hakai purple flash)
            .addComponent(new ImpactFrameTriggerComponent(ImpactFrameManager.Type.HAKAI_PURPLE, 4))

            // Maximum trauma shake + FOV kick
            .addComponent(CameraShakeComponent.oneShot(1.0f, 28.0f))

            // Optical distortion wave over 24 blocks
            .addComponent(new DistortionComponent(0.5f, 24.0f, 0.085f))

            // Grazing ring shockwave
            .addComponent(new ShockwaveComponent()
                .setRadius(Easing.OUT_EXPO, 0.5f, 20.0f)
                .setAlpha(Easing.IN_QUAD, 1.0f, 0.0f)
                .setColor(1.0f, 0.3f, 0.95f))

            // Giant expanding sphere of absolute void
            .addComponent(new MeshComponent(MeshComponent.MeshType.SPHERE)
                .setShader("hakai_core")
                .setColor(Easing.IN_QUAD, 1.0f, 0.05f, 0.85f, 0.35f, 0.0f, 0.55f)
                .setScale(Easing.OUT_EXPO, 0.5f, 16.0f)
                .setAlpha(Easing.IN_QUAD, 1.0f, 0.0f)
                .setBlendMode(RenderState.BlendMode.ADDITIVE))

            // Cataclysmic branching lightning
            .addComponent(new LightningComponent(16, 12.0f, 8.0f)
                .setColor(0.98f, 0.15f, 0.95f)
                .setWidth(0.14f))
        );

        // =========================================================================
        // 6. SPARKING! ZERO AURA (pure 360 volumetric aura without overlay on the player)
        // =========================================================================
        register("dbz:sparking_aura_ssj", new VFXBlueprint()
            .setDuration(30)
            .setLoop(true)
            .addComponent(CameraShakeComponent.continuous(0.12f))

            // Uniform 360 volumetric rounded capsule shell
            .addComponent(new MeshComponent(MeshComponent.MeshType.AURA_CAPSULE)
                .setShader("aura_cel")
                .setColor(1.0f, 0.88f, 0.15f)
                .setScale(Easing.IN_OUT_QUAD, 1.05f, 1.18f)
                .setAlpha(Easing.LINEAR, 0.95f, 0.95f)
                .setRotationSpeed(3.5f, 0.0f, 0.0f)
                .setBlendMode(RenderState.BlendMode.ADDITIVE))

            // Incandescent counter-rotating inner layer
            .addComponent(new MeshComponent(MeshComponent.MeshType.AURA_CAPSULE)
                .setShader("aura_cel")
                .setColor(1.0f, 1.0f, 0.65f)
                .setScale(Easing.IN_OUT_QUAD, 0.85f, 0.96f)
                .setAlpha(Easing.LINEAR, 0.90f, 0.90f)
                .setRotationSpeed(-5.0f, 0.0f, 0.0f)
                .setBlendMode(RenderState.BlendMode.ADDITIVE))

            // Branching electric discharges (light blue/cyan SSJ2)
            .addComponent(new LightningComponent(6, 1.25f, 2.1f)
                .setColor(0.35f, 0.88f, 1.0f)
                .setWidth(0.08f))

            // Anti-gravity rock debris
            .addComponent(new FloatingDebrisComponent(6, 1.6f))
        );

        // =========================================================================
        // 7. ZANZOKEN DASH (high-speed dash with afterimages)
        // =========================================================================
        register("dbz:zanzoken_dash", new VFXBlueprint()
            .setDuration(20)
            .setLoop(false)
            .addComponent(new ZanzokenComponent())
            .addComponent(new SpeedLinesTriggerComponent(0.85f, 1.0f, 1.0f, 1.0f))
            .addComponent(new VelocityParticleComponent(6, 0.8f)
                .setColor(1.0f, 1.0f, 1.0f))
        );

        // =========================================================================
        // 8. BASIC COSMIC EXPLOSION
        // =========================================================================
        register("dbz:sparking_explosion", new VFXBlueprint()
            .setDuration(45)
            .setLoop(false)
            .addComponent(CameraShakeComponent.oneShot(0.85f, 18.0f))
            .addComponent(new DistortionComponent(0.5f, 16.0f, 0.065f))
            .addComponent(new ShockwaveComponent()
                .setRadius(Easing.OUT_QUAD, 0.5f, 14.0f)
                .setAlpha(Easing.IN_QUAD, 1.0f, 0.0f)
                .setColor(1.0f, 0.95f, 0.65f))
            .addComponent(new MeshComponent(MeshComponent.MeshType.SPHERE)
                .setShader("energy_core")
                .setColor(Easing.IN_QUAD, 1.0f, 0.95f, 0.3f, 1.0f, 0.18f, 0.04f)
                .setScale(Easing.OUT_EXPO, 0.2f, 9.5f)
                .setAlpha(Easing.IN_QUAD, 1.0f, 0.0f)
                .setRotationSpeed(2.5f, 2.0f, 0.0f)
                .setBlendMode(RenderState.BlendMode.ADDITIVE))
            .addComponent(new MeshComponent(MeshComponent.MeshType.SPHERE)
                .setShader("energy_core")
                .setColor(1.0f, 1.0f, 1.0f)
                .setScale(Easing.OUT_EXPO, 0.5f, 5.5f)
                .setAlpha(Easing.IN_EXPO, 1.0f, 0.0f)
                .setBlendMode(RenderState.BlendMode.ADDITIVE))
            .addComponent(new LightningComponent(12, 6.5f, 4.5f)
                .setColor(1.0f, 0.85f, 0.2f)
                .setWidth(0.12f))
        );

        // =========================================================================
        // 8.1 CATACLYSM EXPLOSION (Multi-Layered Anime Cataclysm Blast)
        // Integrates every engine system:
        // - Anime Impact Sequence (Star + Cross -> Invert -> Focus Lines -> White)
        // - Eiserloh Trauma Camera Shake + Underdamped Spring Punch + Propagation Delay
        // - Expanding Plasma Blast Dome (Fresnel Rim + Cel Bands + Noise Erosion)
        // - Planar Disc Shockwave (Crisp leading edge + trailing wake)
        // - Volumetric Billow Smoke (Voronoi rounded lobes + 3-tone cel shading)
        // - Hypersonic Glowing Sparks & Kinetic Debris Chunks
        // =========================================================================
        register("dbz:cataclysm_explosion", new VFXBlueprint()
            .setDuration(60)
            .setLoop(false)
            // 1. 4-beat anime impact frame sequence
            .addComponent(new ImpactFrameTriggerComponent(ImpactFrameManager.Type.HATCHED_STAR, 6, 1)
                .setSequence(true))

            // 2. Camera shake with trauma model, spring punch and sound-wave delay
            .addComponent(CameraShakeComponent.explosion(1.0f, 1.4f, 26.0f, 4.0f, 64.0f, 32.0f))

            // 3. Screen-Space Air Distortion
            .addComponent(new DistortionComponent(0.8f, 24.0f, 0.09f))

            // 4. Expanding Plasma Blast Dome (Shader blast_dome)
            .addComponent(new MeshComponent(MeshComponent.MeshType.DOME)
                .setShader("blast_dome")
                .setScale(Easing.OUT_EXPO, 0.8f, 22.0f)
                .setAlpha(Easing.LINEAR, 1.0f, 0.0f)
                .setColor(0.15f, 0.65f, 1.0f)
                .setUniversalShaderProps(new float[]{1.0f, 0.95f, 0.75f}, new float[]{0.45f, 0.85f, 1.0f}, 2.5f, 1.5f, 3.0f, 2.2f, false, 0.9f)
                .setBlastDomeProps(0.28f, 0.16f, 0.75f)
                .setBlendMode(RenderState.BlendMode.PREMULTIPLIED_ALPHA))

            // 5. Planar Disc Shockwave (Shader disc_shock)
            .addComponent(new MeshComponent(MeshComponent.MeshType.DISC)
                .setShader("disc_shock")
                .setScale(Easing.OUT_QUAD, 0.6f, 36.0f)
                .setAlpha(Easing.IN_QUAD, 1.0f, 0.0f)
                .setColor(0.18f, 0.75f, 1.0f)
                .setInitialRotation(90.0f, 0.0f, 0.0f)
                .setUniversalShaderProps(new float[]{1.0f, 1.0f, 1.0f}, new float[]{0.3f, 0.85f, 1.0f}, 2.0f, 1.0f, 2.0f, 1.8f, false, 0.8f)
                .setBlendMode(RenderState.BlendMode.ADDITIVE))

            // 6. Volumetric Cel-Shaded Billow Smoke (Shader billow_smoke)
            .addComponent(new MeshComponent(MeshComponent.MeshType.SPHERE)
                .setShader("billow_smoke")
                .setScale(Easing.OUT_CUBIC, 1.5f, 16.0f)
                .setAlpha(Easing.IN_OUT_QUAD, 0.0f, 0.95f)
                .setColor(0.48f, 0.45f, 0.52f)
                .setUniversalShaderProps(new float[]{1.0f, 0.95f, 0.75f}, new float[]{0.24f, 0.14f, 0.38f}, 2.0f, 1.0f, 2.0f, 1.8f, false, 0.8f)
                .setBlendMode(RenderState.BlendMode.PREMULTIPLIED_ALPHA)
                .setCullFace(false))

            // 7. Hypersonic incandescent sparks
            .addComponent(new VelocityParticleComponent(16, 16.0f)
                .setParticleType(VelocityParticleComponent.ParticleType.NEEDLE)
                .setBaseSpeed(2.2f)
                .setStretchFactor(4.5f)
                .setColor(1.0f, 0.88f, 0.4f))

            // 8. Kinetic rock fragments thrown by the detonation
            .addComponent(new FloatingDebrisComponent(12, 7.5f))

            // 9. Chaotic electric discharges at the centre
            .addComponent(new LightningComponent(14, 8.5f, 6.0f)
                .setColor(0.4f, 0.85f, 1.0f)
                .setWidth(0.14f))
        );

        // =========================================================================
        // 9. INTERSTELLAR GARGANTUA (Realistic Black Hole)
        //
        // =========================================================================
        // 9. INTERSTELLAR GARGANTUA (Realistic 3D Black Hole)
        //
        // Real optical-geometric sequence:
        //   1. 3D gravitational lensing: optical deflection of spacetime (blocks, sky, world)
        //   2. 3D accretion disk: lenticular profile with Kip Thorne deflection in the vertex shader
        //   3. 3D black sphere: opaque event horizon with a phosphorescent white Fresnel halo
        //   4. Relativistic particles: matter spiralling into the singularity
        // =========================================================================
        VFXBlueprint gargantua = new VFXBlueprint()
            .setDuration(120)
            .setLoop(true)
            .addComponent(CameraShakeComponent.continuous(0.04f))

            // Real gravitational physics: pulls mobs, animals and dropped items
            .addComponent(new GravitationalPullComponent(16.0f, 0.55f)
                .setSwirlStrength(0.35f)
                .setDamageAtHorizon(true))

            // 1. GRAVITATIONAL DISTORTION OF SPACETIME (3D Einstein lensing)
            //    - Warps the surrounding Minecraft world light (Einstein ring)
            //    - Automatic discard at the horizon: leaves the 3D sphere visible at the centre
            //    - 3D integration with the depth buffer and natural frustum culling
            .addComponent(new GravitationalLensingComponent(8.5f, 0.45f))

            // 2. 3D ACCRETION DISK (STILL in world space, does NOT rotate)
            //    - Volumetric-thickness lenticular 3D geometry with analytic normals
            //    - Kip Thorne deflection in the vertex shader: the back part bends
            //      vertically above and below the sphere, creating Interstellar's arcs of light
            //    - Continuous 5-stop thermal gradient + relativistic Doppler beaming
            .addComponent(new MeshComponent(MeshComponent.MeshType.ACCRETION_DISK)
                .setShader("accretion_disk")
                .setScale(Easing.LINEAR, 7.5f, 7.5f)
                .setInitialRotation(0.0f, 12.0f, 0.0f)
                .setBlendMode(RenderState.BlendMode.ADDITIVE))

            // 3. 3D BLACK SPHERE OF THE EVENT HORIZON
            //    - Opaque absolute black body (100% opacity, depthMask = true)
            //    - Phosphorescent white Fresnel halo that turns smoothly with the perspective
            //    - Physically occludes the centre of the disk for a perfect black contrast
            .addComponent(new MeshComponent(MeshComponent.MeshType.SPHERE)
                .setShader("event_horizon")
                .setScale(Easing.LINEAR, 2.2f, 2.2f)
                .setBlendMode(RenderState.BlendMode.NORMAL)
                .setCullFace(false)
                .setDepthMask(true))

            // 4. STAR DUST (matter spiralling into the singularity)
            .addComponent(new VelocityParticleComponent(6, 14.0f)
                .setParticleType(VelocityParticleComponent.ParticleType.NEEDLE)
                .setBaseSpeed(1.2f)
                .setStretchFactor(4.2f)
                .setSuction(true)
                .setSwirl(true)
                .setColor(1.0f, 0.82f, 0.32f));

        register("cosmic:gargantua", gargantua);
        register("cosmic:black_hole", gargantua);
    }
}
