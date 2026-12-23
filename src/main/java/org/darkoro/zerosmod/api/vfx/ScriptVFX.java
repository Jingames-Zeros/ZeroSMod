package org.darkoro.zerosmod.api.vfx;

import java.util.Map;
import noppes.npcs.api.IWorld;
import noppes.npcs.api.entity.IEntity;

/**
 * Visual effects for scripts. Planned as {@code ZSAPI.vfx()}, which scripts cannot reach yet.
 * <p>
 * Effects are defined in JSON (bundled with Zero S or other mods, or in the server's
 * {@code config/zerosmod/vfx/effects/} folder) and identified by their {@code "id"}. Spawned effects are
 * tracked by the server and shown to the players around them.
 * <pre>
 * var vfx = ZSAPI.vfx();
 * // An explosion two blocks in front of the NPC, twice the designed size
 * var boom = vfx.spawn("showcase_meteor_impact", npc.getWorld(), npc.getX(), npc.getY(), npc.getZ() + 2, 2.0);
 * // An aura that follows the player until it is killed
 * var aura = vfx.attach("aura_test_purple", player, 1.0);
 * aura.setLoop(true);
 * // ...later
 * aura.kill();
 * </pre>
 */
public interface ScriptVFX {

  /**
   * Spawns an effect at a position, at its designed size.
   *
   * @param effectId effect id, see {@link #getEffectIds()}
   * @param world world to spawn in
   * @param x world X
   * @param y world Y
   * @param z world Z
   * @return the spawned effect, or null when the effect id is unknown
   */
  ScriptVFXInstance spawn(String effectId, IWorld world, double x, double y, double z);

  /**
   * Spawns an effect at a position.
   *
   * @param effectId effect id, see {@link #getEffectIds()}
   * @param world world to spawn in
   * @param x world X
   * @param y world Y
   * @param z world Z
   * @param scale size multiplier, 1 is the designed size
   * @return the spawned effect, or null when the effect id is unknown
   */
  ScriptVFXInstance spawn(String effectId, IWorld world, double x, double y, double z, float scale);

  /**
   * Spawns an effect at a position with some of its {@code "params"} replaced.
   * See {@link ScriptVFXInstance#setParams(Map)} for how parameters work.
   *
   * @param effectId effect id, see {@link #getEffectIds()}
   * @param world world to spawn in
   * @param x world X
   * @param y world Y
   * @param z world Z
   * @param scale size multiplier, 1 is the designed size
   * @param params parameter names and values, for example {@code {size: 4}}
   * @return the spawned effect, or null when the effect id is unknown
   */
  ScriptVFXInstance spawn(String effectId, IWorld world, double x, double y, double z, float scale,
      Map<String, Object> params);

  /**
   * Spawns an effect where an entity stands, without following it.
   *
   * @param effectId effect id, see {@link #getEffectIds()}
   * @param entity entity whose position is used
   * @param scale size multiplier, 1 is the designed size
   * @return the spawned effect, or null when the effect id is unknown or the entity is null
   */
  ScriptVFXInstance spawnAt(String effectId, IEntity entity, float scale);

  /**
   * Spawns an effect that follows an entity. The effect ends when the entity dies.
   *
   * @param effectId effect id, see {@link #getEffectIds()}
   * @param entity entity to follow
   * @param scale size multiplier, 1 is the designed size
   * @return the spawned effect, or null when the effect id is unknown or the entity is null
   */
  ScriptVFXInstance attach(String effectId, IEntity entity, float scale);

  /**
   * Spawns an effect that follows an entity, with some of its {@code "params"} replaced.
   *
   * @param effectId effect id, see {@link #getEffectIds()}
   * @param entity entity to follow
   * @param scale size multiplier, 1 is the designed size
   * @param params parameter names and values, for example {@code {size: 4}}
   * @return the spawned effect, or null when the effect id is unknown or the entity is null
   */
  ScriptVFXInstance attach(String effectId, IEntity entity, float scale, Map<String, Object> params);

  /**
   * @param id instance id from {@link ScriptVFXInstance#getId()}
   * @return the live effect with that id, or null
   */
  ScriptVFXInstance getInstance(int id);

  /**
   * @return every live effect on the server
   */
  ScriptVFXInstance[] getInstances();

  /**
   * @param entity entity to inspect
   * @return the live effects following the entity
   */
  ScriptVFXInstance[] getAttached(IEntity entity);

  /**
   * Ends every effect following an entity.
   *
   * @param entity entity whose effects end
   * @return number of effects ended
   */
  int killAttached(IEntity entity);

  /**
   * Ends an effect.
   *
   * @param id instance id from {@link ScriptVFXInstance#getId()}
   * @return true when a live effect had that id
   */
  boolean kill(int id);

  /**
   * Ends every effect on the server.
   */
  void clear();

  /**
   * @param effectId effect id
   * @return true when an effect with that id can be spawned
   */
  boolean hasEffect(String effectId);

  /**
   * @return ids of every effect that can be spawned, sorted
   */
  String[] getEffectIds();

  /**
   * Re-reads every effect file and sends the result to all players, like {@code /zsmod vfx reload}.
   *
   * @return number of loaded effects
   */
  int reload();
}
