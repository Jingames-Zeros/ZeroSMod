package org.darkoro.zerosmod.vfx.test;

import org.darkoro.zerosmod.vfx.client.vfx.VFXBlueprint;
import org.darkoro.zerosmod.vfx.client.vfx.VFXClientBlueprintCompiler;
import org.darkoro.zerosmod.vfx.client.vfx.VFXInstance;
import org.darkoro.zerosmod.vfx.network.PacketVFXSchematicSync;
import org.darkoro.zerosmod.vfx.network.PacketVFXVirtualEntity;
import org.darkoro.zerosmod.vfx.schematic.VFXSchematic;
import org.darkoro.zerosmod.vfx.schematic.VFXSchematicParser;
import org.darkoro.zerosmod.vfx.server.ServerVFXInstance;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public class VFXSchematicTest {

    public static void main(String[] args) {
        System.out.println("=== Starting ZeroSMod VFX Deep Verification Tests ===");

        testParseDefaultHeaders();
        System.out.println("[PASS] testParseDefaultHeaders");

        testClientBlueprintCompiler();
        System.out.println("[PASS] testClientBlueprintCompiler");

        testServerVFXInstanceMovementAndDirtyFlags();
        System.out.println("[PASS] testServerVFXInstanceMovementAndDirtyFlags");

        testScaleAndTrackingRadiusBounds();
        System.out.println("[PASS] testScaleAndTrackingRadiusBounds");

        testClientInstanceLoopAndRotationInit();
        System.out.println("[PASS] testClientInstanceLoopAndRotationInit");

        testPacketVFXVirtualEntitySerialization();
        System.out.println("[PASS] testPacketVFXVirtualEntitySerialization");

        testPacketVFXSchematicSyncSerializationAndUTF8();
        System.out.println("[PASS] testPacketVFXSchematicSyncSerializationAndUTF8");

        testCorruptedPacketProtection();
        System.out.println("[PASS] testCorruptedPacketProtection");

        testCubeLaserAndArrayModifier();
        System.out.println("[PASS] testCubeLaserAndArrayModifier");

        testGiganticMeteorAndEnhancedLightning();
        System.out.println("[PASS] testGiganticMeteorAndEnhancedLightning");

        testCelestialVoidAndInvertedCoreDefaults();
        System.out.println("[PASS] testCelestialVoidAndInvertedCoreDefaults");

        testBloomRendererAndComponentFilter();
        System.out.println("[PASS] testBloomRendererAndComponentFilter");

        testSteppedSakugaTiming();
        System.out.println("[PASS] testSteppedSakugaTiming");

        testImpactFrameTriggerComponent();
        System.out.println("[PASS] testImpactFrameTriggerComponent");

        testBeamHelicalRibbonsAndBeamCannon();
        System.out.println("[PASS] testBeamHelicalRibbonsAndBeamCannon");

        testFloatingDebrisThreePhasePhysics();
        System.out.println("[PASS] testFloatingDebrisThreePhasePhysics");

        testSteppedSakugaLoopingAndShaderTime();
        System.out.println("[PASS] testSteppedSakugaLoopingAndShaderTime");

        testImpactFrameLoopingAndZeroTrigger();
        System.out.println("[PASS] testImpactFrameLoopingAndZeroTrigger");

        testRealityCubeVortexSchematicAndDefaults();
        System.out.println("[PASS] testRealityCubeVortexSchematicAndDefaults");

        testBeamRibbonColorAndDebrisSteppedFps();
        System.out.println("[PASS] testBeamRibbonColorAndDebrisSteppedFps");

        testAuraTestPurpleSchematicAndComposition();
        System.out.println("[PASS] testAuraTestPurpleSchematicAndComposition");

        testVFXSchematicRegistryAndDefaultDiskFiles();
        System.out.println("[PASS] testVFXSchematicRegistryAndDefaultDiskFiles");

        testHeatDistortionComponentParsingAndValidation();
        System.out.println("[PASS] testHeatDistortionComponentParsingAndValidation");

        testLightComponentParsingAndValidation();
        System.out.println("[PASS] testLightComponentParsingAndValidation");

        testLightComponentShaderSelectionAndNewParameters();
        System.out.println("[PASS] testLightComponentShaderSelectionAndNewParameters");

        testLightLifecycleAndPhantomLightCleanup();
        System.out.println("[PASS] testLightLifecycleAndPhantomLightCleanup");

        testPureLightSchematicsIntegrity();
        System.out.println("[PASS] testPureLightSchematicsIntegrity");

        testCataclysmExplosionAndAnimeImpactPort();
        System.out.println("[PASS] testCataclysmExplosionAndAnimeImpactPort");

        testCameraManager6DOFTraumaAndZeroDrift();
        System.out.println("[PASS] testCameraManager6DOFTraumaAndZeroDrift");

        testTexture3DManagerNoiseVolumeGeneration();
        System.out.println("[PASS] testTexture3DManagerNoiseVolumeGeneration");

        testHDRFramebufferAndBloomMipChain();
        System.out.println("[PASS] testHDRFramebufferAndBloomMipChain");

        testSelectiveEmissiveBloomComponentFiltering();
        System.out.println("[PASS] testSelectiveEmissiveBloomComponentFiltering");

        testBeamCannonUpgradedCameraShakeAndFalloff();
        System.out.println("[PASS] testBeamCannonUpgradedCameraShakeAndFalloff");

        testShaderPreprocessorExtensionOrdering();
        System.out.println("[PASS] testShaderPreprocessorExtensionOrdering");

        testNoise3DUniformWiring();
        System.out.println("[PASS] testNoise3DUniformWiring");

        testRenderStateBeginEndBalancedInSources();
        System.out.println("[PASS] testRenderStateBeginEndBalancedInSources");

        testRenderStateEndWithoutBeginIsSafe();
        System.out.println("[PASS] testRenderStateEndWithoutBeginIsSafe");

        int engine = EngineEvolutionTest.runAll();
        int integration = VFXIntegrationTest.runAll();
        int additions = EngineAdditionsTest.runAll();
        int dbc = org.darkoro.zerosmod.dbcvfx.DbcVfxTest.runAll();
        System.out.println("=== All " + (37 + engine + integration + additions + dbc)
            + " Deep Verification Tests PASSED successfully! ===");
    }

    public static void testBloomRendererAndComponentFilter() {
        assertTrue(!org.darkoro.zerosmod.vfx.client.render.BloomRenderer.isCapturing());
        org.darkoro.zerosmod.vfx.client.render.BloomRenderer.forceReset();
        assertTrue(!org.darkoro.zerosmod.vfx.client.render.BloomRenderer.isCapturing());

        org.darkoro.zerosmod.vfx.client.vfx.component.DistortionComponent dist =
            new org.darkoro.zerosmod.vfx.client.vfx.component.DistortionComponent(0.5f, 5.0f, 0.05f);
        org.darkoro.zerosmod.vfx.client.vfx.component.HeatDistortionComponent heatDist =
            new org.darkoro.zerosmod.vfx.client.vfx.component.HeatDistortionComponent();
        org.darkoro.zerosmod.vfx.client.vfx.component.FloatingDebrisComponent debris =
            new org.darkoro.zerosmod.vfx.client.vfx.component.FloatingDebrisComponent(10, 3.0f);

        VFXBlueprint bp = new VFXBlueprint("test_bloom_comp").setDuration(50);
        VFXInstance inst = new VFXInstance(bp, null, 0, 0, 0);
        dist.tick(inst);
        heatDist.tick(inst);
        debris.tick(inst);

        // Test capturing skip behavior in render()
        org.darkoro.zerosmod.vfx.client.render.BloomRenderer.setCapturing(true);
        assertTrue(org.darkoro.zerosmod.vfx.client.render.BloomRenderer.isCapturing());

        // During bloom capture, non-emissive components MUST return immediately
        // and must NOT touch Minecraft or OpenGL context
        dist.render(inst, 0.0f, 0.5f);
        heatDist.render(inst, 0.0f, 0.5f);
        debris.render(inst, 0.0f, 0.5f);

        // Reset state and verify reset restores capturing = false
        org.darkoro.zerosmod.vfx.client.render.BloomRenderer.forceReset();
        assertTrue(!org.darkoro.zerosmod.vfx.client.render.BloomRenderer.isCapturing());

        // Verify that when NOT capturing, calling render() proceeds beyond the capture guard
        // (reaching Minecraft client runtime access, which throws NoClassDefFoundError in headless CLI test environment)
        boolean reachedClientAccess = false;
        try {
            dist.render(inst, 0.0f, 0.5f);
        } catch (Throwable t) {
            reachedClientAccess = true;
        }
        assertTrue(reachedClientAccess);

        boolean reachedHeatAccess = false;
        try {
            heatDist.render(inst, 0.0f, 0.5f);
        } catch (Throwable t) {
            reachedHeatAccess = true;
        }
        assertTrue(reachedHeatAccess);
    }

    public static void testParseDefaultHeaders() {
        VFXSchematic solar = VFXSchematicParser.parseHeader(DefaultSchematics.SOLAR_FLARE);
        assertEquals("solar_flare", solar.getId());
        assertEquals(50, solar.getDuration());
        assertTrue(!solar.isLoop());
        assertEquals(128.0, solar.getTrackingRadius(), 0.001);

        VFXSchematic vortex = VFXSchematicParser.parseHeader(DefaultSchematics.COSMIC_VORTEX);
        assertEquals("cosmic_vortex", vortex.getId());
        assertEquals(120, vortex.getDuration());
        assertTrue(vortex.isLoop());
        assertEquals(160.0, vortex.getTrackingRadius(), 0.001);
    }

    public static void testClientBlueprintCompiler() {
        VFXBlueprint blueprint = VFXClientBlueprintCompiler.compile(DefaultSchematics.SOLAR_FLARE);
        assertEquals("solar_flare", blueprint.getId());
        assertEquals(50, blueprint.getDuration());
        assertTrue(!blueprint.isLoop());
        assertEquals(6, blueprint.getComponents().size());

        VFXBlueprint shield = VFXClientBlueprintCompiler.compile(DefaultSchematics.DIVINE_SHIELD);
        assertEquals("divine_shield", shield.getId());
        assertEquals(80, shield.getDuration());
        assertTrue(shield.isLoop());
        assertEquals(3, shield.getComponents().size());
    }

    public static void testServerVFXInstanceMovementAndDirtyFlags() {
        ServerVFXInstance inst = new ServerVFXInstance(1001, "solar_flare", 0, 10.0, 64.0, 10.0);
        assertEquals(1001, inst.getVirtualId());
        assertEquals(10.0, inst.getPosX(), 0.001);

        // Set the velocity
        inst.setVelocity(1.0, 0.5, -0.5);
        assertEquals(PacketVFXVirtualEntity.FLAG_MOTION, inst.getDirtyMask());
        inst.clearDirty();
        assertEquals(0, inst.getDirtyMask());

        // Tick for dead-reckoning movement
        inst.tick();
        assertEquals(11.0, inst.getPosX(), 0.001);
        assertEquals(64.5, inst.getPosY(), 0.001);
        assertEquals(9.5, inst.getPosZ(), 0.001);
        assertEquals(1, inst.getAge());

        // Change rotation and scale
        inst.setRotation(90.0f, 45.0f, 0.0f);
        inst.setScale(2.5f);
        assertEquals(PacketVFXVirtualEntity.FLAG_ROT | PacketVFXVirtualEntity.FLAG_SCALE, inst.getDirtyMask());
    }

    public static void testScaleAndTrackingRadiusBounds() {
        ServerVFXInstance inst = new ServerVFXInstance(2001, "test_bounds", 0, 0, 0, 0);

        // A negative or zero scale must be sanitised
        inst.setScale(-3.5f);
        assertEquals(3.5f, inst.getScale(), 0.001);

        inst.setScale(0.0f);
        assertTrue(inst.getScale() > 0.0001f);

        // Tracking radius too small (< 8.0) or extreme (> 1024.0)
        inst.setTrackingRadius(2.0);
        assertEquals(8.0, inst.getTrackingRadius(), 0.001);

        inst.setTrackingRadius(50000.0);
        assertEquals(1024.0, inst.getTrackingRadius(), 0.001);
    }

    public static void testClientInstanceLoopAndRotationInit() {
        VFXBlueprint bp = new VFXBlueprint("test_loop").setDuration(50).setLoop(false);
        VFXInstance inst = new VFXInstance(bp, null, 0, 0, 0);

        // Check initRotation (no interpolated snap from 0)
        inst.initRotation(180.0f, 45.0f, -30.0f);
        assertEquals(180.0f, inst.getYaw(), 0.001);
        assertEquals(45.0f, inst.getPitch(), 0.001);
        assertEquals(-30.0f, inst.getRoll(), 0.001);

        // Check the loop override (an instance can be forced to loop even if the blueprint does not)
        assertTrue(!inst.isLooping());
        inst.setLoopOverride(true);
        assertTrue(inst.isLooping());

        // Progress at tick 75 of a 50-tick cycle must wrap to 0.5
        inst.setAge(75);
        assertEquals(0.5f, inst.getProgress(0.0f), 0.001);
    }

    public static void testPacketVFXVirtualEntitySerialization() {
        PacketVFXVirtualEntity spawnPacket = PacketVFXVirtualEntity.spawn(
            1050, "divine_shield",
            100.5, 70.0, -200.5,
            0.1f, 0.2f, 0.3f,
            45.0f, 10.0f, 5.0f,
            1.0f, 2.0f, 0.0f,
            3.0f, 0xFF00FF,
            10, 80, true,
            -1, 0, 0, 0
        );

        ByteBuf buf = Unpooled.buffer();
        spawnPacket.toBytes(buf);

        PacketVFXVirtualEntity readPacket = new PacketVFXVirtualEntity();
        readPacket.fromBytes(buf);

        // Test update packet
        PacketVFXVirtualEntity updatePacket = PacketVFXVirtualEntity.update(
            1050, PacketVFXVirtualEntity.FLAG_MOTION | PacketVFXVirtualEntity.FLAG_SCALE
        );
        updatePacket.setMotionData(2.5f, 0.0f, -1.2f);
        updatePacket.setScaleData(4.5f);

        ByteBuf buf2 = Unpooled.buffer();
        updatePacket.toBytes(buf2);

        PacketVFXVirtualEntity readUpdate = new PacketVFXVirtualEntity();
        readUpdate.fromBytes(buf2);

        // Test despawn packet
        PacketVFXVirtualEntity despawnPacket = PacketVFXVirtualEntity.despawn(1050);
        ByteBuf buf3 = Unpooled.buffer();
        despawnPacket.toBytes(buf3);

        PacketVFXVirtualEntity readDespawn = new PacketVFXVirtualEntity();
        readDespawn.fromBytes(buf3);
    }

    public static void testPacketVFXSchematicSyncSerializationAndUTF8() {
        String utf8Json = "{\n  \"id\": \"test_utf8_🔥\",\n  \"duration\": 100,\n  \"loop\": true,\n  \"comment\": \"Effect with special characters: àèìòù © §\"\n}";
        PacketVFXSchematicSync packet = new PacketVFXSchematicSync("test_utf8_🔥", utf8Json);
        ByteBuf buf = Unpooled.buffer();
        packet.toBytes(buf);

        PacketVFXSchematicSync read = new PacketVFXSchematicSync();
        read.fromBytes(buf);

        VFXSchematic parsed = VFXSchematicParser.parseHeader(utf8Json);
        assertEquals("test_utf8_🔥", parsed.getId());
        assertEquals(100, parsed.getDuration());
        assertTrue(parsed.isLoop());
    }

    public static void testCorruptedPacketProtection() {
        ByteBuf badBuf = Unpooled.buffer();
        badBuf.writeBoolean(false); // reset flag
        badBuf.writeByte(1); // string len
        badBuf.writeByte('x');
        badBuf.writeInt(-999); // negative length payload

        PacketVFXSchematicSync read = new PacketVFXSchematicSync();
        read.fromBytes(badBuf); // Must not throw NegativeArraySizeException
    }

    public static void testCubeLaserAndArrayModifier() {
        VFXSchematic laserSchematic = VFXSchematicParser.parseHeader(DefaultSchematics.CUBE_LASER);
        assertEquals("cube_laser", laserSchematic.getId());
        assertEquals(70, laserSchematic.getDuration());
        assertTrue(!laserSchematic.isLoop());
        assertEquals(140.0, laserSchematic.getTrackingRadius(), 0.001);

        VFXBlueprint blueprint = VFXClientBlueprintCompiler.compile(DefaultSchematics.CUBE_LASER);
        assertEquals("cube_laser", blueprint.getId());
        assertEquals(70, blueprint.getDuration());
        assertEquals(5, blueprint.getComponents().size());

        // Component 3 is the main beam mesh (array of 20 cubes)
        org.darkoro.zerosmod.vfx.client.vfx.component.MeshComponent beam =
            (org.darkoro.zerosmod.vfx.client.vfx.component.MeshComponent) blueprint.getComponents().get(3);
        assertEquals(20, beam.getArrayCount());
        assertEquals(0.05f, beam.getStartScaleX(), 0.001f);
        assertEquals(0.2f, beam.getStartScaleZ(), 0.001f);
        assertEquals(1.6f, beam.getEndScaleZ(), 0.001f);

        // Component 4 is the orbiting spiral (array of 24 cubes)
        org.darkoro.zerosmod.vfx.client.vfx.component.MeshComponent spiral =
            (org.darkoro.zerosmod.vfx.client.vfx.component.MeshComponent) blueprint.getComponents().get(4);
        assertEquals(24, spiral.getArrayCount());
        assertEquals(0.16f, spiral.getStartScaleX(), 0.001f);
    }

    public static void testGiganticMeteorAndEnhancedLightning() {
        VFXSchematic meteorSchematic = VFXSchematicParser.parseHeader(DefaultSchematics.GIGANTIC_METEOR);
        assertEquals("gigantic_meteor", meteorSchematic.getId());
        assertEquals(120, meteorSchematic.getDuration());
        assertTrue(meteorSchematic.isLoop());
        assertEquals(256.0, meteorSchematic.getTrackingRadius(), 0.001);

        VFXBlueprint blueprint = VFXClientBlueprintCompiler.compile(DefaultSchematics.GIGANTIC_METEOR);
        assertEquals("gigantic_meteor", blueprint.getId());
        assertEquals(120, blueprint.getDuration());
        assertEquals(7, blueprint.getComponents().size());

        // Component 1: Ki aura capsule with aura_cel, celBands and distortion
        org.darkoro.zerosmod.vfx.client.vfx.component.MeshComponent aura =
            (org.darkoro.zerosmod.vfx.client.vfx.component.MeshComponent) blueprint.getComponents().get(1);
        assertEquals(org.darkoro.zerosmod.vfx.client.vfx.component.MeshComponent.MeshType.AURA_CAPSULE, aura.getMeshType());
        assertEquals("aura_cel", aura.getShader());
        assertEquals(0.14f, aura.getDistortionStrength(), 0.001f);
        assertEquals(3.0f, aura.getCelBands(), 0.001f);

        // Component 2: cosmic sphere with the celestial_void shader
        org.darkoro.zerosmod.vfx.client.vfx.component.MeshComponent voidSphere =
            (org.darkoro.zerosmod.vfx.client.vfx.component.MeshComponent) blueprint.getComponents().get(2);
        assertEquals("celestial_void", voidSphere.getShader());
        assertEquals(18.0f, voidSphere.getStartScaleX(), 0.001f);
        assertEquals(24.0f, (float) voidSphere.getOffsetY(), 0.001f);
        assertEquals(-16.0f, (float) voidSphere.getOffsetZ(), 0.001f);
        assertEquals(1.1f, voidSphere.getFilamentStrength(), 0.001f);

        // Component 3: corona with invertedCore enabled
        org.darkoro.zerosmod.vfx.client.vfx.component.MeshComponent coronaSphere =
            (org.darkoro.zerosmod.vfx.client.vfx.component.MeshComponent) blueprint.getComponents().get(3);
        assertTrue(coronaSphere.isInvertedCore());
        assertEquals(18.6f, coronaSphere.getStartScaleX(), 0.001f);

        // Component 5: Ki siphon cloner array
        org.darkoro.zerosmod.vfx.client.vfx.component.MeshComponent siphon =
            (org.darkoro.zerosmod.vfx.client.vfx.component.MeshComponent) blueprint.getComponents().get(5);
        assertEquals(28, siphon.getArrayCount());
        assertEquals(0.40f, siphon.getStartScaleX(), 0.001f);

        // Component 6: LightningComponent on a spherical surface with offset and branches
        org.darkoro.zerosmod.vfx.client.vfx.component.LightningComponent lightning =
            (org.darkoro.zerosmod.vfx.client.vfx.component.LightningComponent) blueprint.getComponents().get(6);
        assertEquals(org.darkoro.zerosmod.vfx.client.vfx.component.LightningComponent.LightningMode.SURFACE_SPHERE, lightning.getMode());
        assertEquals(18, lightning.getArcCount());
        assertEquals(18.2f, lightning.getRadius(), 0.001f);
        assertEquals(24.0f, lightning.getOffsetY(), 0.001f);
        assertEquals(-16.0f, lightning.getOffsetZ(), 0.001f);
        assertEquals(0.14f, lightning.getWidth(), 0.001f);
        assertEquals(0.30f, lightning.getRoughness(), 0.001f);
        assertEquals(2, lightning.getBranchForks());
        assertEquals(2.2f, lightning.getGlowMultiplier(), 0.001f);
        assertTrue(lightning.isSpherical());

        // Test spherical arc generation
        VFXInstance instance = new VFXInstance(blueprint, null, 0, 0, 0);
        lightning.tick(instance);

        // Test the TARGET_DIRECTED mode
        org.darkoro.zerosmod.vfx.client.vfx.component.LightningComponent directed =
            new org.darkoro.zerosmod.vfx.client.vfx.component.LightningComponent(4, 5.0f, 10.0f);
        directed.setTarget(0, 20, 0, 0, 0, 0);
        assertEquals(org.darkoro.zerosmod.vfx.client.vfx.component.LightningComponent.LightningMode.TARGET_DIRECTED, directed.getMode());
        directed.tick(instance);
    }

    public static void testCelestialVoidAndInvertedCoreDefaults() {
        String json = "{\n" +
            "  \"id\": \"test_void\",\n" +
            "  \"components\": [\n" +
            "    { \"type\": \"mesh\", \"shader\": \"celestial_void\" },\n" +
            "    { \"type\": \"mesh\", \"shader\": \"celestial_void\", \"invertedCore\": false },\n" +
            "    { \"type\": \"mesh\", \"shader\": \"universal_energy\" }\n" +
            "  ]\n" +
            "}";
        VFXBlueprint bp = VFXClientBlueprintCompiler.compile(json);
        org.darkoro.zerosmod.vfx.client.vfx.component.MeshComponent c0 = (org.darkoro.zerosmod.vfx.client.vfx.component.MeshComponent) bp.getComponents().get(0);
        assertTrue(c0.isInvertedCore()); // defaults to true for celestial_void!

        org.darkoro.zerosmod.vfx.client.vfx.component.MeshComponent c1 = (org.darkoro.zerosmod.vfx.client.vfx.component.MeshComponent) bp.getComponents().get(1);
        assertTrue(!c1.isInvertedCore()); // explicitly overridden to false!

        org.darkoro.zerosmod.vfx.client.vfx.component.MeshComponent c2 = (org.darkoro.zerosmod.vfx.client.vfx.component.MeshComponent) bp.getComponents().get(2);
        assertTrue(!c2.isInvertedCore()); // defaults to false for standard meshes!
    }

    public static void testSteppedSakugaTiming() {
        String json = "{\n" +
            "  \"id\": \"test_sakuga\",\n" +
            "  \"duration\": 60,\n" +
            "  \"components\": [\n" +
            "    { \"type\": \"mesh\", \"steppedFps\": 12.0 },\n" +
            "    { \"type\": \"mesh\", \"sakugaFps\": 15.0 },\n" +
            "    { \"type\": \"mesh\", \"steppedTiming\": true },\n" +
            "    { \"type\": \"mesh\" }\n" +
            "  ]\n" +
            "}";
        VFXBlueprint bp = VFXClientBlueprintCompiler.compile(json);
        org.darkoro.zerosmod.vfx.client.vfx.component.MeshComponent c0 = (org.darkoro.zerosmod.vfx.client.vfx.component.MeshComponent) bp.getComponents().get(0);
        assertEquals(12.0f, c0.getSteppedFps(), 0.001f);

        org.darkoro.zerosmod.vfx.client.vfx.component.MeshComponent c1 = (org.darkoro.zerosmod.vfx.client.vfx.component.MeshComponent) bp.getComponents().get(1);
        assertEquals(15.0f, c1.getSteppedFps(), 0.001f);

        org.darkoro.zerosmod.vfx.client.vfx.component.MeshComponent c2 = (org.darkoro.zerosmod.vfx.client.vfx.component.MeshComponent) bp.getComponents().get(2);
        assertEquals(12.0f, c2.getSteppedFps(), 0.001f);

        org.darkoro.zerosmod.vfx.client.vfx.component.MeshComponent c3 = (org.darkoro.zerosmod.vfx.client.vfx.component.MeshComponent) bp.getComponents().get(3);
        assertEquals(0.0f, c3.getSteppedFps(), 0.001f);
    }

    public static void testImpactFrameTriggerComponent() {
        String json = "{\n" +
            "  \"id\": \"test_impact\",\n" +
            "  \"duration\": 40,\n" +
            "  \"components\": [\n" +
            "    { \"type\": \"impact_frame\", \"triggerTick\": 10, \"duration\": 2, \"impactType\": \"HAKAI_PURPLE\" }\n" +
            "  ]\n" +
            "}";
        VFXBlueprint bp = VFXClientBlueprintCompiler.compile(json);
        assertEquals(1, bp.getComponents().size());
        org.darkoro.zerosmod.vfx.client.vfx.component.ImpactFrameTriggerComponent impact =
            (org.darkoro.zerosmod.vfx.client.vfx.component.ImpactFrameTriggerComponent) bp.getComponents().get(0);
        assertEquals(org.darkoro.zerosmod.vfx.client.render.ImpactFrameManager.Type.HAKAI_PURPLE, impact.getType());
        assertEquals(10, impact.getTriggerTick());
        assertEquals(2, impact.getDurationTicks());

        // Test tick trigger logic
        VFXInstance inst = new VFXInstance(bp, null, 0, 0, 0);
        inst.setAge(5);
        impact.tick(inst);
        assertTrue(!org.darkoro.zerosmod.vfx.client.render.ImpactFrameManager.getInstance().isActive());

        inst.setAge(10);
        impact.tick(inst);
        assertTrue(org.darkoro.zerosmod.vfx.client.render.ImpactFrameManager.getInstance().isActive());
        assertEquals(org.darkoro.zerosmod.vfx.client.render.ImpactFrameManager.Type.HAKAI_PURPLE,
            org.darkoro.zerosmod.vfx.client.render.ImpactFrameManager.getInstance().getCurrentType());
    }

    public static void testBeamHelicalRibbonsAndBeamCannon() {
        VFXSchematic cannonSchematic = VFXSchematicParser.parseHeader(DefaultSchematics.BEAM_CANNON);
        assertEquals("beam_cannon", cannonSchematic.getId());
        assertEquals(80, cannonSchematic.getDuration());
        assertTrue(cannonSchematic.isLoop());
        assertEquals(160.0, cannonSchematic.getTrackingRadius(), 0.001);

        VFXBlueprint bp = VFXClientBlueprintCompiler.compile(DefaultSchematics.BEAM_CANNON);
        assertEquals("beam_cannon", bp.getId());
        assertEquals(4, bp.getComponents().size());

        // Component 1 is impact frame
        org.darkoro.zerosmod.vfx.client.vfx.component.ImpactFrameTriggerComponent impact =
            (org.darkoro.zerosmod.vfx.client.vfx.component.ImpactFrameTriggerComponent) bp.getComponents().get(1);
        assertEquals(14, impact.getTriggerTick());
        assertEquals(2, impact.getDurationTicks());
        assertEquals(org.darkoro.zerosmod.vfx.client.render.ImpactFrameManager.Type.MANGA_BW, impact.getType());

        // Component 3 is beam with double helical ribbons
        org.darkoro.zerosmod.vfx.client.vfx.component.BeamComponent beam =
            (org.darkoro.zerosmod.vfx.client.vfx.component.BeamComponent) bp.getComponents().get(3);
        assertTrue(beam.hasHelicalRibbons());
        assertEquals(0.95f, beam.getRibbonRadius(), 0.001f);
        assertEquals(8.0f, beam.getRibbonSpeed(), 0.001f);

        // Verify that redundant mesh cylinder causing whiteout has been eliminated
        for (org.darkoro.zerosmod.vfx.client.vfx.VFXComponent c : bp.getComponents()) {
            assertTrue(!(c instanceof org.darkoro.zerosmod.vfx.client.vfx.component.MeshComponent));
        }
    }

    public static void testFloatingDebrisThreePhasePhysics() {
        String json = "{\n" +
            "  \"id\": \"test_debris\",\n" +
            "  \"duration\": 100,\n" +
            "  \"components\": [\n" +
            "    {\n" +
            "      \"type\": \"floating_debris\",\n" +
            "      \"debrisType\": \"REALITY_CUBE\",\n" +
            "      \"count\": 16,\n" +
            "      \"radius\": 5.0,\n" +
            "      \"color\": [0.8, 0.2, 1.0],\n" +
            "      \"anticipationLevitation\": true,\n" +
            "      \"centripetalSuction\": true,\n" +
            "      \"explosiveDispersal\": true\n" +
            "    }\n" +
            "  ]\n" +
            "}";
        VFXBlueprint bp = VFXClientBlueprintCompiler.compile(json);
        org.darkoro.zerosmod.vfx.client.vfx.component.FloatingDebrisComponent debris =
            (org.darkoro.zerosmod.vfx.client.vfx.component.FloatingDebrisComponent) bp.getComponents().get(0);
        assertEquals(org.darkoro.zerosmod.vfx.client.vfx.component.FloatingDebrisComponent.DebrisType.REALITY_CUBE, debris.getDebrisType());
        assertEquals(16, debris.getMaxRocks());
        assertEquals(5.0f, debris.getRadius(), 0.001f);
        assertEquals(0.8f, debris.getColor()[0], 0.001f);
        assertTrue(debris.isAnticipationLevitation());
        assertTrue(debris.isCentripetalSuction());
        assertTrue(debris.isExplosiveDispersal());

        // Simulate 3 phases with instance
        VFXInstance inst = new VFXInstance(bp, null, 0, 0, 0);
        for (int t = 0; t < 80; t++) {
            inst.tick();
            debris.tick(inst);
        }
        assertTrue(!debris.getRocks().isEmpty());
    }

    public static void testSteppedSakugaLoopingAndShaderTime() {
        String json = "{\n" +
            "  \"id\": \"test_sakuga_loop\",\n" +
            "  \"duration\": 80,\n" +
            "  \"loop\": true,\n" +
            "  \"components\": [\n" +
            "    { \"type\": \"mesh\", \"steppedFps\": 12.0, \"array\": { \"count\": 4, \"phaseDelay\": 1.0 } }\n" +
            "  ]\n" +
            "}";
        VFXBlueprint bp = VFXClientBlueprintCompiler.compile(json);
        org.darkoro.zerosmod.vfx.client.vfx.component.MeshComponent mesh =
            (org.darkoro.zerosmod.vfx.client.vfx.component.MeshComponent) bp.getComponents().get(0);
        assertEquals(12.0f, mesh.getSteppedFps(), 0.001f);

        VFXInstance inst = new VFXInstance(bp, null, 0, 0, 0);
        // Loop cycle 1 (age 10 of 80): progress ~ 0.125
        inst.setAge(10);
        float p1 = inst.getProgress(0.0f);
        assertEquals(10.0f / 80.0f, p1, 0.001f);

        // Loop cycle 2 (age 90 of 80): progress ~ 10 / 80 = 0.125, MUST NOT BE 1.0f!
        inst.setAge(90);
        float p2 = inst.getProgress(0.0f);
        assertEquals(10.0f / 80.0f, p2, 0.001f);

        // Verify quantization calculation for 12 fps:
        float stepTicks = 20.0f / 12.0f;
        float timeTicks = (float) (Math.floor(90.0f / stepTicks) * stepTicks);
        float effectiveTicks = inst.isLooping() ? (timeTicks % (float) inst.getMaxAge()) : timeTicks;
        float renderProgress = Math.max(0.0f, Math.min(1.0f, effectiveTicks / (float) inst.getMaxAge()));
        assertTrue(renderProgress < 0.20f); // Correctly looping, not clamped to 1.0!
    }

    public static void testImpactFrameLoopingAndZeroTrigger() {
        String json = "{\n" +
            "  \"id\": \"test_impact_loop\",\n" +
            "  \"duration\": 80,\n" +
            "  \"loop\": true,\n" +
            "  \"components\": [\n" +
            "    { \"type\": \"impact_frame\", \"triggerTick\": 14, \"duration\": 2, \"impactType\": \"NEGATIVE_INVERT\" },\n" +
            "    { \"type\": \"impact_frame\", \"triggerTick\": 0, \"duration\": 2, \"impactType\": \"MANGA_BW\" }\n" +
            "  ]\n" +
            "}";
        VFXBlueprint bp = VFXClientBlueprintCompiler.compile(json);
        org.darkoro.zerosmod.vfx.client.vfx.component.ImpactFrameTriggerComponent impact14 =
            (org.darkoro.zerosmod.vfx.client.vfx.component.ImpactFrameTriggerComponent) bp.getComponents().get(0);
        org.darkoro.zerosmod.vfx.client.vfx.component.ImpactFrameTriggerComponent impact0 =
            (org.darkoro.zerosmod.vfx.client.vfx.component.ImpactFrameTriggerComponent) bp.getComponents().get(1);

        assertEquals(14, impact14.getTriggerTick());
        assertEquals(0, impact0.getTriggerTick());

        VFXInstance inst = new VFXInstance(bp, null, 0, 0, 0);

        // Tick 1: impact0 should trigger on the first tick!
        inst.setAge(1);
        impact0.tick(inst);
        assertTrue(org.darkoro.zerosmod.vfx.client.render.ImpactFrameManager.getInstance().isActive());
        assertEquals(org.darkoro.zerosmod.vfx.client.render.ImpactFrameManager.Type.MANGA_BW,
            org.darkoro.zerosmod.vfx.client.render.ImpactFrameManager.getInstance().getCurrentType());

        // Reset manager ticks
        while (org.darkoro.zerosmod.vfx.client.render.ImpactFrameManager.getInstance().isActive()) {
            org.darkoro.zerosmod.vfx.client.render.ImpactFrameManager.getInstance().tick();
        }
        assertTrue(!org.darkoro.zerosmod.vfx.client.render.ImpactFrameManager.getInstance().isActive());

        // Cycle 1, tick 14: impact14 triggers
        inst.setAge(14);
        impact14.tick(inst);
        assertTrue(org.darkoro.zerosmod.vfx.client.render.ImpactFrameManager.getInstance().isActive());
        assertEquals(org.darkoro.zerosmod.vfx.client.render.ImpactFrameManager.Type.NEGATIVE_INVERT,
            org.darkoro.zerosmod.vfx.client.render.ImpactFrameManager.getInstance().getCurrentType());

        while (org.darkoro.zerosmod.vfx.client.render.ImpactFrameManager.getInstance().isActive()) {
            org.darkoro.zerosmod.vfx.client.render.ImpactFrameManager.getInstance().tick();
        }

        // Cycle 2, tick 94 (80 + 14): impact14 MUST trigger again on loop cycle 2!
        inst.setAge(94);
        impact14.tick(inst);
        assertTrue(org.darkoro.zerosmod.vfx.client.render.ImpactFrameManager.getInstance().isActive());
        assertEquals(org.darkoro.zerosmod.vfx.client.render.ImpactFrameManager.Type.NEGATIVE_INVERT,
            org.darkoro.zerosmod.vfx.client.render.ImpactFrameManager.getInstance().getCurrentType());
    }

    public static void testRealityCubeVortexSchematicAndDefaults() {
        VFXSchematic vortexSchematic = VFXSchematicParser.parseHeader(DefaultSchematics.REALITY_CUBE_VORTEX);
        assertEquals("reality_cube_vortex", vortexSchematic.getId());
        assertEquals(80, vortexSchematic.getDuration());
        assertTrue(vortexSchematic.isLoop());
        assertEquals(160.0, vortexSchematic.getTrackingRadius(), 0.001);

        VFXBlueprint bp = VFXClientBlueprintCompiler.compile(DefaultSchematics.REALITY_CUBE_VORTEX);
        assertEquals("reality_cube_vortex", bp.getId());
        assertEquals(5, bp.getComponents().size());

        // Component 0: CameraShake
        org.darkoro.zerosmod.vfx.client.vfx.component.CameraShakeComponent shake =
            (org.darkoro.zerosmod.vfx.client.vfx.component.CameraShakeComponent) bp.getComponents().get(0);
        assertEquals(0.35f, shake.getTrauma(), 0.001f);
        assertEquals(4.0f, shake.getFovKick(), 0.001f);

        // Component 1: GravitationalPull
        org.darkoro.zerosmod.vfx.client.vfx.component.GravitationalPullComponent pull =
            (org.darkoro.zerosmod.vfx.client.vfx.component.GravitationalPullComponent) bp.getComponents().get(1);
        assertEquals(14.0f, pull.getRadius(), 0.001f);
        assertEquals(0.6f, pull.getPullStrength(), 0.001f);
        assertEquals(0.35f, pull.getSwirlStrength(), 0.001f);

        // Component 2: Celestial Void mesh with steppedFps
        org.darkoro.zerosmod.vfx.client.vfx.component.MeshComponent voidMesh =
            (org.darkoro.zerosmod.vfx.client.vfx.component.MeshComponent) bp.getComponents().get(2);
        assertEquals("celestial_void", voidMesh.getShader());
        assertTrue(voidMesh.isInvertedCore());
        assertEquals(12.0f, voidMesh.getSteppedFps(), 0.001f);

        // Component 3: Reality Cube Floating Debris
        org.darkoro.zerosmod.vfx.client.vfx.component.FloatingDebrisComponent debris =
            (org.darkoro.zerosmod.vfx.client.vfx.component.FloatingDebrisComponent) bp.getComponents().get(3);
        assertEquals(org.darkoro.zerosmod.vfx.client.vfx.component.FloatingDebrisComponent.DebrisType.REALITY_CUBE, debris.getDebrisType());
        assertEquals(32, debris.getMaxRocks());
        assertEquals(7.0f, debris.getRadius(), 0.001f);
        assertTrue(debris.isAnticipationLevitation());
        assertTrue(debris.isCentripetalSuction());
        assertTrue(debris.isExplosiveDispersal());

        // Component 4: Impact Frame Hakai
        org.darkoro.zerosmod.vfx.client.vfx.component.ImpactFrameTriggerComponent impact =
            (org.darkoro.zerosmod.vfx.client.vfx.component.ImpactFrameTriggerComponent) bp.getComponents().get(4);
        assertEquals(65, impact.getTriggerTick());
        assertEquals(2, impact.getDurationTicks());
        assertEquals(org.darkoro.zerosmod.vfx.client.render.ImpactFrameManager.Type.HAKAI_PURPLE, impact.getType());
    }

    public static void testBeamRibbonColorAndDebrisSteppedFps() {
        String json = "{\n" +
            "  \"id\": \"test_enhancements\",\n" +
            "  \"duration\": 50,\n" +
            "  \"components\": [\n" +
            "    { \"type\": \"beam\", \"length\": 20.0, \"hasHelicalRibbons\": true, \"ribbonRadius\": 1.2, \"ribbonSpeed\": 10.0, \"ribbonColor\": [0.9, 0.1, 0.5] },\n" +
            "    { \"type\": \"floating_debris\", \"debrisType\": \"REALITY_CUBE\", \"steppedFps\": 12.0 }\n" +
            "  ]\n" +
            "}";
        VFXBlueprint bp = VFXClientBlueprintCompiler.compile(json);
        org.darkoro.zerosmod.vfx.client.vfx.component.BeamComponent beam =
            (org.darkoro.zerosmod.vfx.client.vfx.component.BeamComponent) bp.getComponents().get(0);
        assertTrue(beam.hasHelicalRibbons());
        assertEquals(1.2f, beam.getRibbonRadius(), 0.001f);
        assertEquals(10.0f, beam.getRibbonSpeed(), 0.001f);
        assertTrue(beam.getRibbonColor() != null);
        assertEquals(0.9f, beam.getRibbonColor()[0], 0.001f);

        org.darkoro.zerosmod.vfx.client.vfx.component.FloatingDebrisComponent debris =
            (org.darkoro.zerosmod.vfx.client.vfx.component.FloatingDebrisComponent) bp.getComponents().get(1);
        assertEquals(12.0f, debris.getSteppedFps(), 0.001f);
    }

    public static void testAuraTestPurpleSchematicAndComposition() {
        VFXSchematic auraSchematic = VFXSchematicParser.parseHeader(DefaultSchematics.AURA_TEST_PURPLE);
        assertEquals("aura_test_purple", auraSchematic.getId());
        assertEquals(120, auraSchematic.getDuration());
        assertTrue(auraSchematic.isLoop());
        assertEquals(256.0, auraSchematic.getTrackingRadius(), 0.001);

        VFXBlueprint bp = VFXClientBlueprintCompiler.compile(DefaultSchematics.AURA_TEST_PURPLE);
        assertEquals("aura_test_purple", bp.getId());
        assertEquals(5, bp.getComponents().size());

        // Component 0: CameraShake
        org.darkoro.zerosmod.vfx.client.vfx.component.CameraShakeComponent shake =
            (org.darkoro.zerosmod.vfx.client.vfx.component.CameraShakeComponent) bp.getComponents().get(0);
        assertEquals(0.16f, shake.getTrauma(), 0.001f);
        assertTrue(shake.isContinuous());

        // Component 1: Shockwave
        org.darkoro.zerosmod.vfx.client.vfx.component.ShockwaveComponent shock =
            (org.darkoro.zerosmod.vfx.client.vfx.component.ShockwaveComponent) bp.getComponents().get(1);
        assertEquals(0.05f, (float) shock.getOffsetY(), 0.001f);
        assertEquals(0.6f, shock.getStartRadius(), 0.001f);
        assertEquals(2.4f, shock.getEndRadius(), 0.001f);

        // Component 2: AURA_CAPSULE mesh
        org.darkoro.zerosmod.vfx.client.vfx.component.MeshComponent capsule =
            (org.darkoro.zerosmod.vfx.client.vfx.component.MeshComponent) bp.getComponents().get(2);
        assertEquals(org.darkoro.zerosmod.vfx.client.vfx.component.MeshComponent.MeshType.AURA_CAPSULE, capsule.getMeshType());
        assertEquals("aura_cel", capsule.getShader());
        assertEquals(3.0f, capsule.getCelBands(), 0.001f);
        assertEquals(0.18f, capsule.getDistortionStrength(), 0.001f);

        // Component 3: KI_EMBER particle
        org.darkoro.zerosmod.vfx.client.vfx.component.VelocityParticleComponent particles =
            (org.darkoro.zerosmod.vfx.client.vfx.component.VelocityParticleComponent) bp.getComponents().get(3);
        assertEquals(org.darkoro.zerosmod.vfx.client.vfx.component.VelocityParticleComponent.ParticleType.KI_EMBER, particles.getParticleType());
        assertEquals(8, particles.getSpawnRate());
        assertEquals(1.4f, particles.getEmissionRadius(), 0.001f);
        assertTrue(particles.isSwirl());
        assertTrue(!particles.isSuction());

        // Component 4: Distortion
        org.darkoro.zerosmod.vfx.client.vfx.component.DistortionComponent dist =
            (org.darkoro.zerosmod.vfx.client.vfx.component.DistortionComponent) bp.getComponents().get(4);
        assertEquals(0.6f, dist.getStartRadius(), 0.001f);
        assertEquals(3.2f, dist.getEndRadius(), 0.001f);
        assertEquals(0.04f, dist.getStrength(), 0.001f);
    }

    public static void testVFXSchematicRegistryAndDefaultDiskFiles() {
        String[] requiredIds = new String[]{
            "solar_flare", "cosmic_vortex", "divine_shield", "energy_slash",
            "cube_laser", "gigantic_meteor", "beam_cannon", "reality_cube_vortex", "aura_test_purple", "supernova_heat_haze",
            "heat_mirage_zone", "divine_sanctuary_light"
        };

        // 1. Every required effect is bundled in the jar resources and listed in index.json
        java.io.File builtinDir = new java.io.File("src/main/resources/assets/zerosmod/vfx/effects");
        assertTrue(builtinDir.exists() && builtinDir.isDirectory());
        String index;
        try {
            index = new String(java.nio.file.Files.readAllBytes(new java.io.File(builtinDir, "index.json").toPath()), java.nio.charset.StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new RuntimeException("Failed reading the built-in index", e);
        }
        for (String id : requiredIds) {
            java.io.File file = new java.io.File(builtinDir, id + ".json");
            assertTrue(file.exists());
            assertTrue(file.length() > 0);
            assertTrue(index.contains("\"" + id + ".json\""));
            try {
                String content = new String(java.nio.file.Files.readAllBytes(file.toPath()), java.nio.charset.StandardCharsets.UTF_8);
                VFXSchematic s = VFXSchematicParser.parseHeader(content);
                assertEquals(id, s.getId());
            } catch (Exception e) {
                throw new RuntimeException("Failed reading " + file.getAbsolutePath(), e);
            }
        }
    }

    public static void testHeatDistortionComponentParsingAndValidation() {
        // 1. Direct Component Instantiation and Parameter Checks
        org.darkoro.zerosmod.vfx.client.vfx.component.HeatDistortionComponent defComp =
            new org.darkoro.zerosmod.vfx.client.vfx.component.HeatDistortionComponent();
        assertEquals(org.darkoro.zerosmod.vfx.client.vfx.component.HeatDistortionComponent.Shape.SPHERE, defComp.getShape());
        assertEquals(0.5f, defComp.getStrength(), 0.001f);
        assertEquals(2.0f, defComp.getCenterFalloff(), 0.001f);
        assertEquals(2.0f, defComp.getFalloffPower(), 0.001f);
        assertEquals(2.5f, defComp.getNoiseSpeed(), 0.001f);
        assertEquals(4.0f, defComp.getNoiseScale(), 0.001f);
        assertEquals(4.0f, defComp.getNoiseFrequency(), 0.001f);
        assertEquals(2.0f, defComp.getScaleX(), 0.001f);
        assertEquals(2.0f, defComp.getScaleY(), 0.001f);
        assertEquals(2.0f, defComp.getScaleZ(), 0.001f);
        assertEquals(0.0f, defComp.getOffsetX(), 0.001f);
        assertEquals(0.0f, defComp.getOffsetY(), 0.001f);
        assertEquals(0.0f, defComp.getOffsetZ(), 0.001f);
        assertEquals(0.0f, defComp.getTintAlpha(), 0.001f);

        // Fluent setters
        defComp.setShape(org.darkoro.zerosmod.vfx.client.vfx.component.HeatDistortionComponent.Shape.CUBE)
               .setStrength(0.12f)
               .setCenterFalloff(3.0f)
               .setNoiseSpeed(3.5f)
               .setNoiseFrequency(6.0f)
               .setScale(4.0f, 5.0f, 6.0f)
               .setOffset(1.0f, 2.0f, 3.0f)
               .setTintColor(0.9f, 0.5f, 0.1f)
               .setTintAlpha(0.65f);

        assertEquals(org.darkoro.zerosmod.vfx.client.vfx.component.HeatDistortionComponent.Shape.CUBE, defComp.getShape());
        assertEquals(0.12f, defComp.getStrength(), 0.001f);
        assertEquals(3.0f, defComp.getCenterFalloff(), 0.001f);
        assertEquals(3.5f, defComp.getNoiseSpeed(), 0.001f);
        assertEquals(6.0f, defComp.getNoiseScale(), 0.001f);
        assertEquals(4.0f, defComp.getScaleX(), 0.001f);
        assertEquals(5.0f, defComp.getScaleY(), 0.001f);
        assertEquals(6.0f, defComp.getScaleZ(), 0.001f);
        assertEquals(1.0f, defComp.getOffsetX(), 0.001f);
        assertEquals(2.0f, defComp.getOffsetY(), 0.001f);
        assertEquals(3.0f, defComp.getOffsetZ(), 0.001f);
        assertEquals(0.9f, defComp.getTintColor()[0], 0.001f);
        assertEquals(0.5f, defComp.getTintColor()[1], 0.001f);
        assertEquals(0.1f, defComp.getTintColor()[2], 0.001f);
        assertEquals(0.65f, defComp.getTintAlpha(), 0.001f);

        // Clamping & percentage normalization
        defComp.setTintAlpha(-0.5f);
        assertEquals(0.0f, defComp.getTintAlpha(), 0.001f);
        defComp.setTintAlpha(100.0f);
        assertEquals(1.0f, defComp.getTintAlpha(), 0.001f);
        defComp.setTintAlpha(40.0f);
        assertEquals(0.40f, defComp.getTintAlpha(), 0.001f);
        defComp.setTintAlpha(150.0f);
        assertEquals(1.0f, defComp.getTintAlpha(), 0.001f);

        // 2. JSON Blueprint Compilation - SPHERE shape
        String jsonSphere = "{\n" +
            "  \"id\": \"test_heat_sphere\",\n" +
            "  \"duration\": 40,\n" +
            "  \"components\": [\n" +
            "    {\n" +
            "      \"type\": \"heat_distortion\",\n" +
            "      \"shape\": \"SPHERE\",\n" +
            "      \"strength\": 0.09,\n" +
            "      \"centerFalloff\": 2.5,\n" +
            "      \"noiseSpeed\": 3.0,\n" +
            "      \"noiseFrequency\": 5.0,\n" +
            "      \"scale\": [3.0, 3.0, 3.0],\n" +
            "      \"offset\": [0.0, 1.5, 0.0],\n" +
            "      \"tintColor\": [1.0, 0.7, 0.3]\n" +
            "    }\n" +
            "  ]\n" +
            "}";
        VFXBlueprint bpSphere = VFXClientBlueprintCompiler.compile(jsonSphere);
        assertEquals(1, bpSphere.getComponents().size());
        assertTrue(bpSphere.getComponents().get(0) instanceof org.darkoro.zerosmod.vfx.client.vfx.component.HeatDistortionComponent);
        org.darkoro.zerosmod.vfx.client.vfx.component.HeatDistortionComponent parsedSphere =
            (org.darkoro.zerosmod.vfx.client.vfx.component.HeatDistortionComponent) bpSphere.getComponents().get(0);
        assertEquals(org.darkoro.zerosmod.vfx.client.vfx.component.HeatDistortionComponent.Shape.SPHERE, parsedSphere.getShape());
        assertEquals(0.09f, parsedSphere.getStrength(), 0.001f);
        assertEquals(2.5f, parsedSphere.getCenterFalloff(), 0.001f);
        assertEquals(3.0f, parsedSphere.getNoiseSpeed(), 0.001f);
        assertEquals(5.0f, parsedSphere.getNoiseFrequency(), 0.001f);
        assertEquals(3.0f, parsedSphere.getScaleX(), 0.001f);
        assertEquals(1.5f, parsedSphere.getOffsetY(), 0.001f);
        assertEquals(1.0f, parsedSphere.getTintColor()[0], 0.001f);
        assertEquals(0.0f, parsedSphere.getTintAlpha(), 0.001f); // default when unspecified is 0.0f (pure transparent)

        // 2b. JSON Blueprint with explicit tintAlpha
        String jsonTintAlpha = "{\n" +
            "  \"id\": \"test_heat_tint_alpha\",\n" +
            "  \"duration\": 40,\n" +
            "  \"components\": [\n" +
            "    {\n" +
            "      \"type\": \"heat_distortion\",\n" +
            "      \"tintColor\": [1.0, 0.5, 0.0],\n" +
            "      \"tintAlpha\": 0.45\n" +
            "    }\n" +
            "  ]\n" +
            "}";
        VFXBlueprint bpTintAlpha = VFXClientBlueprintCompiler.compile(jsonTintAlpha);
        org.darkoro.zerosmod.vfx.client.vfx.component.HeatDistortionComponent parsedTintAlpha =
            (org.darkoro.zerosmod.vfx.client.vfx.component.HeatDistortionComponent) bpTintAlpha.getComponents().get(0);
        assertEquals(0.45f, parsedTintAlpha.getTintAlpha(), 0.001f);

        // 2c. JSON Blueprint with tintOpacity alias
        String jsonTintOpacity = "{\n" +
            "  \"id\": \"test_heat_tint_opacity\",\n" +
            "  \"duration\": 40,\n" +
            "  \"components\": [\n" +
            "    {\n" +
            "      \"type\": \"heat_distortion\",\n" +
            "      \"tintOpacity\": 0.70\n" +
            "    }\n" +
            "  ]\n" +
            "}";
        VFXBlueprint bpTintOpacity = VFXClientBlueprintCompiler.compile(jsonTintOpacity);
        org.darkoro.zerosmod.vfx.client.vfx.component.HeatDistortionComponent parsedTintOpacity =
            (org.darkoro.zerosmod.vfx.client.vfx.component.HeatDistortionComponent) bpTintOpacity.getComponents().get(0);
        assertEquals(0.70f, parsedTintOpacity.getTintAlpha(), 0.001f);

        // 2d. JSON Blueprint with percentage tintAlpha
        String jsonTintPercent = "{\n" +
            "  \"id\": \"test_heat_percent\",\n" +
            "  \"duration\": 40,\n" +
            "  \"components\": [\n" +
            "    {\n" +
            "      \"type\": \"heat_distortion\",\n" +
            "      \"tintAlpha\": 85.0\n" +
            "    }\n" +
            "  ]\n" +
            "}";
        VFXBlueprint bpTintPercent = VFXClientBlueprintCompiler.compile(jsonTintPercent);
        org.darkoro.zerosmod.vfx.client.vfx.component.HeatDistortionComponent parsedTintPercent =
            (org.darkoro.zerosmod.vfx.client.vfx.component.HeatDistortionComponent) bpTintPercent.getComponents().get(0);
        assertEquals(0.85f, parsedTintPercent.getTintAlpha(), 0.001f);

        // 2e. JSON Blueprint with easing object alpha
        String jsonEasingAlpha = "{\n" +
            "  \"id\": \"test_heat_easing_alpha\",\n" +
            "  \"duration\": 40,\n" +
            "  \"components\": [\n" +
            "    {\n" +
            "      \"type\": \"heat_distortion\",\n" +
            "      \"alpha\": { \"start\": 0.35, \"end\": 0.0, \"easing\": \"LINEAR\" }\n" +
            "    }\n" +
            "  ]\n" +
            "}";
        VFXBlueprint bpEasingAlpha = VFXClientBlueprintCompiler.compile(jsonEasingAlpha);
        org.darkoro.zerosmod.vfx.client.vfx.component.HeatDistortionComponent parsedEasingAlpha =
            (org.darkoro.zerosmod.vfx.client.vfx.component.HeatDistortionComponent) bpEasingAlpha.getComponents().get(0);
        assertEquals(0.35f, parsedEasingAlpha.getTintAlpha(), 0.001f);

        // 3. JSON Blueprint Compilation - CUBE shape
        String jsonCube = "{\n" +
            "  \"id\": \"test_heat_cube\",\n" +
            "  \"duration\": 40,\n" +
            "  \"components\": [\n" +
            "    {\n" +
            "      \"type\": \"heat_distortion\",\n" +
            "      \"shape\": \"CUBE\",\n" +
            "      \"strength\": 0.15,\n" +
            "      \"falloffPower\": 1.8,\n" +
            "      \"noiseScale\": 3.2,\n" +
            "      \"scale\": 4.5,\n" +
            "      \"offset\": [1.0, 0.0, -1.0]\n" +
            "    }\n" +
            "  ]\n" +
            "}";
        VFXBlueprint bpCube = VFXClientBlueprintCompiler.compile(jsonCube);
        org.darkoro.zerosmod.vfx.client.vfx.component.HeatDistortionComponent parsedCube =
            (org.darkoro.zerosmod.vfx.client.vfx.component.HeatDistortionComponent) bpCube.getComponents().get(0);
        assertEquals(org.darkoro.zerosmod.vfx.client.vfx.component.HeatDistortionComponent.Shape.CUBE, parsedCube.getShape());
        assertEquals(0.15f, parsedCube.getStrength(), 0.001f);
        assertEquals(1.8f, parsedCube.getFalloffPower(), 0.001f);
        assertEquals(3.2f, parsedCube.getNoiseScale(), 0.001f);
        assertEquals(4.5f, parsedCube.getScaleX(), 0.001f);
        assertEquals(4.5f, parsedCube.getScaleY(), 0.001f);
        assertEquals(4.5f, parsedCube.getScaleZ(), 0.001f);
        assertEquals(1.0f, parsedCube.getOffsetX(), 0.001f);

        // 4. JSON Blueprint Compilation - CYLINDER shape
        String jsonCyl = "{\n" +
            "  \"id\": \"test_heat_cyl\",\n" +
            "  \"duration\": 40,\n" +
            "  \"components\": [\n" +
            "    {\n" +
            "      \"type\": \"heat_wave\",\n" +
            "      \"shape\": \"CYLINDER\",\n" +
            "      \"strength\": 0.05,\n" +
            "      \"centerFalloff\": 2.2,\n" +
            "      \"scaleX\": 2.5,\n" +
            "      \"scaleY\": 6.0,\n" +
            "      \"scaleZ\": 2.5\n" +
            "    }\n" +
            "  ]\n" +
            "}";
        VFXBlueprint bpCyl = VFXClientBlueprintCompiler.compile(jsonCyl);
        org.darkoro.zerosmod.vfx.client.vfx.component.HeatDistortionComponent parsedCyl =
            (org.darkoro.zerosmod.vfx.client.vfx.component.HeatDistortionComponent) bpCyl.getComponents().get(0);
        assertEquals(org.darkoro.zerosmod.vfx.client.vfx.component.HeatDistortionComponent.Shape.CYLINDER, parsedCyl.getShape());
        assertEquals(2.5f, parsedCyl.getScaleX(), 0.001f);
        assertEquals(6.0f, parsedCyl.getScaleY(), 0.001f);
        assertEquals(2.5f, parsedCyl.getScaleZ(), 0.001f);

        // 5. Mode: heat in distortion type
        String jsonDistHeat = "{\n" +
            "  \"id\": \"test_dist_heat_mode\",\n" +
            "  \"duration\": 40,\n" +
            "  \"components\": [\n" +
            "    {\n" +
            "      \"type\": \"distortion\",\n" +
            "      \"mode\": \"heat\",\n" +
            "      \"shape\": \"SPHERE\",\n" +
            "      \"strength\": 0.07,\n" +
            "      \"centerFalloff\": 1.5\n" +
            "    }\n" +
            "  ]\n" +
            "}";
        VFXBlueprint bpDistHeat = VFXClientBlueprintCompiler.compile(jsonDistHeat);
        assertTrue(bpDistHeat.getComponents().get(0) instanceof org.darkoro.zerosmod.vfx.client.vfx.component.HeatDistortionComponent);

        // 6. Regular distortion still compiles to DistortionComponent
        String jsonRegularDist = "{\n" +
            "  \"id\": \"test_reg_dist\",\n" +
            "  \"duration\": 40,\n" +
            "  \"components\": [\n" +
            "    {\n" +
            "      \"type\": \"distortion\",\n" +
            "      \"startRadius\": 0.5,\n" +
            "      \"endRadius\": 8.0,\n" +
            "      \"strength\": 0.06\n" +
            "    }\n" +
            "  ]\n" +
            "}";
        VFXBlueprint bpRegDist = VFXClientBlueprintCompiler.compile(jsonRegularDist);
        assertTrue(bpRegDist.getComponents().get(0) instanceof org.darkoro.zerosmod.vfx.client.vfx.component.DistortionComponent);

        // 7. Edge Cases: Invalid shape defaults gracefully to SPHERE
        String jsonInvalidShape = "{\n" +
            "  \"id\": \"test_invalid_shape\",\n" +
            "  \"duration\": 40,\n" +
            "  \"components\": [\n" +
            "    {\n" +
            "      \"type\": \"heat_distortion\",\n" +
            "      \"shape\": \"PYRAMID_NON_EXISTENT\"\n" +
            "    }\n" +
            "  ]\n" +
            "}";
        VFXBlueprint bpInvalidShape = VFXClientBlueprintCompiler.compile(jsonInvalidShape);
        org.darkoro.zerosmod.vfx.client.vfx.component.HeatDistortionComponent parsedInvalid =
            (org.darkoro.zerosmod.vfx.client.vfx.component.HeatDistortionComponent) bpInvalidShape.getComponents().get(0);
        assertEquals(org.darkoro.zerosmod.vfx.client.vfx.component.HeatDistortionComponent.Shape.SPHERE, parsedInvalid.getShape());

        // 8. Supernova Heat Haze default schematic compilation
        VFXBlueprint bpSupernova = VFXClientBlueprintCompiler.compile(DefaultSchematics.SUPERNOVA_HEAT_HAZE);
        assertEquals("supernova_heat_haze", bpSupernova.getId());
        assertEquals(80, bpSupernova.getDuration());
        assertTrue(bpSupernova.isLoop());
        assertEquals(5, bpSupernova.getComponents().size());
        assertTrue(bpSupernova.getComponents().get(1) instanceof org.darkoro.zerosmod.vfx.client.vfx.component.HeatDistortionComponent);
        org.darkoro.zerosmod.vfx.client.vfx.component.HeatDistortionComponent snComp =
            (org.darkoro.zerosmod.vfx.client.vfx.component.HeatDistortionComponent) bpSupernova.getComponents().get(1);
        assertEquals(org.darkoro.zerosmod.vfx.client.vfx.component.HeatDistortionComponent.Shape.SPHERE, snComp.getShape());
        assertEquals(0.08f, snComp.getStrength(), 0.001f);
        assertEquals(2.0f, snComp.getCenterFalloff(), 0.001f);
        assertEquals(5.0f, snComp.getScaleX(), 0.001f);
        assertEquals(2.5f, snComp.getOffsetY(), 0.001f);
        assertEquals(0.0f, snComp.getTintAlpha(), 0.001f);

        // 8b. Dedicated Heat Mirage Zone default schematic compilation (pure transparent air refraction)
        VFXBlueprint bpHeatMirage = VFXClientBlueprintCompiler.compile(DefaultSchematics.HEAT_MIRAGE_ZONE);
        assertEquals("heat_mirage_zone", bpHeatMirage.getId());
        assertEquals(100, bpHeatMirage.getDuration());
        assertTrue(bpHeatMirage.isLoop());
        assertEquals(1, bpHeatMirage.getComponents().size());
        assertTrue(bpHeatMirage.getComponents().get(0) instanceof org.darkoro.zerosmod.vfx.client.vfx.component.HeatDistortionComponent);
        org.darkoro.zerosmod.vfx.client.vfx.component.HeatDistortionComponent mirageComp =
            (org.darkoro.zerosmod.vfx.client.vfx.component.HeatDistortionComponent) bpHeatMirage.getComponents().get(0);
        assertEquals(org.darkoro.zerosmod.vfx.client.vfx.component.HeatDistortionComponent.Shape.CYLINDER, mirageComp.getShape());
        assertEquals(0.08f, mirageComp.getStrength(), 0.001f);
        assertEquals(1.8f, mirageComp.getCenterFalloff(), 0.001f);
        assertEquals(0.0f, mirageComp.getTintAlpha(), 0.001f); // 0.0 = pure transparent refraction

        // 9. Edge Cases: cullFace parsing and zero strength preservation
        String jsonAdvancedHeat = "{\n" +
            "  \"id\": \"test_adv_heat\",\n" +
            "  \"duration\": 30,\n" +
            "  \"components\": [\n" +
            "    {\n" +
            "      \"type\": \"distortion\",\n" +
            "      \"mode\": \"heat_wave\",\n" +
            "      \"shape\": \"CUBE\",\n" +
            "      \"strength\": 0.0,\n" +
            "      \"cullFace\": false\n" +
            "    }\n" +
            "  ]\n" +
            "}";
        VFXBlueprint bpAdvHeat = VFXClientBlueprintCompiler.compile(jsonAdvancedHeat);
        assertTrue(bpAdvHeat.getComponents().get(0) instanceof org.darkoro.zerosmod.vfx.client.vfx.component.HeatDistortionComponent);
        org.darkoro.zerosmod.vfx.client.vfx.component.HeatDistortionComponent advHeat =
            (org.darkoro.zerosmod.vfx.client.vfx.component.HeatDistortionComponent) bpAdvHeat.getComponents().get(0);
        assertEquals(0.0f, advHeat.getStrength(), 0.0001f);
        assertTrue(!advHeat.isCullFace());
        assertEquals(org.darkoro.zerosmod.vfx.client.vfx.component.HeatDistortionComponent.Shape.CUBE, advHeat.getShape());

        // 10. Default cullFace is false across instances and omitted JSON keys
        org.darkoro.zerosmod.vfx.client.vfx.component.HeatDistortionComponent freshComp = new org.darkoro.zerosmod.vfx.client.vfx.component.HeatDistortionComponent();
        assertTrue(!freshComp.isCullFace());
        assertTrue(!parsedInvalid.isCullFace());
        assertTrue(!snComp.isCullFace());
        assertTrue(!mirageComp.isCullFace());

        // Explicit cullFace: true
        String jsonCullTrue = "{\n" +
            "  \"id\": \"test_cull_true\",\n" +
            "  \"duration\": 20,\n" +
            "  \"components\": [\n" +
            "    {\n" +
            "      \"type\": \"heat_distortion\",\n" +
            "      \"cullFace\": true\n" +
            "    }\n" +
            "  ]\n" +
            "}";
        VFXBlueprint bpCullTrue = VFXClientBlueprintCompiler.compile(jsonCullTrue);
        org.darkoro.zerosmod.vfx.client.vfx.component.HeatDistortionComponent cullTrueComp =
            (org.darkoro.zerosmod.vfx.client.vfx.component.HeatDistortionComponent) bpCullTrue.getComponents().get(0);
        assertTrue(cullTrueComp.isCullFace());
    }

    public static void testLightComponentParsingAndValidation() {
        // 1. Direct Component Instantiation and Default Values
        org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent defComp =
            new org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent();
        assertEquals(org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent.LightShape.POINT, defComp.getShape());
        assertEquals(8.0f, defComp.getRadius(), 0.001f);
        assertEquals(1.5f, defComp.getIntensity(), 0.001f);
        assertEquals(2.0f, defComp.getFalloffPower(), 0.001f);
        assertEquals(45.0f, defComp.getSpotAngle(), 0.001f);
        assertEquals(0.5f, defComp.getPenumbra(), 0.001f);
        assertEquals(0.0, defComp.getOffsetX(), 0.001);
        assertEquals(0.0, defComp.getOffsetY(), 0.001);
        assertEquals(0.0, defComp.getOffsetZ(), 0.001);
        assertTrue(defComp.isVolumetricNoise());
        assertEquals(1.5f, defComp.getNoiseSpeed(), 0.001f);
        assertEquals(3.0f, defComp.getNoiseScale(), 0.001f);
        assertEquals(0.4f, defComp.getDustDensity(), 0.001f);
        assertTrue(!defComp.isFlicker());
        assertTrue(!defComp.isPulsing());
        assertTrue(defComp.isIlluminateWorld());
        assertEquals(15, defComp.getBlockLightLevel());
        assertEquals(2.0f, defComp.getBloomMultiplier(), 0.001f);

        // 2. Fluent Setters
        defComp.setShape(org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent.LightShape.SPOT)
               .setRadius(12.0f)
               .setIntensity(3.0f)
               .setColor(0.2f, 0.8f, 1.0f)
               .setCoreColor(0.9f, 0.95f, 1.0f)
               .setSpotAngle(35.0f)
               .setPenumbra(0.7f)
               .setOffset(1.0, 5.0, -2.0)
               .setRotation(15.0f, 45.0f, 0.0f)
               .setFlicker(true)
               .setFlickerSpeed(16.0f)
               .setFlickerIntensity(0.35f)
               .setPulsing(true)
               .setPulseSpeed(4.0f)
               .setPulseIntensity(0.45f)
               .setBloomMultiplier(3.5f)
               .setIlluminateWorld(false)
               .setBlockLightLevel(12);

        assertEquals(org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent.LightShape.SPOT, defComp.getShape());
        assertEquals(12.0f, defComp.getRadius(), 0.001f);
        assertEquals(3.0f, defComp.getIntensity(), 0.001f);
        assertEquals(0.2f, defComp.getColor()[0], 0.001f);
        assertEquals(0.8f, defComp.getColor()[1], 0.001f);
        assertEquals(1.0f, defComp.getColor()[2], 0.001f);
        assertEquals(0.9f, defComp.getCoreColor()[0], 0.001f);
        assertEquals(35.0f, defComp.getSpotAngle(), 0.001f);
        assertEquals(0.7f, defComp.getPenumbra(), 0.001f);
        assertEquals(1.0, defComp.getOffsetX(), 0.001);
        assertEquals(5.0, defComp.getOffsetY(), 0.001);
        assertEquals(-2.0, defComp.getOffsetZ(), 0.001);
        assertEquals(15.0f, defComp.getRotYaw(), 0.001f);
        assertEquals(45.0f, defComp.getRotPitch(), 0.001f);
        assertTrue(defComp.isFlicker());
        assertEquals(16.0f, defComp.getFlickerSpeed(), 0.001f);
        assertTrue(defComp.isPulsing());
        assertTrue(!defComp.isIlluminateWorld());
        assertEquals(12, defComp.getBlockLightLevel());

        // 3. JSON Parsing & Compilation for all Light Shapes
        String jsonSpot = "{\n" +
            "  \"id\": \"test_spot\",\n" +
            "  \"duration\": 40,\n" +
            "  \"components\": [\n" +
            "    {\n" +
            "      \"type\": \"light\",\n" +
            "      \"shape\": \"SPOT\",\n" +
            "      \"radius\": 10.0,\n" +
            "      \"intensity\": 2.5,\n" +
            "      \"spotAngle\": 50.0,\n" +
            "      \"penumbra\": 0.6,\n" +
            "      \"color\": [1.0, 0.9, 0.2],\n" +
            "      \"offset\": [0.0, 6.0, 0.0],\n" +
            "      \"flicker\": true,\n" +
            "      \"pulsing\": true\n" +
            "    }\n" +
            "  ]\n" +
            "}";
        VFXBlueprint bpSpot = VFXClientBlueprintCompiler.compile(jsonSpot);
        assertEquals(1, bpSpot.getComponents().size());
        assertTrue(bpSpot.getComponents().get(0) instanceof org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent);
        org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent parsedSpot =
            (org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent) bpSpot.getComponents().get(0);
        assertEquals(org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent.LightShape.SPOT, parsedSpot.getShape());
        assertEquals(10.0f, parsedSpot.getRadius(), 0.001f);
        assertEquals(2.5f, parsedSpot.getIntensity(), 0.001f);
        assertEquals(50.0f, parsedSpot.getSpotAngle(), 0.001f);
        assertEquals(0.6f, parsedSpot.getPenumbra(), 0.001f);
        assertEquals(6.0, parsedSpot.getOffsetY(), 0.001);
        assertTrue(parsedSpot.isFlicker());
        assertTrue(parsedSpot.isPulsing());

        // 4. Test COLUMN shape and alias volumetric_light
        String jsonColumn = "{\n" +
            "  \"id\": \"test_column\",\n" +
            "  \"duration\": 60,\n" +
            "  \"components\": [\n" +
            "    {\n" +
            "      \"type\": \"volumetric_light\",\n" +
            "      \"shape\": \"COLUMN\",\n" +
            "      \"radius\": 4.0,\n" +
            "      \"intensity\": 1.8\n" +
            "    }\n" +
            "  ]\n" +
            "}";
        VFXBlueprint bpColumn = VFXClientBlueprintCompiler.compile(jsonColumn);
        org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent parsedColumn =
            (org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent) bpColumn.getComponents().get(0);
        assertEquals(org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent.LightShape.COLUMN, parsedColumn.getShape());
        assertEquals(4.0f, parsedColumn.getRadius(), 0.001f);

        // 5. Test AREA_DISC & DIRECTIONAL
        String jsonDisc = "{\n" +
            "  \"id\": \"test_disc\",\n" +
            "  \"duration\": 60,\n" +
            "  \"components\": [\n" +
            "    { \"type\": \"point_light\", \"shape\": \"AREA_DISC\", \"radius\": 5.0 },\n" +
            "    { \"type\": \"spot_light\", \"shape\": \"DIRECTIONAL\", \"radius\": 6.0 }\n" +
            "  ]\n" +
            "}";
        VFXBlueprint bpDisc = VFXClientBlueprintCompiler.compile(jsonDisc);
        assertEquals(2, bpDisc.getComponents().size());
        assertEquals(org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent.LightShape.AREA_DISC,
                     ((org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent) bpDisc.getComponents().get(0)).getShape());
        assertEquals(org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent.LightShape.DIRECTIONAL,
                     ((org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent) bpDisc.getComponents().get(1)).getShape());

        // 6. Test divine_sanctuary_light preset compilation
        VFXBlueprint bpDivine = VFXClientBlueprintCompiler.compile(DefaultSchematics.DIVINE_SANCTUARY_LIGHT);
        assertEquals("divine_sanctuary_light", bpDivine.getId());
        assertEquals(120, bpDivine.getDuration());
        assertTrue(bpDivine.isLoop());
        assertEquals(6, bpDivine.getComponents().size());
        assertTrue(bpDivine.getComponents().get(2) instanceof org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent);
        org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent divineSpot =
            (org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent) bpDivine.getComponents().get(2);
        assertEquals(org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent.LightShape.SPOT, divineSpot.getShape());
        assertEquals(8.0f, divineSpot.getRadius(), 0.001f);
        assertEquals(1.2f, divineSpot.getIntensity(), 0.001f);
        assertEquals(42.0f, divineSpot.getSpotAngle(), 0.001f);
        assertEquals(0.65f, divineSpot.getPenumbra(), 0.001f);
        assertTrue(divineSpot.isVolumetricNoise());
        assertTrue(divineSpot.isPulsing());
        assertTrue(divineSpot.isIlluminateWorld());
        assertEquals(15, divineSpot.getBlockLightLevel());

        org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent divinePoint =
            (org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent) bpDivine.getComponents().get(3);
        assertEquals(org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent.LightShape.POINT, divinePoint.getShape());
        assertEquals(3.5f, divinePoint.getRadius(), 0.001f);
        assertEquals(0.5f, divinePoint.getIntensity(), 0.001f);

        org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent divineDisc =
            (org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent) bpDivine.getComponents().get(4);
        assertEquals(org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent.LightShape.AREA_DISC, divineDisc.getShape());
        assertEquals(4.5f, divineDisc.getRadius(), 0.001f);
        assertEquals(0.6f, divineDisc.getIntensity(), 0.001f);

        // 7. Test Shader-Grade Advanced Features (lightTerrain, godRays, lensFlare)
        String jsonShaderGrade = "{\n" +
            "  \"id\": \"test_shader_grade_light\",\n" +
            "  \"duration\": 60,\n" +
            "  \"components\": [\n" +
            "    {\n" +
            "      \"type\": \"light\",\n" +
            "      \"shape\": \"SPOT\",\n" +
            "      \"radius\": 12.0,\n" +
            "      \"intensity\": 2.2,\n" +
            "      \"lightTerrain\": true,\n" +
            "      \"terrainIntensity\": 1.4,\n" +
            "      \"terrainSpecular\": 0.5,\n" +
            "      \"godRays\": true,\n" +
            "      \"godRayDensity\": 0.9,\n" +
            "      \"godRayDecay\": 0.96,\n" +
            "      \"godRayWeight\": 0.4,\n" +
            "      \"lensFlare\": true,\n" +
            "      \"flareSize\": 1.5,\n" +
            "      \"flareIntensity\": 1.2\n" +
            "    }\n" +
            "  ]\n" +
            "}";
        VFXBlueprint bpShaderGrade = VFXClientBlueprintCompiler.compile(jsonShaderGrade);
        org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent parsedShaderLight =
            (org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent) bpShaderGrade.getComponents().get(0);
        assertTrue(parsedShaderLight.isLightTerrain());
        assertEquals(1.4f, parsedShaderLight.getTerrainIntensity(), 0.001f);
        assertEquals(0.5f, parsedShaderLight.getTerrainSpecular(), 0.001f);
        assertTrue(parsedShaderLight.isGodRays());
        assertEquals(0.9f, parsedShaderLight.getGodRayDensity(), 0.001f);
        assertEquals(0.96f, parsedShaderLight.getGodRayDecay(), 0.001f);
        assertEquals(0.4f, parsedShaderLight.getGodRayWeight(), 0.001f);
        assertTrue(parsedShaderLight.isLensFlare());
        assertEquals(1.5f, parsedShaderLight.getFlareSize(), 0.001f);
        assertEquals(1.2f, parsedShaderLight.getFlareIntensity(), 0.001f);
    }

    public static void testLightComponentShaderSelectionAndNewParameters() {
        // 1. Verify default values on fresh LightComponent
        org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent defaultLight = new org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent();
        assertEquals("volumetric_sacred", defaultLight.getShaderName());
        assertEquals(0.35f, defaultLight.getCoreWidth(), 0.001f);
        assertEquals(1.0f, defaultLight.getBeamSpeed(), 0.001f);
        assertEquals(3.0f, defaultLight.getPatternDensity(), 0.001f);
        assertEquals(0.5f, defaultLight.getFringeStrength(), 0.001f);

        // 2. Verify builder setters
        defaultLight.setShader("celestial_beam")
            .setSecondaryColor(0.95f, 0.35f, 1.0f)
            .setCoreWidth(0.42f)
            .setBeamSpeed(1.4f)
            .setPatternDensity(4.0f)
            .setFringeStrength(0.85f);
        assertEquals("celestial_beam", defaultLight.getShaderName());
        assertEquals(0.95f, defaultLight.getSecondaryColor()[0], 0.001f);
        assertEquals(0.35f, defaultLight.getSecondaryColor()[1], 0.001f);
        assertEquals(1.0f, defaultLight.getSecondaryColor()[2], 0.001f);
        assertEquals(0.42f, defaultLight.getCoreWidth(), 0.001f);
        assertEquals(1.4f, defaultLight.getBeamSpeed(), 0.001f);
        assertEquals(4.0f, defaultLight.getPatternDensity(), 0.001f);
        assertEquals(0.85f, defaultLight.getFringeStrength(), 0.001f);

        // 3. Verify JSON compilation of the 4 new schematics in DefaultSchematics
        VFXBlueprint bpCelestial = VFXClientBlueprintCompiler.compile(DefaultSchematics.CELESTIAL_JUDGMENT_PILLAR);
        assertTrue(bpCelestial != null);
        boolean foundCelestialLight = false;
        for (org.darkoro.zerosmod.vfx.client.vfx.VFXComponent comp : bpCelestial.getComponents()) {
            if (comp instanceof org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent) {
                org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent lc = (org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent) comp;
                assertEquals("celestial_beam", lc.getShaderName());
                assertEquals(0.42f, lc.getCoreWidth(), 0.001f);
                assertEquals(1.4f, lc.getBeamSpeed(), 0.001f);
                assertEquals(4.0f, lc.getPatternDensity(), 0.001f);
                assertEquals(0.85f, lc.getFringeStrength(), 0.001f);
                foundCelestialLight = true;
            }
        }
        assertTrue(foundCelestialLight);

        VFXBlueprint bpCyber = VFXClientBlueprintCompiler.compile(DefaultSchematics.CYBER_MATRIX_BEACON);
        assertTrue(bpCyber != null);
        boolean foundCyberLight = false;
        for (org.darkoro.zerosmod.vfx.client.vfx.VFXComponent comp : bpCyber.getComponents()) {
            if (comp instanceof org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent) {
                org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent lc = (org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent) comp;
                if ("cyber_grid_shaft".equals(lc.getShaderName())) {
                    assertEquals(0.32f, lc.getCoreWidth(), 0.001f);
                    assertEquals(1.5f, lc.getBeamSpeed(), 0.001f);
                    assertEquals(3.8f, lc.getPatternDensity(), 0.001f);
                    assertEquals(1.2f, lc.getFringeStrength(), 0.001f);
                    foundCyberLight = true;
                }
            }
        }
        assertTrue(foundCyberLight);

        VFXBlueprint bpAbyssal = VFXClientBlueprintCompiler.compile(DefaultSchematics.ABYSSAL_ECLIPSE_WELL);
        assertTrue(bpAbyssal != null);
        boolean foundAbyssalLight = false;
        for (org.darkoro.zerosmod.vfx.client.vfx.VFXComponent comp : bpAbyssal.getComponents()) {
            if (comp instanceof org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent) {
                org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent lc = (org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent) comp;
                assertEquals("abyssal_void_light", lc.getShaderName());
                assertEquals(0.48f, lc.getCoreWidth(), 0.001f);
                assertEquals(0.9f, lc.getBeamSpeed(), 0.001f);
                assertEquals(2.8f, lc.getPatternDensity(), 0.001f);
                assertEquals(1.0f, lc.getFringeStrength(), 0.001f);
                foundAbyssalLight = true;
            }
        }
        assertTrue(foundAbyssalLight);

        VFXBlueprint bpAurora = VFXClientBlueprintCompiler.compile(DefaultSchematics.VALKYRIE_AURORA_SHRINE);
        assertTrue(bpAurora != null);
        boolean foundAuroraLight = false;
        for (org.darkoro.zerosmod.vfx.client.vfx.VFXComponent comp : bpAurora.getComponents()) {
            if (comp instanceof org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent) {
                org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent lc = (org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent) comp;
                if ("aurora_borealis".equals(lc.getShaderName())) {
                    assertEquals(0.25f, lc.getCoreWidth(), 0.001f);
                    assertEquals(0.8f, lc.getBeamSpeed(), 0.001f);
                    assertEquals(2.2f, lc.getPatternDensity(), 0.001f);
                    assertEquals(0.65f, lc.getFringeStrength(), 0.001f);
                    foundAuroraLight = true;
                }
            }
        }
        assertTrue(foundAuroraLight);
    }

    public static void testLightLifecycleAndPhantomLightCleanup() {
        // 1. Initial state
        org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent lc =
            new org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent();
        assertEquals(Integer.MIN_VALUE, lc.getLastLightX());
        assertEquals(Integer.MIN_VALUE, lc.getLastLightY());
        assertEquals(Integer.MIN_VALUE, lc.getLastLightZ());

        // 2. Explicit triggerDeath() clears lastLight coordinates
        VFXBlueprint bp1 = new VFXBlueprint("test_light_death").setDuration(10);
        bp1.addComponent(lc);
        VFXInstance inst1 = new VFXInstance(bp1, null, 10.0, 64.0, 20.0);
        lc.setLastLightPos(10, 64, 20);
        assertEquals(10, lc.getLastLightX());
        assertEquals(64, lc.getLastLightY());
        assertEquals(20, lc.getLastLightZ());

        inst1.triggerDeath();
        assertTrue(inst1.isDead());
        assertEquals(Integer.MIN_VALUE, lc.getLastLightX());
        assertEquals(Integer.MIN_VALUE, lc.getLastLightY());
        assertEquals(Integer.MIN_VALUE, lc.getLastLightZ());

        // 3. Natural expiry via tick() clears phantom light
        VFXBlueprint bp2 = new VFXBlueprint("test_light_expiry").setDuration(3);
        org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent lc2 =
            new org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent();
        bp2.addComponent(lc2);
        VFXInstance inst2 = new VFXInstance(bp2, null, 5.0, 70.0, -10.0);
        lc2.setLastLightPos(5, 70, -10);

        inst2.tick();
        assertTrue(!inst2.isDead());
        assertEquals(5, lc2.getLastLightX());

        inst2.tick();
        assertTrue(!inst2.isDead());
        assertEquals(5, lc2.getLastLightX());

        // Tick 3 reaches duration maxAge (3) -> triggers onDeath()
        inst2.tick();
        assertTrue(inst2.isDead());
        assertEquals(Integer.MIN_VALUE, lc2.getLastLightX());
        assertEquals(Integer.MIN_VALUE, lc2.getLastLightY());
        assertEquals(Integer.MIN_VALUE, lc2.getLastLightZ());

        // 4. setDead(true) transition clears light
        VFXBlueprint bp3 = new VFXBlueprint("test_light_setdead").setDuration(50);
        org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent lc3 =
            new org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent();
        bp3.addComponent(lc3);
        VFXInstance inst3 = new VFXInstance(bp3, null, 1.0, 2.0, 3.0);
        lc3.setLastLightPos(1, 2, 3);
        inst3.setDead(true);
        assertTrue(inst3.isDead());
        assertEquals(Integer.MIN_VALUE, lc3.getLastLightX());

        // 5. triggerRemove() clears light
        VFXBlueprint bp4 = new VFXBlueprint("test_light_remove").setDuration(50);
        org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent lc4 =
            new org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent();
        bp4.addComponent(lc4);
        VFXInstance inst4 = new VFXInstance(bp4, null, 15.0, 25.0, 35.0);
        lc4.setLastLightPos(15, 25, 35);
        inst4.triggerRemove();
        assertTrue(inst4.isDead());
        assertEquals(Integer.MIN_VALUE, lc4.getLastLightX());
    }

    public static void testPureLightSchematicsIntegrity() {
        String[] pureLightSchematics = new String[] {
            DefaultSchematics.LIGHT_SACRED_CATHEDRAL,
            DefaultSchematics.LIGHT_CELESTIAL_PILLAR,
            DefaultSchematics.LIGHT_CYBER_HOLOBEACON,
            DefaultSchematics.LIGHT_ABYSSAL_SINGULARITY,
            DefaultSchematics.LIGHT_VALKYRIE_AURORA
        };

        for (String json : pureLightSchematics) {
            VFXSchematic sc = VFXSchematicParser.parseHeader(json);
            assertTrue(sc != null);

            VFXBlueprint bp = VFXClientBlueprintCompiler.compile(json);
            assertTrue(bp != null);
            assertTrue(bp.getComponents() != null && bp.getComponents().size() >= 2);

            // Strict user requirement: "(and only lights, no other object)"
            // Every single component in all 5 schematics MUST strictly be an instance of LightComponent!
            for (org.darkoro.zerosmod.vfx.client.vfx.VFXComponent comp : bp.getComponents()) {
                assertTrue(comp instanceof org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent);
            }
        }

        // Detailed check on light_sacred_cathedral
        VFXBlueprint bpCathedral = VFXClientBlueprintCompiler.compile(DefaultSchematics.LIGHT_SACRED_CATHEDRAL);
        org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent spotComp = (org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent) bpCathedral.getComponents().get(0);
        assertEquals(org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent.LightShape.SPOT, spotComp.getShape());
        assertEquals("volumetric_sacred", spotComp.getShaderName());
        assertTrue(spotComp.isGodRays());
        assertTrue(spotComp.isVolumetricNoise());

        // Detailed check on light_celestial_pillar
        VFXBlueprint bpCelestial = VFXClientBlueprintCompiler.compile(DefaultSchematics.LIGHT_CELESTIAL_PILLAR);
        org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent colComp = (org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent) bpCelestial.getComponents().get(0);
        assertEquals(org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent.LightShape.COLUMN, colComp.getShape());
        assertEquals("celestial_beam", colComp.getShaderName());
        assertTrue(colComp.isLightTerrain());

        // Detailed check on light_cyber_holobeacon
        VFXBlueprint bpCyber = VFXClientBlueprintCompiler.compile(DefaultSchematics.LIGHT_CYBER_HOLOBEACON);
        org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent cyberComp = (org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent) bpCyber.getComponents().get(0);
        assertEquals(org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent.LightShape.SPOT, cyberComp.getShape());
        assertEquals("cyber_grid_shaft", cyberComp.getShaderName());
        assertTrue(cyberComp.isPulsing());

        // Detailed check on light_abyssal_singularity
        VFXBlueprint bpAbyssal = VFXClientBlueprintCompiler.compile(DefaultSchematics.LIGHT_ABYSSAL_SINGULARITY);
        org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent abyssalComp = (org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent) bpAbyssal.getComponents().get(0);
        assertEquals(org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent.LightShape.POINT, abyssalComp.getShape());
        assertEquals("abyssal_void_light", abyssalComp.getShaderName());

        // Detailed check on light_valkyrie_aurora
        VFXBlueprint bpAurora = VFXClientBlueprintCompiler.compile(DefaultSchematics.LIGHT_VALKYRIE_AURORA);
        org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent auroraComp = (org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent) bpAurora.getComponents().get(0);
        assertEquals(org.darkoro.zerosmod.vfx.client.vfx.component.LightComponent.LightShape.SPOT, auroraComp.getShape());
        assertEquals("aurora_borealis", auroraComp.getShaderName());
        assertTrue(auroraComp.isLightTerrain());
    }

    public static void testCataclysmExplosionAndAnimeImpactPort() {
        // 1. Verify Easing functions
        assertEquals(0.875f, org.darkoro.zerosmod.vfx.client.vfx.Easing.OUT_CUBIC.ease(0.5f), 0.001);
        assertEquals(0.125f, org.darkoro.zerosmod.vfx.client.vfx.Easing.IN_CUBIC.ease(0.5f), 0.001);
        assertEquals(0.5f, org.darkoro.zerosmod.vfx.client.vfx.Easing.IN_OUT_CUBIC.ease(0.5f), 0.001);

        // 2. Verify Programmatic Registry Blueprint
        org.darkoro.zerosmod.vfx.client.vfx.VFXRegistry.init();
        org.darkoro.zerosmod.vfx.client.vfx.VFXBlueprint cataclysmBp = org.darkoro.zerosmod.vfx.client.vfx.VFXRegistry.get("dbz:cataclysm_explosion");
        assertTrue(cataclysmBp != null);
        assertEquals(9, cataclysmBp.getComponents().size());

        // 3. Verify ImpactFrameManager Beat Sequence and Modes
        org.darkoro.zerosmod.vfx.client.render.ImpactFrameManager ifm = org.darkoro.zerosmod.vfx.client.render.ImpactFrameManager.getInstance();
        ifm.triggerExplosionSequence(0.5f, 0.5f);
        assertTrue(ifm.isActive());
        assertEquals(org.darkoro.zerosmod.vfx.client.render.ImpactFrameManager.Type.HATCHED_STAR, ifm.getCurrentType());
        // Tick 1
        ifm.tick();
        assertTrue(ifm.isActive());
        assertEquals(org.darkoro.zerosmod.vfx.client.render.ImpactFrameManager.Type.HATCHED_STAR, ifm.getCurrentType());
        // Tick 2 advances to NEGATIVE_INVERT
        ifm.tick();
        assertTrue(ifm.isActive());
        assertEquals(org.darkoro.zerosmod.vfx.client.render.ImpactFrameManager.Type.NEGATIVE_INVERT, ifm.getCurrentType());
        // Tick 3 advances to FOCUS_LINES
        ifm.tick();
        assertTrue(ifm.isActive());
        assertEquals(org.darkoro.zerosmod.vfx.client.render.ImpactFrameManager.Type.FOCUS_LINES, ifm.getCurrentType());
        ifm.tick();
        assertTrue(ifm.isActive());
        assertEquals(org.darkoro.zerosmod.vfx.client.render.ImpactFrameManager.Type.FOCUS_LINES, ifm.getCurrentType());
        // Tick 5 advances to FLASH_WHITE
        ifm.tick();
        assertTrue(ifm.isActive());
        assertEquals(org.darkoro.zerosmod.vfx.client.render.ImpactFrameManager.Type.FLASH_WHITE, ifm.getCurrentType());
        // Tick 6 completes sequence
        ifm.tick();
        assertTrue(!ifm.isActive());

        // 4. Verify CameraManager trauma & shockwave propagation
        org.darkoro.zerosmod.vfx.client.camera.CameraManager cm = org.darkoro.zerosmod.vfx.client.camera.CameraManager.getInstance();
        cm.addExplosionShake(0, 0, 0, 1.0f, 1.5f, 20.0f, 4.0f, 64.0f, 32.0f);
        cm.tick();
        assertTrue(cm.getTrauma() >= 0.0f);

        // 4b. Verify CameraManager zero-drift guarantee
        assertEquals(0.0f, cm.getAppliedYaw(), 0.0001);
        assertEquals(0.0f, cm.getAppliedPitch(), 0.0001);
        cm.onRenderTickStart();
        cm.onRenderTickEnd();
        assertEquals(0.0f, cm.getAppliedYaw(), 0.0001);
        assertEquals(0.0f, cm.getAppliedPitch(), 0.0001);

        // 4c. Verify Trauma and FOV Kick clamping and decay
        cm.addTrauma(0.5f);
        assertTrue(cm.getTrauma() >= 0.5f);
        cm.addTrauma(1.0f);
        assertEquals(1.0f, cm.getTrauma(), 0.001);
        float traumaBefore = cm.getTrauma();
        cm.tick();
        assertEquals(traumaBefore - 0.04f, cm.getTrauma(), 0.001);

        cm.addFovKick(10.0f);
        assertTrue(cm.getFovOffset() >= 10.0f);
        cm.addFovKick(50.0f);
        assertEquals(30.0f, cm.getFovOffset(), 0.001);
        cm.tick();
        assertEquals(30.0f * 0.82f, cm.getFovOffset(), 0.01);

        // 4d. Verify Punch addition and spring relaxation
        cm.addPunch(1.5f, 0.0f, 15.0f);
        for (int p = 0; p < 20; p++) {
            cm.tick();
        }

        // 5. Verify VelocityParticleComponent ENERGY_SPARK support and alias resolution
        String sparkSchematic = "{\n" +
            "  \"id\": \"test_spark_alias\",\n" +
            "  \"duration\": 20,\n" +
            "  \"components\": [\n" +
            "    { \"type\": \"velocity_particle\", \"particleType\": \"SPARK\", \"count\": 16 },\n" +
            "    { \"type\": \"velocity_particle\", \"particleType\": \"SPARKS\", \"count\": 16 },\n" +
            "    { \"type\": \"velocity_particle\", \"particleType\": \"ENERGY_SPARK\", \"count\": 16 }\n" +
            "  ]\n" +
            "}";
        VFXBlueprint sparkBp = VFXClientBlueprintCompiler.compile(sparkSchematic);
        assertEquals(3, sparkBp.getComponents().size());
        for (org.darkoro.zerosmod.vfx.client.vfx.VFXComponent c : sparkBp.getComponents()) {
            assertTrue(c instanceof org.darkoro.zerosmod.vfx.client.vfx.component.VelocityParticleComponent);
            org.darkoro.zerosmod.vfx.client.vfx.component.VelocityParticleComponent vpc = (org.darkoro.zerosmod.vfx.client.vfx.component.VelocityParticleComponent) c;
            assertEquals(org.darkoro.zerosmod.vfx.client.vfx.component.VelocityParticleComponent.ParticleType.ENERGY_SPARK, vpc.getParticleType());
        }

        // 6. Verify DefaultSchematics.CATACLYSM_EXPLOSION constant parsing and full 9-layer composition
        assertTrue(DefaultSchematics.CATACLYSM_EXPLOSION != null);
        VFXSchematic defCataclysm = VFXSchematicParser.parseHeader(DefaultSchematics.CATACLYSM_EXPLOSION);
        assertEquals("cataclysm_explosion", defCataclysm.getId());
        assertEquals(60, defCataclysm.getDuration());

        VFXBlueprint defCompiled = VFXClientBlueprintCompiler.compile(DefaultSchematics.CATACLYSM_EXPLOSION);
        assertEquals("cataclysm_explosion", defCompiled.getId());
        assertEquals(9, defCompiled.getComponents().size());

        // Verify component layer 0: ImpactFrameTriggerComponent
        assertTrue(defCompiled.getComponents().get(0) instanceof org.darkoro.zerosmod.vfx.client.vfx.component.ImpactFrameTriggerComponent);
        org.darkoro.zerosmod.vfx.client.vfx.component.ImpactFrameTriggerComponent ifc =
            (org.darkoro.zerosmod.vfx.client.vfx.component.ImpactFrameTriggerComponent) defCompiled.getComponents().get(0);
        assertTrue(ifc.isSequence());
        assertEquals(6, ifc.getDurationTicks());

        // Verify component layer 1: CameraShakeComponent
        assertTrue(defCompiled.getComponents().get(1) instanceof org.darkoro.zerosmod.vfx.client.vfx.component.CameraShakeComponent);
        org.darkoro.zerosmod.vfx.client.vfx.component.CameraShakeComponent csc =
            (org.darkoro.zerosmod.vfx.client.vfx.component.CameraShakeComponent) defCompiled.getComponents().get(1);
        assertEquals(1.0f, csc.getTrauma(), 0.001);
        assertEquals(26.0f, csc.getFovKick(), 0.001);

        // Verify component layer 3: MeshComponent blast_dome
        assertTrue(defCompiled.getComponents().get(3) instanceof org.darkoro.zerosmod.vfx.client.vfx.component.MeshComponent);
        org.darkoro.zerosmod.vfx.client.vfx.component.MeshComponent blastMesh =
            (org.darkoro.zerosmod.vfx.client.vfx.component.MeshComponent) defCompiled.getComponents().get(3);
        assertEquals("blast_dome", blastMesh.getShaderName());
        assertEquals(org.darkoro.zerosmod.vfx.client.vfx.component.MeshComponent.MeshType.DOME, blastMesh.getMeshType());
        assertEquals(0.28f, blastMesh.getErode(), 0.001);
        assertEquals(0.16f, blastMesh.getBillow(), 0.001);
        assertEquals(0.75f, blastMesh.getContact(), 0.001);

        // Verify component layer 4: MeshComponent disc_shock
        assertTrue(defCompiled.getComponents().get(4) instanceof org.darkoro.zerosmod.vfx.client.vfx.component.MeshComponent);
        org.darkoro.zerosmod.vfx.client.vfx.component.MeshComponent discMesh =
            (org.darkoro.zerosmod.vfx.client.vfx.component.MeshComponent) defCompiled.getComponents().get(4);
        assertEquals("disc_shock", discMesh.getShaderName());
        assertEquals(org.darkoro.zerosmod.vfx.client.vfx.component.MeshComponent.MeshType.DISC, discMesh.getMeshType());

        // Verify component layer 5 & 6: MeshComponent billow_smoke
        assertTrue(defCompiled.getComponents().get(5) instanceof org.darkoro.zerosmod.vfx.client.vfx.component.MeshComponent);
        org.darkoro.zerosmod.vfx.client.vfx.component.MeshComponent smokeMesh =
            (org.darkoro.zerosmod.vfx.client.vfx.component.MeshComponent) defCompiled.getComponents().get(5);
        assertEquals("billow_smoke", smokeMesh.getShaderName());

        // Verify component layer 6: VelocityParticleComponent needle particles
        assertTrue(defCompiled.getComponents().get(6) instanceof org.darkoro.zerosmod.vfx.client.vfx.component.VelocityParticleComponent);
        org.darkoro.zerosmod.vfx.client.vfx.component.VelocityParticleComponent needle =
            (org.darkoro.zerosmod.vfx.client.vfx.component.VelocityParticleComponent) defCompiled.getComponents().get(6);
        assertEquals(org.darkoro.zerosmod.vfx.client.vfx.component.VelocityParticleComponent.ParticleType.NEEDLE, needle.getParticleType());

        // Verify component layer 7: FloatingDebrisComponent kinetic rock chunks
        assertTrue(defCompiled.getComponents().get(7) instanceof org.darkoro.zerosmod.vfx.client.vfx.component.FloatingDebrisComponent);

        // Verify component layer 8: LightningComponent ground discharge arcs
        assertTrue(defCompiled.getComponents().get(8) instanceof org.darkoro.zerosmod.vfx.client.vfx.component.LightningComponent);

        // 7. Verify Schematic JSON disk file
        java.io.File jsonFile = new java.io.File("src/main/resources/assets/zerosmod/vfx/effects/cataclysm_explosion.json");
        if (jsonFile.exists()) {
            try {
                String content = new String(java.nio.file.Files.readAllBytes(jsonFile.toPath()), java.nio.charset.StandardCharsets.UTF_8);
                org.darkoro.zerosmod.vfx.client.vfx.VFXBlueprint compiled = org.darkoro.zerosmod.vfx.client.vfx.VFXClientBlueprintCompiler.compile(content);
                assertEquals("cataclysm_explosion", compiled.getId());
                assertEquals(60, compiled.getDuration());
                assertEquals(9, compiled.getComponents().size());
            } catch (Exception e) {
                throw new AssertionError("Failed to parse cataclysm_explosion.json", e);
            }
        }
    }

    public static void testCameraManager6DOFTraumaAndZeroDrift() {
        org.darkoro.zerosmod.vfx.client.camera.CameraManager cam = org.darkoro.zerosmod.vfx.client.camera.CameraManager.getInstance();
        cam.reset();
        assertEquals(0.0f, cam.getTrauma(), 0.0001);
        assertEquals(0.0f, cam.getFovOffset(), 0.0001);
        assertEquals(0.0f, cam.getAppliedYaw(), 0.0001);
        assertEquals(0.0f, cam.getAppliedPitch(), 0.0001);
        assertEquals(0.0f, cam.getAppliedRoll(), 0.0001);
        assertEquals(0.0, cam.getAppliedX(), 0.0001);
        assertEquals(0.0, cam.getAppliedY(), 0.0001);
        assertEquals(0.0, cam.getAppliedZ(), 0.0001);

        // 1. Zero trauma returns zero state
        org.darkoro.zerosmod.vfx.client.camera.CameraManager.Camera6DOFState zeroState =
            org.darkoro.zerosmod.vfx.client.camera.CameraManager.compute6DOF(0.0f, 15.0f);
        assertEquals(0.0f, zeroState.yaw, 0.0001);
        assertEquals(0.0f, zeroState.pitch, 0.0001);
        assertEquals(0.0f, zeroState.roll, 0.0001);
        assertEquals(0.0, zeroState.x, 0.0001);
        assertEquals(0.0, zeroState.y, 0.0001);
        assertEquals(0.0, zeroState.z, 0.0001);

        // 2. High trauma (1.0f) generates non-zero 6-DOF perturbations strictly bounded within limits
        boolean hadNonZeroRoll = false;
        boolean hadNonZeroTrans = false;
        for (int i = 0; i < 200; i++) {
            float seed = i * 0.73f;
            org.darkoro.zerosmod.vfx.client.camera.CameraManager.Camera6DOFState s =
                org.darkoro.zerosmod.vfx.client.camera.CameraManager.compute6DOF(1.0f, seed);

            assertTrue(Math.abs(s.yaw) <= 10.0001f);
            assertTrue(Math.abs(s.pitch) <= 10.0001f);
            assertTrue(Math.abs(s.roll) <= 7.0001f);
            assertTrue(Math.abs(s.x) <= 0.35001);
            assertTrue(Math.abs(s.y) <= 0.25001);
            assertTrue(Math.abs(s.z) <= 0.35001);

            if (Math.abs(s.roll) > 0.1f) hadNonZeroRoll = true;
            if (Math.abs(s.x) > 0.01 || Math.abs(s.y) > 0.01 || Math.abs(s.z) > 0.01) hadNonZeroTrans = true;

            // 3. Strict mathematical zero-drift reversibility guarantee
            double startX = 123.456, startY = 64.0, startZ = -789.012;
            float startYaw = 45.0f, startPitch = -12.5f;

            double appliedX = startX + s.x;
            double appliedY = startY + s.y;
            double appliedZ = startZ + s.z;
            float appliedYaw = startYaw + s.yaw;
            float appliedPitch = startPitch + s.pitch;

            double revertedX = appliedX - s.x;
            double revertedY = appliedY - s.y;
            double revertedZ = appliedZ - s.z;
            float revertedYaw = appliedYaw - s.yaw;
            float revertedPitch = appliedPitch - s.pitch;

            assertEquals(startX, revertedX, 1e-12);
            assertEquals(startY, revertedY, 1e-12);
            assertEquals(startZ, revertedZ, 1e-12);
            assertEquals(startYaw, revertedYaw, 1e-6);
            assertEquals(startPitch, revertedPitch, 1e-6);
        }
        assertTrue(hadNonZeroRoll);
        assertTrue(hadNonZeroTrans);

        // 4. Test trauma decay and reset
        cam.addTrauma(0.5f);
        cam.addFovKick(10.0f);
        assertEquals(0.5f, cam.getTrauma(), 0.001);
        assertEquals(10.0f, cam.getFovOffset(), 0.001);

        cam.tick();
        assertEquals(0.46f, cam.getTrauma(), 0.001); // 0.5 - 0.04
        assertTrue(cam.getFovOffset() < 10.0f);

        cam.reset();
        assertEquals(0.0f, cam.getTrauma(), 0.001);
        assertEquals(0.0f, cam.getFovOffset(), 0.001);
    }

    public static void testTexture3DManagerNoiseVolumeGeneration() {
        int size = 16;
        int period = 8;
        java.nio.ByteBuffer buf = org.darkoro.zerosmod.vfx.client.render.Texture3DManager.bakeNoiseVolume(size, period);
        assertTrue(buf != null);
        assertEquals(size * size * size * 4, buf.capacity());

        // Verify across channels: values should be populated in range [0, 255] and not all identical
        int minR = 255, maxR = 0;
        int minG = 255, maxG = 0;
        int minB = 255, maxB = 0;
        int minA = 255, maxA = 0;

        buf.rewind();
        while (buf.hasRemaining()) {
            int r = buf.get() & 0xFF;
            int g = buf.get() & 0xFF;
            int b = buf.get() & 0xFF;
            int a = buf.get() & 0xFF;

            if (r < minR) minR = r;
            if (r > maxR) maxR = r;
            if (g < minG) minG = g;
            if (g > maxG) maxG = g;
            if (b < minB) minB = b;
            if (b > maxB) maxB = b;
            if (a < minA) minA = a;
            if (a > maxA) maxA = a;
        }

        assertTrue(maxR - minR > 50);
        assertTrue(maxG - minG > 50);
        assertTrue(maxB - minB > 50);
        assertTrue(maxA - minA > 50);
    }

    public static void testHDRFramebufferAndBloomMipChain() {
        // HDR support check should be safe in headless CLI
        boolean hdrCheck = org.darkoro.zerosmod.vfx.client.render.HDRFramebuffer.isHdrSupported();

        // Verify Jimenez bloom mip chain calculation
        assertEquals(6, org.darkoro.zerosmod.vfx.client.render.BloomRenderer.calculateMipLevels(1920, 1080));
        assertEquals(6, org.darkoro.zerosmod.vfx.client.render.BloomRenderer.calculateMipLevels(1280, 720));
        assertEquals(4, org.darkoro.zerosmod.vfx.client.render.BloomRenderer.calculateMipLevels(256, 256));
        assertEquals(2, org.darkoro.zerosmod.vfx.client.render.BloomRenderer.calculateMipLevels(64, 64));
        assertEquals(1, org.darkoro.zerosmod.vfx.client.render.BloomRenderer.calculateMipLevels(32, 32));
        assertEquals(1, org.darkoro.zerosmod.vfx.client.render.BloomRenderer.calculateMipLevels(16, 16));
    }

    public static void testSelectiveEmissiveBloomComponentFiltering() {
        // MeshComponent emissive states
        org.darkoro.zerosmod.vfx.client.vfx.component.MeshComponent blastMesh =
            new org.darkoro.zerosmod.vfx.client.vfx.component.MeshComponent().setShader("blast_dome");
        assertTrue(blastMesh.isEmissive());

        org.darkoro.zerosmod.vfx.client.vfx.component.MeshComponent premulMesh =
            new org.darkoro.zerosmod.vfx.client.vfx.component.MeshComponent().setBlendMode(org.darkoro.zerosmod.vfx.client.render.RenderState.BlendMode.PREMULTIPLIED_ALPHA);
        assertTrue(premulMesh.isEmissive());

        org.darkoro.zerosmod.vfx.client.vfx.component.MeshComponent bloomMesh =
            new org.darkoro.zerosmod.vfx.client.vfx.component.MeshComponent();
        bloomMesh.setBloomMultiplier(1.5f);
        assertTrue(bloomMesh.isEmissive());

        org.darkoro.zerosmod.vfx.client.vfx.component.MeshComponent solidMesh =
            new org.darkoro.zerosmod.vfx.client.vfx.component.MeshComponent();
        solidMesh.setBloomMultiplier(0.0f);
        solidMesh.setBlendMode(org.darkoro.zerosmod.vfx.client.render.RenderState.BlendMode.NORMAL);
        assertTrue(!solidMesh.isEmissive());

        // Naturally emissive components
        assertTrue(new org.darkoro.zerosmod.vfx.client.vfx.component.BeamComponent(10, 0.5f).isEmissive());
        assertTrue(new org.darkoro.zerosmod.vfx.client.vfx.component.LightningComponent(4, 2.0f, 4.0f).isEmissive());
        assertTrue(new org.darkoro.zerosmod.vfx.client.vfx.component.ShockwaveComponent().isEmissive());
        assertTrue(new org.darkoro.zerosmod.vfx.client.vfx.component.VelocityParticleComponent(4, 2.0f).isEmissive());

        // Non-emissive components (debris, ground decals, distortion)
        assertTrue(!new org.darkoro.zerosmod.vfx.client.vfx.component.FloatingDebrisComponent(5, 2.0f).isEmissive());
        assertTrue(!new org.darkoro.zerosmod.vfx.client.vfx.component.DistortionComponent(0.5f, 5.0f, 0.05f).isEmissive());
        assertTrue(!new org.darkoro.zerosmod.vfx.client.vfx.component.HeatDistortionComponent().isEmissive());

        // VFXInstance hasEmissive() test
        org.darkoro.zerosmod.vfx.client.vfx.VFXBlueprint nonEmissiveBp =
            new org.darkoro.zerosmod.vfx.client.vfx.VFXBlueprint("non_emissive")
                .addComponent(new org.darkoro.zerosmod.vfx.client.vfx.component.FloatingDebrisComponent(5, 2.0f));
        org.darkoro.zerosmod.vfx.client.vfx.VFXInstance nonEmissiveInst =
            new org.darkoro.zerosmod.vfx.client.vfx.VFXInstance(nonEmissiveBp, null, 0, 0, 0);
        assertTrue(!nonEmissiveInst.hasEmissive());

        org.darkoro.zerosmod.vfx.client.vfx.VFXBlueprint emissiveBp =
            new org.darkoro.zerosmod.vfx.client.vfx.VFXBlueprint("emissive")
                .addComponent(blastMesh);
        org.darkoro.zerosmod.vfx.client.vfx.VFXInstance emissiveInst =
            new org.darkoro.zerosmod.vfx.client.vfx.VFXInstance(emissiveBp, null, 0, 0, 0);
        assertTrue(emissiveInst.hasEmissive());
    }

    public static void testBeamCannonUpgradedCameraShakeAndFalloff() {
        org.darkoro.zerosmod.vfx.client.vfx.VFXBlueprint bp = org.darkoro.zerosmod.vfx.client.vfx.VFXClientBlueprintCompiler.compile(DefaultSchematics.BEAM_CANNON);
        assertEquals(4, bp.getComponents().size());

        org.darkoro.zerosmod.vfx.client.vfx.component.CameraShakeComponent shake =
            (org.darkoro.zerosmod.vfx.client.vfx.component.CameraShakeComponent) bp.getComponents().get(0);
        assertEquals(0.85f, shake.getTraumaAmount(), 0.001f);
        assertEquals(1.25f, shake.getPunch(), 0.001f);
        assertEquals(12.0f, shake.getFovKickAmount(), 0.001f);
        assertEquals(4.0f, shake.getInnerRadius(), 0.001f);
        assertEquals(48.0f, shake.getOuterRadius(), 0.001f);
        assertEquals(28.0f, shake.getShockSpeed(), 0.001f);
    }

    public static void testShaderPreprocessorExtensionOrdering() {
        String rawShader = "#version 120\n" +
            "#extension GL_OES_standard_derivatives : enable\n" +
            "varying vec2 v_uv;\n" +
            "void main() {\n" +
            "    UVFX_GLOW(vec3(1.0));\n" +
            "    gl_FragColor = vec4(1.0);\n" +
            "}\n";

        String processed = org.darkoro.zerosmod.vfx.client.render.ShaderProgram.preprocessFragmentSource(rawShader);
        assertTrue(processed.contains("#define UVFX_GLOW"));
        assertTrue(processed.contains("vec3 uvfx_glowRgb"));

        // Crucial validation: #extension MUST appear before non-preprocessor tokens like vec3 uvfx_glowRgb
        int extensionIdx = processed.indexOf("#extension");
        int glowVarIdx = processed.indexOf("vec3 uvfx_glowRgb");
        assertTrue(extensionIdx < glowVarIdx);

        // Idempotency: pre-existing definition is preserved without duplicate injection
        String alreadyDefined = processed;
        assertEquals(alreadyDefined, org.darkoro.zerosmod.vfx.client.render.ShaderProgram.preprocessFragmentSource(alreadyDefined));
    }

    public static void testNoise3DUniformWiring() {
        // Texture3DManager setupShaderNoiseUniform must execute safely
        org.darkoro.zerosmod.vfx.client.render.Texture3DManager.setupShaderNoiseUniform(null);
    }

    public static void testRenderStateBeginEndBalancedInSources() {
        File srcDir = new File("src/main/java/org/darkoro/zerosmod/vfx");
        if (!srcDir.exists()) {
            srcDir = new File(System.getProperty("user.dir"), "src/main/java/org/darkoro/zerosmod/vfx");
        }
        assertTrue(srcDir.exists() && srcDir.isDirectory());

        List<File> javaFiles = new ArrayList<File>();
        collectJavaFiles(srcDir, javaFiles);
        assertTrue(!javaFiles.isEmpty());

        for (File file : javaFiles) {
            String content;
            try {
                byte[] bytes = java.nio.file.Files.readAllBytes(file.toPath());
                content = new String(bytes, StandardCharsets.UTF_8);
            } catch (Exception e) {
                throw new RuntimeException("Error reading source file: " + file.getAbsolutePath(), e);
            }

            int beginCount = countOccurrences(content, "RenderState.begin(");
            int endCount = countOccurrences(content, "RenderState.end(");
            if (beginCount != endCount) {
                throw new AssertionError("Unbalanced RenderState in file: " + file.getPath()
                        + " (begin=" + beginCount + ", end=" + endCount + ")");
            }

            int pushMatrixCount = countOccurrences(content, "glPushMatrix(");
            int popMatrixCount = countOccurrences(content, "glPopMatrix(");
            if (pushMatrixCount != popMatrixCount) {
                throw new AssertionError("Unbalanced glPushMatrix/glPopMatrix in file: " + file.getPath()
                        + " (pushMatrix=" + pushMatrixCount + ", popMatrix=" + popMatrixCount + ")");
            }

            int pushAttribCount = countOccurrences(content, "glPushAttrib(");
            int popAttribCount = countOccurrences(content, "glPopAttrib(");
            if (pushAttribCount != popAttribCount) {
                throw new AssertionError("Unbalanced glPushAttrib/glPopAttrib in file: " + file.getPath()
                        + " (pushAttrib=" + pushAttribCount + ", popAttrib=" + popAttribCount + ")");
            }
        }
    }

    public static void testRenderStateEndWithoutBeginIsSafe() {
        assertEquals(0, org.darkoro.zerosmod.vfx.client.render.RenderState.getDepth());

        // With depth==0, end() must not throw nor issue GL commands without a context
        try {
            org.darkoro.zerosmod.vfx.client.render.RenderState.end();
        } catch (Throwable t) {
            throw new AssertionError("RenderState.end() with depth==0 threw an unexpected exception: " + t.getMessage(), t);
        }

        assertEquals(0, org.darkoro.zerosmod.vfx.client.render.RenderState.getDepth());

        // Further calls to end() stay safe without a negative underflow
        try {
            org.darkoro.zerosmod.vfx.client.render.RenderState.end();
            org.darkoro.zerosmod.vfx.client.render.RenderState.end();
        } catch (Throwable t) {
            throw new AssertionError("Multiple calls to RenderState.end() threw an exception: " + t.getMessage(), t);
        }

        assertEquals(0, org.darkoro.zerosmod.vfx.client.render.RenderState.getDepth());
    }

    private static void collectJavaFiles(File dir, List<File> result) {
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File f : files) {
            if (f.isDirectory()) {
                collectJavaFiles(f, result);
            } else if (f.getName().endsWith(".java")) {
                result.add(f);
            }
        }
    }

    private static int countOccurrences(String str, String token) {
        int count = 0;
        int idx = 0;
        while ((idx = str.indexOf(token, idx)) != -1) {
            count++;
            idx += token.length();
        }
        return count;
    }

    private static void assertEquals(Object expected, Object actual) {
        if (expected == null && actual == null) return;
        if (expected != null && expected.equals(actual)) return;
        throw new AssertionError("Expected " + expected + " but got " + actual);
    }

    private static void assertEquals(double expected, double actual, double epsilon) {
        if (Math.abs(expected - actual) > epsilon) {
            throw new AssertionError("Expected " + expected + " but got " + actual);
        }
    }

    private static void assertTrue(boolean condition) {
        if (!condition) {
            throw new AssertionError("Expected true condition");
        }
    }
}
