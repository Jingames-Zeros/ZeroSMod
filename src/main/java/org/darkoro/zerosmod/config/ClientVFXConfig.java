package org.darkoro.zerosmod.config;

import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import org.darkoro.zerosmod.dbcvfx.DbcVfxClientOptions;
import org.darkoro.zerosmod.vfx.VFXEngine;
import org.darkoro.zerosmod.vfx.client.VFXSettings;

/**
 * Client graphics settings of the VFX engine ({@code config/zerosmod/vfx_client.cfg}).
 * Values are copied into {@link VFXSettings}; effects never read them directly.
 */
public final class ClientVFXConfig {

  private static final String CONFIG_FILE_NAME = "vfx_client.cfg";

  private static File configFile;

  private ClientVFXConfig() {}

  public static void load(FMLPreInitializationEvent event) {
    load(new File(ConfigHandler.getConfigDir(event), CONFIG_FILE_NAME));
  }

  /** Loads the given file, writing the defaults first when it does not exist. */
  public static void load(File file) {
    configFile = file;
    reload();
  }

  /** Re-reads the file; missing or invalid values keep their defaults. */
  public static void reload() {
    if (configFile == null) {
      return;
    }
    ensureDefaultFile();
    resetDefaults();
    dbc = new DbcVfxClientOptions();
    ConfigHandler.parseIni(configFile, new ConfigHandler.IniVisitor() {
      @Override public void onSection(String name) {}

      @Override public void onKeyValue(String key, String value) {
        apply(ConfigHandler.normalizeKey(key), value.trim());
      }
    });
    DbcVfxClientOptions.install(dbc);
  }

  /** True when the client is using ZeroSMod VFX replacements for DBC ki attacks instead of vanilla DBC rendering. */
  public static boolean isDbcVfxReplaceEnabled() {
    return DbcVfxClientOptions.current().isVfxReplaceActive();
  }

  /** Toggles between ZeroSMod VFX Replace and original DBC ki attacks, applying immediately and saving to disk. */
  public static boolean toggleDbcVfxReplace() {
    boolean next = !isDbcVfxReplaceEnabled();
    setDbcVfxReplaceEnabled(next);
    return next;
  }

  /**
   * Switches between ZeroSMod VFX Replace ({@code true}) and original DBC ki attacks ({@code false}).
   * Applies live via {@link DbcVfxClientOptions#install} and persists the change to {@code vfx_client.cfg}.
   */
  public static void setDbcVfxReplaceEnabled(boolean vfxReplace) {
    DbcVfxClientOptions updated = DbcVfxClientOptions.current().copy();
    updated.enabled = vfxReplace;
    if (vfxReplace) {
      updated.modeCeiling = DbcVfxClientOptions.Ceiling.SERVER;
    }
    DbcVfxClientOptions.install(updated);
    saveDbcMode(vfxReplace);
  }

  private static void saveDbcMode(boolean vfxReplace) {
    if (configFile == null) {
      return;
    }
    ensureDefaultFile();
    try {
      List<String> lines = Files.readAllLines(configFile.toPath(), StandardCharsets.UTF_8);
      List<String> out = new ArrayList<>(lines.size() + 4);
      boolean wroteEnabled = false;
      boolean wroteCeiling = !vfxReplace;
      boolean inDbcSection = false;
      int dbcSectionEnd = -1;

      for (String line : lines) {
        String trimmed = line.trim();
        if (trimmed.startsWith("[") && trimmed.endsWith("]")) {
          if (inDbcSection) {
            dbcSectionEnd = out.size();
          }
          inDbcSection = "dbc".equalsIgnoreCase(trimmed.substring(1, trimmed.length() - 1).trim());
          out.add(line);
          continue;
        }
        if (!trimmed.isEmpty() && !trimmed.startsWith("#") && !trimmed.startsWith(";")) {
          int sep = trimmed.indexOf('=');
          if (sep < 0) {
            sep = trimmed.indexOf(':');
          }
          if (sep > 0) {
            String key = ConfigHandler.normalizeKey(trimmed.substring(0, sep));
            if ("dbcenabled".equals(key)) {
              out.add("dbcEnabled = " + vfxReplace);
              wroteEnabled = true;
              continue;
            }
            if (vfxReplace && "dbcmodeceiling".equals(key)) {
              out.add("dbcModeCeiling = server");
              wroteCeiling = true;
              continue;
            }
          }
        }
        out.add(line);
      }

      if (inDbcSection) {
        dbcSectionEnd = out.size();
      }
      if (!wroteEnabled || !wroteCeiling) {
        List<String> missing = new ArrayList<>(3);
        if (dbcSectionEnd < 0) {
          if (!out.isEmpty() && !out.get(out.size() - 1).trim().isEmpty()) {
            missing.add("");
          }
          missing.add("[DBC]");
        }
        if (!wroteEnabled) {
          missing.add("dbcEnabled = " + vfxReplace);
        }
        if (!wroteCeiling) {
          missing.add("dbcModeCeiling = server");
        }
        if (dbcSectionEnd >= 0) {
          out.addAll(dbcSectionEnd, missing);
        } else {
          out.addAll(missing);
        }
      }

      Files.write(configFile.toPath(), out, StandardCharsets.UTF_8);
    } catch (IOException e) {
      VFXEngine.LOGGER.warn("[VFX] Could not save DBC mode to " + configFile.getAbsolutePath(), e);
    }
  }

  /** DBC options being read (installed as a whole once the file is parsed). */
  private static DbcVfxClientOptions dbc = new DbcVfxClientOptions();

  private static void resetDefaults() {
    VFXSettings.hdrPipeline = true;
    VFXSettings.bloom = true;
    VFXSettings.bloomIntensity = 2.0f;
    VFXSettings.bloomScatter = 0.65f;
    VFXSettings.bloomThreshold = 0.5f;
    VFXSettings.distortion = true;
    VFXSettings.softParticles = true;
    VFXSettings.quality = VFXSettings.Quality.HIGH;
    VFXSettings.particleDensity = 1.0f;
    VFXSettings.cameraShake = true;
    VFXSettings.shakeScale = 1.0f;
    VFXSettings.flashScale = 1.0f;
    VFXSettings.fovKickScale = 1.0f;
    VFXSettings.sprintAfterimages = false;
  }

  private static void apply(String key, String value) {
    switch (key) {
      case "hdrpipeline":
        VFXSettings.hdrPipeline = parseBoolean(value, true);
        break;
      case "bloom":
        VFXSettings.bloom = parseBoolean(value, true);
        break;
      case "bloomintensity":
        VFXSettings.bloomIntensity = parseFloat(value, 2.0f, 0.0f, 4.0f);
        break;
      case "bloomscatter":
        VFXSettings.bloomScatter = parseFloat(value, 0.65f, 0.0f, 1.0f);
        break;
      case "bloomthreshold":
        VFXSettings.bloomThreshold = parseFloat(value, 0.5f, 0.0f, 4.0f);
        break;
      case "distortion":
        VFXSettings.distortion = parseBoolean(value, true);
        break;
      case "softparticles":
        VFXSettings.softParticles = parseBoolean(value, true);
        break;
      case "quality":
        VFXSettings.quality = VFXSettings.Quality.parse(value, VFXSettings.Quality.HIGH);
        break;
      case "particledensity":
        VFXSettings.particleDensity = parseFloat(value, 1.0f, 0.1f, 2.0f);
        break;
      case "camerashake":
        VFXSettings.cameraShake = parseBoolean(value, true);
        break;
      case "shake":
        VFXSettings.shakeScale = parseFloat(value, 1.0f, 0.0f, 2.0f);
        break;
      case "flashes":
        VFXSettings.flashScale = parseFloat(value, 1.0f, 0.0f, 1.0f);
        break;
      case "fovkick":
        VFXSettings.fovKickScale = parseFloat(value, 1.0f, 0.0f, 2.0f);
        break;
      case "sprintafterimages":
        VFXSettings.sprintAfterimages = parseBoolean(value, false);
        break;
      case "dbcenabled":
        dbc.enabled = parseBoolean(value, true);
        break;
      case "dbcmodeceiling":
        dbc.modeCeiling = DbcVfxClientOptions.Ceiling.parse(value, DbcVfxClientOptions.Ceiling.SERVER);
        break;
      case "dbckindmodes":
        dbc.parseKindModes(value);
        break;
      case "dbcmaxattacks":
        dbc.maxAttacks = (int) parseFloat(value, 32f, 0f, 256f);
        break;
      case "dbcmaxdistance":
        dbc.maxDistance = parseFloat(value, 96f, 0f, 512f);
        break;
      case "dbcglowcapture":
        // Glow around DBC's drawing in the removed overlay mode: ignored in files written by earlier builds
        break;
      case "dbcsuppressoriginalparticles":
        dbc.suppressOriginalParticles = parseBoolean(value, true);
        break;
      default:
        VFXEngine.LOGGER.warn("[VFX] Unknown setting '" + key + "' in " + CONFIG_FILE_NAME);
    }
  }

  private static boolean parseBoolean(String value, boolean def) {
    if ("true".equalsIgnoreCase(value)) {
      return true;
    }
    if ("false".equalsIgnoreCase(value)) {
      return false;
    }
    return def;
  }

  private static float parseFloat(String value, float def, float min, float max) {
    try {
      float f = Float.parseFloat(value);
      return Float.isNaN(f) ? def : Math.max(min, Math.min(max, f));
    } catch (NumberFormatException e) {
      return def;
    }
  }

  private static void ensureDefaultFile() {
    if (configFile.exists()) {
      return;
    }
    try (PrintWriter writer = new PrintWriter(new FileWriter(configFile))) {
      writer.println("# ZeroSMod visual effects (VFX) client settings");
      writer.println("#");
      writer.println("# These only change how effects look on this client; servers cannot change them.");
      writer.println("# Reload in game with /zsvfx reload. Matching ignores case, spaces and underscores.");
      writer.println();
      writer.println("[Render]");
      writer.println("# Effects in an HDR buffer composited with tonemapping (recommended).");
      writer.println("# Set to false on GPUs without OpenGL 3.0 to draw effects directly onto the scene.");
      writer.println("hdrPipeline = true");
      writer.println("# Glow around the emissive parts of effects.");
      writer.println("bloom = true");
      writer.println("# Glow intensity (0.0 - 4.0).");
      writer.println("bloomIntensity = 2.0");
      writer.println("# Glow spread (0.0 tight - 1.0 very wide).");
      writer.println("bloomScatter = 0.65");
      writer.println("# Luminance from which emissive parts glow (0.0 - 4.0): higher = only the hot cores.");
      writer.println("bloomThreshold = 0.5");
      writer.println("# Air distortions (heat haze, shockwaves).");
      writer.println("distortion = true");
      writer.println("# Particles fade out where they touch surfaces instead of being cut.");
      writer.println("softParticles = true");
      writer.println("# Level of detail: LOW, MEDIUM, HIGH, ULTRA. Components with a higher minQuality are skipped.");
      writer.println("quality = HIGH");
      writer.println("# Multiplier of the number of particles (0.1 - 2.0).");
      writer.println("particleDensity = 1.0");
      writer.println();
      writer.println("[Comfort]");
      writer.println("# Set to false to disable camera shake from every effect.");
      writer.println("cameraShake = true");
      writer.println("# Camera shake intensity (0.0 - 2.0).");
      writer.println("shake = 1.0");
      writer.println("# Intensity of flashes and impact frames (0.0 - 1.0).");
      writer.println("flashes = 1.0");
      writer.println("# Intensity of field-of-view kicks (0.0 - 2.0).");
      writer.println("fovKick = 1.0");
      writer.println("# Golden afterimages behind you while sprinting (effects such as dashes add them anyway).");
      writer.println("sprintAfterimages = false");
      writer.println();
      writer.println("[DBC]");
      writer.println("# Dragon Block C attacks drawn with these effects. The server decides the look of each attack kind;");
      writer.println("# these settings can only make it lighter. false = DBC draws its attacks exactly as without this mod.");
      writer.println("dbcEnabled = true");
      writer.println("# server: the effects replace DBC's drawing of the kinds the server maps; off: DBC draws everything.");
      writer.println("dbcModeCeiling = server");
      writer.println("# Kinds DBC draws on this client anyway, e.g. ki.barrage:off, charge.*:off (same keys as in the server's dbc_vfx.json).");
      writer.println("dbcKindModes = ");
      writer.println("# Most attacks with effects at once (the nearest win; the others are drawn by DBC alone).");
      writer.println("dbcMaxAttacks = 32");
      writer.println("# Attacks farther than this (blocks) are drawn by DBC alone.");
      writer.println("dbcMaxDistance = 96");
      writer.println("# Skip DBC's own attack particles of replaced attacks when the server allows it (saves CPU).");
      writer.println("dbcSuppressOriginalParticles = true");
    } catch (IOException e) {
      VFXEngine.LOGGER.warn("[VFX] Could not write " + configFile.getAbsolutePath(), e);
    }
  }
}
