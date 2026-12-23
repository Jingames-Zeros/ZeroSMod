package org.darkoro.zerosmod.vfx.schematic;

import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.ModContainer;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import org.darkoro.zerosmod.vfx.client.vfx.VFXDiagnostics;

/**
 * Where effect definitions come from. Server-safe: plain JSON and class-path resources only.
 * <p>
 * Sources, from lowest to highest priority (a later source with the same effect id wins):
 * <ol>
 *   <li>effects bundled in the ZeroSMod jar: {@code assets/zerosmod/vfx/effects/} (listed in {@code index.json});</li>
 *   <li>effects bundled in other mods: {@code assets/<modid>/zerosmod_vfx/} (listed in {@code index.json});</li>
 *   <li>effects registered from code through the VFX API;</li>
 *   <li>server only: the files in {@code config/zerosmod/vfx/effects/}.</li>
 * </ol>
 * The {@code index.json} of a folder is a JSON array of file names, for example {@code ["my_blast.json"]}:
 * jars cannot be listed reliably from the class path, so every bundled folder declares its files.
 */
public final class VFXEffectSources {

  /** Folder of the effects bundled with ZeroSMod. */
  public static final String BUILTIN_FOLDER = "assets/zerosmod/vfx/effects/";
  /** Folder name, inside {@code assets/<modid>/}, scanned for effects shipped by other mods. */
  public static final String MOD_FOLDER = "zerosmod_vfx";
  public static final String INDEX_FILE = "index.json";

  /** One raw (unresolved) effect definition. */
  public static final class Source {
    /** File name without {@code .json}, lower case; usable as an alias of the effect id. */
    public final String fileKey;
    /** Human-readable origin for diagnostics, e.g. {@code zerosmod:vfx/effects/solar_flare.json}. */
    public final String origin;
    public final JsonObject raw;

    public Source(String fileKey, String origin, JsonObject raw) {
      this.fileKey = fileKey == null ? null : fileKey.toLowerCase(Locale.ROOT);
      this.origin = origin;
      this.raw = raw;
    }

    /** The {@code "id"} field, or the file key when the file has no id. */
    public String effectId() {
      if (raw.has("id") && raw.get("id").isJsonPrimitive()) {
        return raw.get("id").getAsString();
      }
      return fileKey;
    }
  }

  private static final List<Source> REGISTERED = new ArrayList<Source>();

  private VFXEffectSources() {}

  /** Effects bundled in the ZeroSMod jar. */
  public static List<Source> builtin() {
    return fromClassPath(BUILTIN_FOLDER, "zerosmod:vfx/effects/");
  }

  /** Effects bundled by other mods, given their asset domains (usually the lower-case mod ids). */
  public static List<Source> fromMods(Collection<String> domains) {
    List<Source> out = new ArrayList<Source>();
    for (String domain : domains) {
      if (domain == null || domain.isEmpty()) {
        continue;
      }
      String d = domain.toLowerCase(Locale.ROOT);
      out.addAll(fromClassPath("assets/" + d + "/" + MOD_FOLDER + "/", d + ":" + MOD_FOLDER + "/"));
    }
    return out;
  }

  /** Effects registered from code ({@link #register}), in registration order. */
  public static synchronized List<Source> registered() {
    return new ArrayList<Source>(REGISTERED);
  }

  /**
   * Registers an effect from code. Takes effect on the next load (server start or reload) and, on clients,
   * on the next rebuild of the built-in set.
   *
   * @param origin label used in diagnostics, e.g. the mod id
   * @param json effect definition
   * @return false when the JSON is not an object
   */
  public static synchronized boolean register(String origin, String json) {
    JsonObject raw = parse(json, origin);
    if (raw == null) {
      return false;
    }
    Source source = new Source(raw.has("id") ? raw.get("id").getAsString() : null, origin, raw);
    if (source.effectId() == null) {
      VFXDiagnostics.error(origin, "registered effect without an \"id\"");
      return false;
    }
    REGISTERED.add(source);
    return true;
  }

  /** Every {@code *.json} file of a folder, sorted by name; a missing folder gives an empty list. */
  public static List<Source> fromDirectory(File dir) {
    List<Source> out = new ArrayList<Source>();
    if (dir == null || !dir.isDirectory()) {
      return out;
    }
    File[] files = dir.listFiles((d, name) -> name.toLowerCase(Locale.ROOT).endsWith(".json"));
    if (files == null) {
      return out;
    }
    Arrays.sort(files);
    for (File file : files) {
      try {
        String text = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
        JsonObject raw = parse(text, file.getPath());
        if (raw != null) {
          out.add(new Source(baseName(file.getName()), file.getPath(), raw));
        }
      } catch (IOException e) {
        VFXDiagnostics.error(file.getPath(), "could not read the file: " + e.getMessage());
      }
    }
    return out;
  }

  /** Reads {@code folder + index.json} and every file it lists from the class path. */
  static List<Source> fromClassPath(String folder, String originPrefix) {
    List<Source> out = new ArrayList<Source>();
    String indexText = readResource(folder + INDEX_FILE);
    if (indexText == null) {
      return out;
    }
    JsonArray index;
    try {
      JsonElement parsed = new JsonParser().parse(stripBom(indexText));
      if (!parsed.isJsonArray()) {
        VFXDiagnostics.error(originPrefix + INDEX_FILE, "must be a JSON array of file names");
        return out;
      }
      index = parsed.getAsJsonArray();
    } catch (RuntimeException e) {
      VFXDiagnostics.error(originPrefix + INDEX_FILE, "invalid JSON: " + e.getMessage());
      return out;
    }
    for (JsonElement entry : index) {
      String fileName = entry.getAsString();
      String origin = originPrefix + fileName;
      String text = readResource(folder + fileName);
      if (text == null) {
        VFXDiagnostics.error(origin, "listed in " + INDEX_FILE + " but missing");
        continue;
      }
      JsonObject raw = parse(text, origin);
      if (raw != null) {
        out.add(new Source(baseName(fileName), origin, raw));
      }
    }
    return out;
  }

  /** Parses an effect file, reporting (not throwing) syntax errors. */
  public static JsonObject parse(String text, String origin) {
    if (text == null) {
      return null;
    }
    try {
      JsonElement parsed = new JsonParser().parse(stripBom(text));
      if (!parsed.isJsonObject()) {
        VFXDiagnostics.error(origin, "an effect file must contain a JSON object");
        return null;
      }
      return parsed.getAsJsonObject();
    } catch (RuntimeException e) {
      VFXDiagnostics.error(origin, "invalid JSON: " + e.getMessage());
      return null;
    }
  }

  static String baseName(String fileName) {
    String name = fileName.replace('\\', '/');
    name = name.substring(name.lastIndexOf('/') + 1);
    return name.toLowerCase(Locale.ROOT).endsWith(".json") ? name.substring(0, name.length() - 5) : name;
  }

  private static String stripBom(String text) {
    return text.startsWith("﻿") ? text.substring(1) : text;
  }

  private static String readResource(String path) {
    ClassLoader loader = VFXEffectSources.class.getClassLoader();
    try (InputStream in = loader.getResourceAsStream(path)) {
      if (in == null) {
        return null;
      }
      ByteArrayOutputStream bytes = new ByteArrayOutputStream();
      byte[] buffer = new byte[4096];
      int read;
      while ((read = in.read(buffer)) != -1) {
        bytes.write(buffer, 0, read);
      }
      return new String(bytes.toByteArray(), StandardCharsets.UTF_8);
    } catch (IOException e) {
      VFXDiagnostics.error(path, "could not read the resource: " + e.getMessage());
      return null;
    }
  }

  /**
   * Every source except the server config folder: built-ins, other mods' jars and code registrations.
   * This is the set a client knows before (or without) a server sync.
   */
  public static List<Source> bundled() {
    List<Source> out = new ArrayList<Source>(builtin());
    out.addAll(fromMods(loadedModDomains()));
    out.addAll(registered());
    return out;
  }

  private static List<String> loadedModDomains() {
    List<String> domains = new ArrayList<String>();
    for (ModContainer mod : Loader.instance().getActiveModList()) {
      String domain = mod.getModId().toLowerCase(Locale.ROOT);
      if (!"zerosmod".equals(domain) && !domains.contains(domain)) {
        domains.add(domain);
      }
    }
    return domains;
  }
}
