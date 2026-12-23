package org.darkoro.zerosmod.vfx.test;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import org.darkoro.zerosmod.config.ClientVFXConfig;
import org.darkoro.zerosmod.vfx.api.VFXInstanceHandle;
import org.darkoro.zerosmod.vfx.client.VFXSettings;
import org.darkoro.zerosmod.vfx.client.camera.CameraManager;
import org.darkoro.zerosmod.vfx.client.vfx.VFXBlueprint;
import org.darkoro.zerosmod.vfx.client.vfx.VFXClientBlueprintCompiler;
import org.darkoro.zerosmod.vfx.client.vfx.VFXDiagnostics;
import org.darkoro.zerosmod.vfx.client.vfx.VFXManager;
import org.darkoro.zerosmod.vfx.client.vfx.VFXRegistry;
import org.darkoro.zerosmod.vfx.network.PacketVFXSchematicSync;
import org.darkoro.zerosmod.vfx.schematic.VFXEffectSources;
import org.darkoro.zerosmod.vfx.schematic.VFXSchematic;
import org.darkoro.zerosmod.vfx.schematic.VFXSchematicRegistry;

/**
 * Checks of the ZeroSMod integration (bundled effects, overrides, sync, parameters, settings).
 * Run after {@link EngineEvolutionTest}; no OpenGL context or running game required.
 */
public final class VFXIntegrationTest {

  private static final String BUILTIN_DIR = "src/main/resources/assets/zerosmod/vfx/effects";
  private static final List<String> passed = new ArrayList<String>();

  private VFXIntegrationTest() {}

  public static int runAll() {
    passed.clear();
    run("builtinIndexListsEveryEffectFile", VFXIntegrationTest::builtinIndexListsEveryEffectFile);
    run("builtinEffectsLoadFromClassPathAndCompile", VFXIntegrationTest::builtinEffectsLoadFromClassPathAndCompile);
    run("serverFilesOverrideAndExtendBuiltins", VFXIntegrationTest::serverFilesOverrideAndExtendBuiltins);
    run("brokenFilesAreReportedNotFatal", VFXIntegrationTest::brokenFilesAreReportedNotFatal);
    run("fullSyncStartsWithResetAndSkipsCodedPresets", VFXIntegrationTest::fullSyncStartsWithResetAndSkipsCodedPresets);
    run("schematicSyncPacketRoundTrip", VFXIntegrationTest::schematicSyncPacketRoundTrip);
    run("parameterVariantsAreStableAndResolved", VFXIntegrationTest::parameterVariantsAreStableAndResolved);
    run("scriptValuesConvertToJson", VFXIntegrationTest::scriptValuesConvertToJson);
    run("clientServerLayerOverridesBundled", VFXIntegrationTest::clientServerLayerOverridesBundled);
    run("shaderLocationsPointToZerosmodAssets", VFXIntegrationTest::shaderLocationsPointToZerosmodAssets);
    run("cameraShakeSwitchDisablesShake", VFXIntegrationTest::cameraShakeSwitchDisablesShake);
    run("clientConfigFileIsWrittenAndRead", VFXIntegrationTest::clientConfigFileIsWrittenAndRead);
    run("idleManagerHasNoActiveInstances", VFXIntegrationTest::idleManagerHasNoActiveInstances);
    return passed.size();
  }

  static void builtinIndexListsEveryEffectFile() throws Exception {
    File dir = new File(BUILTIN_DIR);
    TreeSet<String> files = new TreeSet<String>();
    collectEffectFiles(dir, "", files);
    check(!files.isEmpty(), "bundled effects present");
    JsonArray index = new JsonParser().parse(read(new File(dir, VFXEffectSources.INDEX_FILE))).getAsJsonArray();
    TreeSet<String> listed = new TreeSet<String>();
    index.forEach(e -> listed.add(e.getAsString()));
    check(listed.equals(files), "index.json must list exactly the bundled files: index=" + listed + " files=" + files);
  }

  /** Effect files of a folder and its subfolders, as index paths ("dbc/ball.json"). */
  private static void collectEffectFiles(File dir, String prefix, TreeSet<String> out) {
    File[] children = dir.listFiles();
    if (children == null) return;
    for (File f : children) {
      if (f.isDirectory()) {
        collectEffectFiles(f, prefix + f.getName() + "/", out);
      } else if (f.getName().endsWith(".json") && !(prefix.isEmpty() && f.getName().equals(VFXEffectSources.INDEX_FILE))) {
        out.add(prefix + f.getName());
      }
    }
  }

  static void builtinEffectsLoadFromClassPathAndCompile() {
    VFXDiagnostics.clear();
    List<VFXEffectSources.Source> sources = VFXEffectSources.builtin();
    TreeSet<String> files = new TreeSet<String>();
    collectEffectFiles(new File(BUILTIN_DIR), "", files);
    check(sources.size() == files.size(), "every bundled file found on the class path");
    VFXSchematicRegistry registry = new VFXSchematicRegistry();
    int loaded = registry.load(sources);
    check(loaded == sources.size(), "every bundled effect resolves: " + VFXDiagnostics.getIssues());
    for (Map.Entry<String, String> e : registry.jsonById().entrySet()) {
      VFXBlueprint bp = VFXClientBlueprintCompiler.compile(e.getValue());
      check(!bp.getComponents().isEmpty(), e.getKey() + " has components");
    }
    for (String issue : VFXDiagnostics.getIssues()) {
      check(!issue.startsWith("[ERROR]"), "no load errors in bundled effects: " + issue);
    }
  }

  static void serverFilesOverrideAndExtendBuiltins() throws Exception {
    File dir = Files.createTempDirectory("zerosmod-vfx-test").toFile();
    try {
      write(new File(dir, "solar_flare.json"), "{\"id\":\"solar_flare\",\"duration\":7,\"components\":[]}");
      write(new File(dir, "my_big_flare.json"),
          "{\"id\":\"my_big_flare\",\"extends\":\"cosmic_vortex\",\"duration\":99}");
      List<VFXEffectSources.Source> sources = new ArrayList<VFXEffectSources.Source>(VFXEffectSources.builtin());
      sources.addAll(VFXEffectSources.fromDirectory(dir));
      VFXSchematicRegistry registry = new VFXSchematicRegistry();
      registry.load(sources);
      check(registry.get("solar_flare").getDuration() == 7, "a server file replaces the built-in with the same id");
      VFXSchematic extended = registry.get("my_big_flare");
      check(extended != null && extended.getDuration() == 99, "server effects can extend built-ins");
      check(VFXClientBlueprintCompiler.compile(extended.getJsonSource()).getComponents().size()
          == VFXClientBlueprintCompiler.compile(registry.get("cosmic_vortex").getJsonSource()).getComponents().size(),
          "inherited components");
      check(registry.has("dbz:hakai_ball"), "Java presets stay spawnable");
    } finally {
      for (File f : dir.listFiles()) {
        f.delete();
      }
      dir.delete();
    }
  }

  static void brokenFilesAreReportedNotFatal() throws Exception {
    File dir = Files.createTempDirectory("zerosmod-vfx-test").toFile();
    try {
      write(new File(dir, "a_broken.json"), "{ \"id\": \"broken\", ");
      write(new File(dir, "b_missing_base.json"), "{\"id\":\"orphan\",\"extends\":\"does_not_exist\"}");
      write(new File(dir, "c_good.json"), "﻿{\"id\":\"good\",\"duration\":5,\"components\":[]}");
      VFXDiagnostics.clear();
      VFXSchematicRegistry registry = new VFXSchematicRegistry();
      int loaded = registry.load(VFXEffectSources.fromDirectory(dir));
      check(loaded == 1 && registry.has("good"), "the valid file (with a BOM) still loads");
      check(!registry.has("orphan") && !registry.has("broken"), "broken effects are skipped");
      String issues = VFXDiagnostics.getIssues().toString();
      check(issues.contains("a_broken.json") && issues.contains("does_not_exist"), "both problems reported: " + issues);
    } finally {
      for (File f : dir.listFiles()) {
        f.delete();
      }
      dir.delete();
    }
  }

  static void fullSyncStartsWithResetAndSkipsCodedPresets() {
    VFXSchematicRegistry registry = new VFXSchematicRegistry();
    registry.load(VFXEffectSources.builtin());
    List<PacketVFXSchematicSync> packets = registry.syncPackets();
    check(packets.get(0).isReset(), "first packet resets the client");
    check(packets.size() == registry.jsonById().size() + 1, "one packet per JSON effect");
    for (int i = 1; i < packets.size(); i++) {
      check(!packets.get(i).isReset(), "only the first packet resets");
      check(!packets.get(i).getSchematicId().startsWith("dbz:"), "Java presets are not synced");
    }
  }

  static void schematicSyncPacketRoundTrip() {
    PacketVFXSchematicSync original = new PacketVFXSchematicSync("fx_è", "{\"id\":\"fx_è\"}", false);
    ByteBuf buf = Unpooled.buffer();
    original.toBytes(buf);
    PacketVFXSchematicSync read = new PacketVFXSchematicSync();
    read.fromBytes(buf);
    check(!read.isReset() && read.getSchematicId().equals("fx_è")
        && read.getJsonSource().equals("{\"id\":\"fx_è\"}"), "fields survive");
    ByteBuf resetBuf = Unpooled.buffer();
    PacketVFXSchematicSync.reset().toBytes(resetBuf);
    PacketVFXSchematicSync reset = new PacketVFXSchematicSync();
    reset.fromBytes(resetBuf);
    check(reset.isReset(), "reset flag survives");
  }

  static void parameterVariantsAreStableAndResolved() {
    VFXSchematicRegistry registry = new VFXSchematicRegistry();
    List<VFXEffectSources.Source> sources = new ArrayList<VFXEffectSources.Source>();
    sources.add(new VFXEffectSources.Source("orb", "test", new JsonParser().parse(
        "{\"id\":\"orb\",\"duration\":20,\"params\":{\"size\":1,\"tint\":[1,1,1]},"
            + "\"components\":[{\"type\":\"mesh\",\"meshType\":\"SPHERE\",\"scale\":\"$size\",\"color\":\"$tint\"}]}")
        .getAsJsonObject()));
    registry.load(sources);

    JsonObject params = new JsonObject();
    params.addProperty("size", 4);
    String variant = registry.variant("orb", params);
    check(variant != null && variant.startsWith("orb@"), "variant id: " + variant);
    check(variant.equals(registry.variant("orb", params)), "same parameters, same variant");
    JsonObject resolved = new JsonParser().parse(registry.get(variant).getJsonSource()).getAsJsonObject();
    check(resolved.getAsJsonArray("components").get(0).getAsJsonObject().get("scale").getAsInt() == 4,
        "the override is substituted");
    check(resolved.getAsJsonArray("components").get(0).getAsJsonObject().get("color").isJsonArray(),
        "other parameters keep their defaults");
    check("orb".equals(registry.variant("orb", new JsonObject())), "no parameters, base effect");
    check(registry.variant("unknown", params) == null, "unknown effects have no variants");
    check(registry.variant("dbz:hakai_ball", params) == null, "Java presets have no variants");
    check(!registry.getIds().contains(variant), "variants are not listed as effects");
    check(registry.jsonById().containsKey(variant), "variants are synced");
  }

  static void scriptValuesConvertToJson() {
    Map<String, Object> scriptArray = new HashMap<String, Object>();
    scriptArray.put("0", 1.0);
    scriptArray.put("1", 0.5);
    scriptArray.put("2", 0);
    Map<String, Object> params = new HashMap<String, Object>();
    params.put("size", 3.0);
    params.put("tint", scriptArray);
    params.put("name", "fire");
    params.put("big", true);
    params.put("list", Arrays.asList(1, 2));
    JsonObject json = VFXInstanceHandle.toJsonObject(params);
    check(json.get("size").getAsInt() == 3 && json.get("size").toString().equals("3"), "whole numbers stay integral");
    check(json.get("tint").isJsonArray() && json.getAsJsonArray("tint").size() == 3, "script arrays become arrays");
    check(json.get("name").getAsString().equals("fire") && json.get("big").getAsBoolean(), "strings and booleans");
    check(json.getAsJsonArray("list").size() == 2, "lists");
    check(VFXInstanceHandle.toJsonObject(null).entrySet().isEmpty(), "null params");
  }

  static void clientServerLayerOverridesBundled() {
    String bundled = "{\"id\":\"layer_test\",\"duration\":10,\"components\":[{\"type\":\"mesh\"}]}";
    String fromServer = "{\"id\":\"layer_test\",\"duration\":30,\"components\":[{\"type\":\"mesh\"}]}";
    VFXRegistry.init();
    VFXRegistry.register("layer_test", VFXClientBlueprintCompiler.compile(bundled));
    check(VFXRegistry.get("layer_test").getDuration() == 10, "bundled definition");
    VFXRegistry.applyServerEffect("layer_test", fromServer);
    check(VFXRegistry.get("layer_test").getDuration() == 30, "the server definition wins");
    VFXRegistry.clearServerEffects();
    check(VFXRegistry.get("layer_test").getDuration() == 10, "after a reset/disconnect the bundled one is back");
    check(VFXRegistry.has("dbz:hakai_ball"), "Java presets are always there");
  }

  static void shaderLocationsPointToZerosmodAssets() {
    check(VFXManager.shaderLocation("aura_cel", ".frag").toString().equals("zerosmod:shaders/vfx/aura_cel.frag"),
        "built-in shaders");
    check(VFXManager.shaderLocation("unrealvfx:aura_cel", ".vert").toString().equals("zerosmod:shaders/vfx/aura_cel.vert"),
        "legacy unrealvfx: namespace maps to the built-ins");
    check(VFXManager.shaderLocation("my_pack:flame", ".frag").toString().equals("my_pack:shaders/flame.frag"),
        "third-party shaders keep their location");
    File shaders = new File("src/main/resources/assets/zerosmod/shaders/vfx");
    check(new File(shaders, "vfx_composite.frag").isFile() && new File(shaders, "particle.vert").isFile(),
        "engine shaders bundled");
  }

  static void cameraShakeSwitchDisablesShake() {
    CameraManager cam = CameraManager.getInstance();
    boolean saved = VFXSettings.cameraShake;
    try {
      cam.reset();
      VFXSettings.cameraShake = false;
      cam.addTrauma(0.8f);
      cam.addPunch(1f, 0f, 0f);
      check(cam.getTrauma() == 0f, "no trauma with camera shake disabled");
      VFXSettings.cameraShake = true;
      cam.addTrauma(0.5f);
      near(0.5, cam.getTrauma(), 1e-4, "trauma with camera shake enabled");
    } finally {
      VFXSettings.cameraShake = saved;
      cam.reset();
    }
  }

  static void clientConfigFileIsWrittenAndRead() throws Exception {
    File dir = Files.createTempDirectory("zerosmod-vfx-cfg").toFile();
    File cfg = new File(dir, "vfx_client.cfg");
    try {
      ClientVFXConfig.load(cfg);
      check(cfg.isFile() && read(cfg).contains("cameraShake = true"), "defaults written");
      check(VFXSettings.cameraShake && VFXSettings.quality == VFXSettings.Quality.HIGH, "defaults applied");
      write(cfg, "[Render]\nquality = low\nbloom_intensity = 9\n[Comfort]\ncamera shake = false\n");
      ClientVFXConfig.reload();
      check(!VFXSettings.cameraShake, "camera shake disabled from the file");
      check(VFXSettings.quality == VFXSettings.Quality.LOW, "quality read");
      near(4.0, VFXSettings.bloomIntensity, 1e-6, "values are clamped");
      check(VFXSettings.bloom, "missing keys keep their defaults");
    } finally {
      write(cfg, "");
      ClientVFXConfig.reload();
      cfg.delete();
      dir.delete();
    }
  }

  static void idleManagerHasNoActiveInstances() {
    VFXManager.getInstance().clearAll();
    check(!VFXManager.getInstance().hasActiveInstances(), "nothing to render after clear");
    VFXManager.getInstance().tick();
    check(VFXManager.getInstance().getActiveInstances().isEmpty(), "idle tick keeps it empty");
  }

  // ------------------------------------------------------------------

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

  private static void check(boolean condition, String message) {
    if (!condition) {
      throw new AssertionError(message);
    }
  }

  private static void near(double expected, double actual, double eps, String message) {
    if (Math.abs(expected - actual) > eps) {
      throw new AssertionError(message + " (expected " + expected + ", found " + actual + ")");
    }
  }

  private static String read(File file) throws Exception {
    return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
  }

  private static void write(File file, String text) throws Exception {
    Files.write(file.toPath(), text.getBytes(StandardCharsets.UTF_8));
  }
}
