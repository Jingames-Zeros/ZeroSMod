package org.darkoro.zerosmod.api.vfx;

import com.google.gson.JsonObject;
import java.util.Collection;
import java.util.List;
import net.minecraft.entity.Entity;
import net.minecraft.world.World;
import org.darkoro.zerosmod.vfx.api.VFXInstanceHandle;
import org.darkoro.zerosmod.vfx.schematic.VFXEffectSources;
import org.darkoro.zerosmod.vfx.schematic.VFXSchematicRegistry;
import org.darkoro.zerosmod.vfx.server.ServerVFXInstance;
import org.darkoro.zerosmod.vfx.server.ServerVFXManager;

/**
 * Visual effects API for other mods (Java).
 * <p>
 * The spawn methods run on the server: the server tracks the effect and sends it to nearby players.
 * <pre>
 * ScriptVFXInstance fx = VFXAPI.spawn(world, x, y, z, "solar_flare", 2.0f);
 * fx.setVelocity(0, 0.1, 0);
 * </pre>
 * Mods can ship effects in their jar under {@code assets/<modid>/zerosmod_vfx/} (with an {@code index.json}
 * listing the files) or register them from code with {@link #registerEffect(String, String)}; new component
 * types and particle modules are registered on the client with {@link VFXClientAPI}.
 */
public final class VFXAPI {

  private VFXAPI() {}

  /**
   * Spawns a server-tracked effect.
   *
   * @param world world to spawn in
   * @param x world X
   * @param y world Y
   * @param z world Z
   * @param effectId effect id
   * @param scale size multiplier, 1 is the designed size
   * @return the spawned effect, or null when the effect id is unknown
   */
  public static ScriptVFXInstance spawn(World world, double x, double y, double z, String effectId, float scale) {
    return spawn(world, x, y, z, effectId, scale, null);
  }

  /**
   * Spawns a server-tracked effect with some of its {@code "params"} replaced
   * (see {@link ScriptVFXInstance#setParams}).
   *
   * @param world world to spawn in
   * @param x world X
   * @param y world Y
   * @param z world Z
   * @param effectId effect id
   * @param scale size multiplier, 1 is the designed size
   * @param params parameter overrides, or null
   * @return the spawned effect, or null when the effect id is unknown
   */
  public static ScriptVFXInstance spawn(World world, double x, double y, double z, String effectId, float scale,
      JsonObject params) {
    if (world == null || !hasEffect(effectId)) {
      return null;
    }
    ServerVFXInstance inst = ServerVFXManager.getInstance().spawn(world, x, y, z, effectId, scale);
    return VFXInstanceHandle.withParams(inst, params);
  }

  /**
   * Spawns a server-tracked effect in a dimension.
   *
   * @param dimension dimension id
   * @param x world X
   * @param y world Y
   * @param z world Z
   * @param effectId effect id
   * @param scale size multiplier, 1 is the designed size
   * @return the spawned effect, or null when the effect id is unknown
   */
  public static ScriptVFXInstance spawn(int dimension, double x, double y, double z, String effectId, float scale) {
    if (!hasEffect(effectId)) {
      return null;
    }
    return VFXInstanceHandle.of(ServerVFXManager.getInstance().spawn(dimension, x, y, z, effectId, scale));
  }

  /**
   * Spawns an effect that follows an entity; it ends when the entity dies.
   *
   * @param entity entity to follow
   * @param effectId effect id
   * @param scale size multiplier, 1 is the designed size
   * @return the spawned effect, or null when the effect id is unknown or the entity is null
   */
  public static ScriptVFXInstance attach(Entity entity, String effectId, float scale) {
    return attach(entity, effectId, scale, null);
  }

  /**
   * Spawns an effect that follows an entity, with some of its {@code "params"} replaced.
   *
   * @param entity entity to follow
   * @param effectId effect id
   * @param scale size multiplier, 1 is the designed size
   * @param params parameter overrides, or null
   * @return the spawned effect, or null when the effect id is unknown or the entity is null
   */
  public static ScriptVFXInstance attach(Entity entity, String effectId, float scale, JsonObject params) {
    if (entity == null || !hasEffect(effectId)) {
      return null;
    }
    return VFXInstanceHandle.withParams(ServerVFXManager.getInstance().attach(entity, effectId, scale), params);
  }

  /**
   * @param id instance id
   * @return the live effect with that id, or null
   */
  public static ScriptVFXInstance getInstance(int id) {
    ServerVFXInstance inst = ServerVFXManager.getInstance().getInstance(id);
    return inst == null || inst.isDead() ? null : VFXInstanceHandle.of(inst);
  }

  /**
   * @return every live effect on the server
   */
  public static List<ScriptVFXInstance> getInstances() {
    return VFXInstanceHandle.live(ServerVFXManager.getInstance().getAllInstances());
  }

  /**
   * Ends an effect; particles already in the air finish their life on clients.
   *
   * @param id instance id
   * @return true when a live effect had that id
   */
  public static boolean kill(int id) {
    return ServerVFXManager.getInstance().kill(id);
  }

  /**
   * Ends every effect on the server.
   */
  public static void clear() {
    ServerVFXManager.getInstance().clearAll();
  }

  /**
   * Re-reads every effect source and sends the result to all players.
   *
   * @return number of loaded effects
   */
  public static int reload() {
    return VFXSchematicRegistry.getInstance().reload();
  }

  /**
   * @param effectId effect id
   * @return true when an effect with that id can be spawned on the server
   */
  public static boolean hasEffect(String effectId) {
    return VFXSchematicRegistry.getInstance().has(effectId);
  }

  /**
   * @return ids of every effect that can be spawned on the server, sorted
   */
  public static Collection<String> getEffectIds() {
    return VFXSchematicRegistry.getInstance().getIds();
  }

  /**
   * Registers an effect definition from code, on both sides. Call it during pre-init, init or post-init:
   * the server reads it when it starts (or on reload) and clients compile it with the bundled effects.
   * A file in the server's {@code config/zerosmod/vfx/effects/} with the same id replaces it.
   *
   * @param origin label shown in load errors, usually your mod id
   * @param json effect definition, with an {@code "id"}
   * @return false when the JSON is invalid or has no id
   */
  public static boolean registerEffect(String origin, String json) {
    return VFXEffectSources.register(origin, json);
  }
}
