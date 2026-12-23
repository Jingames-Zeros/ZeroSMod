package org.darkoro.zerosmod.vfx.schematic;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import cpw.mods.fml.common.FMLCommonHandler;
import java.io.File;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import org.darkoro.zerosmod.vfx.VFXEngine;
import org.darkoro.zerosmod.vfx.client.vfx.VFXDiagnostics;
import org.darkoro.zerosmod.vfx.network.PacketVFXSchematicSync;
import org.darkoro.zerosmod.vfx.network.VFXNetwork;

/**
 * Server-side registry of the effective effect set (built-ins, other mods, code registrations and
 * {@code config/zerosmod/vfx/effects/}), with {@code extends}/{@code include}/{@code params} resolved.
 * The server sends this set to every client on login and after a reload.
 * <p>
 * 100% server-safe: JSON only; client blueprints are compiled by the client when the sync arrives.
 */
public class VFXSchematicRegistry {

  private static final VFXSchematicRegistry INSTANCE = new VFXSchematicRegistry();

  /** Upper bound of parameter variants ({@link #variant}) kept at the same time. */
  public static final int MAX_VARIANTS = 512;

  /** Effects coded in Java on the client (VFXRegistry presets): known here only by their header. */
  private static final Object[][] CODED_PRESETS = {
      {"dbz:energy_beam", 45, false},
      {"dbz:energy_disc", 50, true},
      {"dbz:energy_dome", 60, true},
      {"dbz:hakai_ball", 60, true},
      {"dbz:hakai_explosion", 50, false},
      {"dbz:sparking_aura_ssj", 30, true},
      {"dbz:zanzoken_dash", 20, false},
      {"dbz:sparking_explosion", 45, false},
      {"dbz:cataclysm_explosion", 60, false},
      {"cosmic:gargantua", 120, true},
      {"cosmic:black_hole", 120, true},
  };

  /** Effective effects by id (and file-name aliases), in load order. */
  private final Map<String, VFXSchematic> schematics = new LinkedHashMap<String, VFXSchematic>();
  /** Raw (unresolved) definitions by lower-case id and file name, for extends/include and variants. */
  private final Map<String, JsonObject> rawSources = new LinkedHashMap<String, JsonObject>();
  /** Parameter variants: variant id -> spec (base id + parameter overrides). */
  private final Map<String, VariantSpec> variants = new LinkedHashMap<String, VariantSpec>();
  private File effectsDirectory;
  private boolean warnedVariantLimit;

  private static final class VariantSpec {
    final String baseId;
    final JsonObject params;

    VariantSpec(String baseId, JsonObject params) {
      this.baseId = baseId;
      this.params = params;
    }
  }

  public static VFXSchematicRegistry getInstance() {
    return INSTANCE;
  }

  /** A detached registry (the client uses one to resolve the effects bundled in its jars). */
  public VFXSchematicRegistry() {}

  /** Loads the effective set for a starting server, reading overrides from {@code effectsDirectory}. */
  public synchronized int loadServer(File effectsDirectory) {
    this.effectsDirectory = effectsDirectory;
    variants.clear();
    return load(collectSources());
  }

  /**
   * Re-reads every source, re-resolves the parameter variants in use and syncs everything to all players.
   *
   * @return number of loaded effects
   */
  public synchronized int reload() {
    int loaded = load(collectSources());
    broadcastAll();
    return loaded;
  }

  private List<VFXEffectSources.Source> collectSources() {
    List<VFXEffectSources.Source> sources = new ArrayList<VFXEffectSources.Source>(VFXEffectSources.bundled());
    sources.addAll(VFXEffectSources.fromDirectory(effectsDirectory));
    return sources;
  }

  /**
   * Replaces the registry content with the given sources (later sources override earlier ones with the
   * same id). Broken effects are reported through {@link VFXDiagnostics} and skipped.
   *
   * @return number of loaded effects (aliases not counted)
   */
  public synchronized int load(List<VFXEffectSources.Source> sources) {
    schematics.clear();
    rawSources.clear();
    for (Object[] preset : CODED_PRESETS) {
      String id = (String) preset[0];
      schematics.put(id, new VFXSchematic(id, (Integer) preset[1], (Boolean) preset[2], 96.0, null));
    }

    // Pass 1: index the raw JSON and pick the winning definition of every id.
    Map<String, VFXEffectSources.Source> effective = new LinkedHashMap<String, VFXEffectSources.Source>();
    for (VFXEffectSources.Source source : sources) {
      if (source.fileKey != null) {
        rawSources.put(source.fileKey, source.raw);
      }
      String id = source.effectId();
      if (id == null) {
        VFXDiagnostics.error(source.origin, "effect without an \"id\"");
        continue;
      }
      rawSources.put(id.toLowerCase(Locale.ROOT), source.raw);
      effective.remove(id);
      effective.put(id, source);
    }

    // Pass 2: resolve extends/include/params and register.
    int count = 0;
    for (Map.Entry<String, VFXEffectSources.Source> entry : effective.entrySet()) {
      VFXEffectSources.Source source = entry.getValue();
      try {
        String json = VFXTemplateResolver.resolve(source.raw, this::findRaw).toString();
        VFXSchematic schematic = VFXSchematicParser.parseHeader(json);
        schematics.put(schematic.getId(), schematic);
        count++;
        if (source.fileKey != null && !source.fileKey.equalsIgnoreCase(schematic.getId())
            && !effective.containsKey(source.fileKey)) {
          schematics.put(source.fileKey, schematic);
        }
      } catch (RuntimeException e) {
        VFXDiagnostics.error(source.origin, "could not load the effect: " + rootMessage(e));
      }
    }

    // Variants follow their (possibly changed) base effect.
    for (Map.Entry<String, VariantSpec> entry : new ArrayList<Map.Entry<String, VariantSpec>>(variants.entrySet())) {
      VFXSchematic resolved = resolveVariant(entry.getKey(), entry.getValue());
      if (resolved == null) {
        variants.remove(entry.getKey());
      }
    }

    VFXEngine.LOGGER.info("[VFX] Loaded " + count + " effects (" + sources.size() + " sources, "
        + variants.size() + " parameter variants).");
    return count;
  }

  private JsonObject findRaw(String id) {
    return id == null ? null : rawSources.get(id.toLowerCase(Locale.ROOT));
  }

  /**
   * Returns the id of a copy of {@code effectId} with some {@code params} replaced, creating and syncing it on
   * first use. Variants are meant for configuration (size, colour...) chosen at spawn time, not for values
   * that change every tick: each distinct parameter set is a separate effect that clients compile once.
   *
   * @return the variant id, {@code effectId} itself when {@code params} is empty, or null when the effect is
   *     unknown, is coded in Java, or the variant limit was reached
   */
  public synchronized String variant(String effectId, JsonObject params) {
    if (effectId == null || !has(effectId)) {
      return null;
    }
    if (params == null || params.entrySet().isEmpty()) {
      return effectId;
    }
    if (findRaw(effectId) == null) {
      VFXDiagnostics.warn(effectId, "parameters are only supported on JSON effects");
      return null;
    }
    String variantId = effectId + "@" + Integer.toHexString(canonical(params).hashCode());
    if (variants.containsKey(variantId) && schematics.containsKey(variantId)) {
      return variantId;
    }
    if (variants.size() >= MAX_VARIANTS) {
      if (!warnedVariantLimit) {
        warnedVariantLimit = true;
        VFXEngine.LOGGER.warn("[VFX] More than " + MAX_VARIANTS + " effect parameter variants: new ones are "
            + "ignored until the next reload. Use parameters for spawn-time settings, not per-tick values.");
      }
      return null;
    }
    VariantSpec spec = new VariantSpec(effectId, deepCopy(params));
    VFXSchematic schematic = resolveVariant(variantId, spec);
    if (schematic == null) {
      return null;
    }
    variants.put(variantId, spec);
    if (isServerRunning()) {
      VFXNetwork.CHANNEL.sendToAll(new PacketVFXSchematicSync(variantId, schematic.getJsonSource(), false));
    }
    return variantId;
  }

  private VFXSchematic resolveVariant(String variantId, VariantSpec spec) {
    JsonObject base = findRaw(spec.baseId);
    if (base == null) {
      return null;
    }
    JsonObject raw = deepCopy(base);
    JsonObject params = raw.has("params") && raw.get("params").isJsonObject()
        ? raw.getAsJsonObject("params") : new JsonObject();
    for (Map.Entry<String, JsonElement> e : spec.params.entrySet()) {
      params.add(e.getKey(), e.getValue());
    }
    raw.add("params", params);
    raw.addProperty("id", variantId);
    try {
      String json = VFXTemplateResolver.resolve(raw, this::findRaw).toString();
      VFXSchematic schematic = VFXSchematicParser.parseHeader(json);
      schematics.put(variantId, schematic);
      return schematic;
    } catch (RuntimeException e) {
      VFXDiagnostics.error(variantId, "could not build the parameter variant: " + rootMessage(e));
      return null;
    }
  }

  /** Sends the whole effective set to one player (on login). */
  public synchronized void sendAllTo(EntityPlayerMP player) {
    for (PacketVFXSchematicSync packet : syncPackets()) {
      VFXNetwork.CHANNEL.sendTo(packet, player);
    }
  }

  /** Sends the whole effective set to every connected player (after a reload). */
  public synchronized void broadcastAll() {
    if (!isServerRunning()) {
      return;
    }
    for (PacketVFXSchematicSync packet : syncPackets()) {
      VFXNetwork.CHANNEL.sendToAll(packet);
    }
  }

  /** The packets of a full sync: the first one tells the client to drop what a previous sync gave it. */
  public synchronized List<PacketVFXSchematicSync> syncPackets() {
    List<PacketVFXSchematicSync> packets = new ArrayList<PacketVFXSchematicSync>();
    packets.add(PacketVFXSchematicSync.reset());
    for (Map.Entry<String, VFXSchematic> entry : schematics.entrySet()) {
      if (!entry.getValue().isCoded()) {
        packets.add(new PacketVFXSchematicSync(entry.getKey(), entry.getValue().getJsonSource(), false));
      }
    }
    return packets;
  }

  /** Resolved JSON of every effect by id (aliases and variants included, coded presets excluded). */
  public synchronized Map<String, String> jsonById() {
    Map<String, String> out = new LinkedHashMap<String, String>();
    for (Map.Entry<String, VFXSchematic> entry : schematics.entrySet()) {
      if (!entry.getValue().isCoded()) {
        out.put(entry.getKey(), entry.getValue().getJsonSource());
      }
    }
    return out;
  }

  public synchronized VFXSchematic get(String id) {
    return id == null ? null : schematics.get(id);
  }

  public synchronized boolean has(String id) {
    return id != null && schematics.containsKey(id);
  }

  /** Distinct effects (aliases and variants excluded). */
  public synchronized Collection<VFXSchematic> getAll() {
    Map<String, VFXSchematic> unique = new LinkedHashMap<String, VFXSchematic>();
    for (Map.Entry<String, VFXSchematic> e : schematics.entrySet()) {
      if (!variants.containsKey(e.getKey())) {
        unique.put(e.getValue().getId(), e.getValue());
      }
    }
    return Collections.unmodifiableCollection(unique.values());
  }

  /** Every id that can be spawned, aliases included and variants excluded, sorted. */
  public synchronized List<String> getIds() {
    List<String> ids = new ArrayList<String>();
    for (String id : schematics.keySet()) {
      if (!variants.containsKey(id)) {
        ids.add(id);
      }
    }
    Collections.sort(ids);
    return ids;
  }

  public File getEffectsDirectory() {
    return effectsDirectory;
  }

  private static boolean isServerRunning() {
    return MinecraftServer.getServer() != null
        && FMLCommonHandler.instance().getEffectiveSide().isServer();
  }

  private static String canonical(JsonObject params) {
    Map<String, String> sorted = new TreeMap<String, String>();
    for (Map.Entry<String, JsonElement> e : params.entrySet()) {
      sorted.put(e.getKey(), e.getValue().toString());
    }
    return sorted.toString();
  }

  private static JsonObject deepCopy(JsonObject o) {
    return new com.google.gson.JsonParser().parse(o.toString()).getAsJsonObject();
  }

  private static String rootMessage(Throwable t) {
    Throwable cause = t;
    while (cause.getCause() != null && cause.getCause() != cause) {
      cause = cause.getCause();
    }
    return cause.getMessage() != null ? cause.getMessage() : cause.toString();
  }
}
