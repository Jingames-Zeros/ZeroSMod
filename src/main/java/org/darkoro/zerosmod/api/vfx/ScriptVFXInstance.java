package org.darkoro.zerosmod.api.vfx;

import java.util.Map;
import noppes.npcs.api.entity.IEntity;

/**
 * A visual effect spawned on the server, from {@link ScriptVFX} or {@link VFXAPI}.
 * <p>
 * The server tracks the effect and sends it to the players within its tracking radius; every setter is
 * synced to them on the next tick. Setters return this handle, so calls can be chained:
 * <pre>
 * var fx = ZSAPI.vfx().spawn("solar_flare", npc.getWorld(), npc.getX(), npc.getY() + 1, npc.getZ(), 2.0);
 * fx.setVelocity(0, 0.1, 0).setRotationVelocity(5, 0, 0);
 * </pre>
 * Once the effect has ended ({@link #isAlive()} is false) the setters have no visible effect.
 */
public interface ScriptVFXInstance {

  /**
   * @return numeric id of this effect instance, usable with {@link ScriptVFX#getInstance(int)}
   */
  int getId();

  /**
   * @return id of the effect definition, for example {@code "solar_flare"}; a parameter variant has the
   *     form {@code "solar_flare@1a2b3c"}
   */
  String getEffectId();

  /**
   * @return id of the effect definition this instance was spawned from, without parameter variants
   */
  String getBaseEffectId();

  /**
   * @return false once the effect has ended or was killed
   */
  boolean isAlive();

  /**
   * Ends the effect. Particles already in the air finish their life on clients.
   */
  void kill();

  /**
   * Moves the effect. Ignored while attached to an entity (use {@link #setOffset} instead).
   *
   * @param x world X
   * @param y world Y
   * @param z world Z
   * @return this handle
   */
  ScriptVFXInstance setPosition(double x, double y, double z);

  /**
   * @return world X of the effect
   */
  double getX();

  /**
   * @return world Y of the effect
   */
  double getY();

  /**
   * @return world Z of the effect
   */
  double getZ();

  /**
   * @return dimension id the effect is in
   */
  int getDimension();

  /**
   * Makes the effect move by itself every tick (clients extrapolate the movement, no extra traffic).
   * Ignored while attached to an entity.
   *
   * @param vx blocks per tick along X
   * @param vy blocks per tick along Y
   * @param vz blocks per tick along Z
   * @return this handle
   */
  ScriptVFXInstance setVelocity(double vx, double vy, double vz);

  /**
   * @return velocity along X in blocks per tick
   */
  double getVelocityX();

  /**
   * @return velocity along Y in blocks per tick
   */
  double getVelocityY();

  /**
   * @return velocity along Z in blocks per tick
   */
  double getVelocityZ();

  /**
   * Rotates the effect.
   *
   * @param yaw degrees around the vertical axis
   * @param pitch degrees up/down
   * @param roll degrees around the forward axis
   * @return this handle
   */
  ScriptVFXInstance setRotation(float yaw, float pitch, float roll);

  /**
   * @return yaw in degrees
   */
  float getYaw();

  /**
   * @return pitch in degrees
   */
  float getPitch();

  /**
   * @return roll in degrees
   */
  float getRoll();

  /**
   * Makes the effect spin by itself. Ignored while attached to an entity.
   *
   * @param yawPerTick degrees per tick around the vertical axis
   * @param pitchPerTick degrees per tick up/down
   * @param rollPerTick degrees per tick around the forward axis
   * @return this handle
   */
  ScriptVFXInstance setRotationVelocity(float yawPerTick, float pitchPerTick, float rollPerTick);

  /**
   * @param scale size multiplier, 1 is the size the effect was designed for
   * @return this handle
   */
  ScriptVFXInstance setScale(float scale);

  /**
   * @return size multiplier
   */
  float getScale();

  /**
   * Tints the effect. Applies to the components that support a tint (meshes, beams, lightning, shockwaves,
   * ground decals and legacy particles); emitters and trails keep their own colours.
   *
   * @param rgb colour as {@code 0xRRGGBB}, or -1 for the effect's own colours
   * @return this handle
   */
  ScriptVFXInstance setColor(int rgb);

  /**
   * Tints the effect, see {@link #setColor(int)}.
   *
   * @param red red, 0 to 1
   * @param green green, 0 to 1
   * @param blue blue, 0 to 1
   * @return this handle
   */
  ScriptVFXInstance setColor(float red, float green, float blue);

  /**
   * @return tint as {@code 0xRRGGBB}, or -1 when the effect uses its own colours
   */
  int getColor();

  /**
   * Changes how long the effect lasts. Affects the server lifetime; clients that already show the effect
   * keep the duration they received when it appeared.
   *
   * @param ticks duration in ticks
   * @return this handle
   */
  ScriptVFXInstance setDuration(int ticks);

  /**
   * @return duration in ticks
   */
  int getDuration();

  /**
   * @return ticks since the effect was spawned
   */
  int getAge();

  /**
   * @param loop true to repeat the effect until killed
   * @return this handle
   */
  ScriptVFXInstance setLoop(boolean loop);

  /**
   * @return true when the effect repeats until killed
   */
  boolean isLoop();

  /**
   * @param radius blocks around the effect within which players see it (8 to 1024)
   * @return this handle
   */
  ScriptVFXInstance setTrackingRadius(double radius);

  /**
   * @return blocks around the effect within which players see it
   */
  double getTrackingRadius();

  /**
   * Makes the effect follow an entity, at about the middle of its height.
   * The effect ends when the entity dies.
   *
   * @param entity entity to follow
   * @return this handle
   */
  ScriptVFXInstance attachTo(IEntity entity);

  /**
   * Stops following the entity; the effect stays where it is.
   *
   * @return this handle
   */
  ScriptVFXInstance detach();

  /**
   * @return true while the effect follows an entity
   */
  boolean isAttached();

  /**
   * Offset from the followed entity's position (feet).
   *
   * @param x blocks along X
   * @param y blocks along Y
   * @param z blocks along Z
   * @return this handle
   */
  ScriptVFXInstance setOffset(double x, double y, double z);

  /**
   * Changes parameters declared in the effect's {@code "params"} block, for example its size or colour.
   * Values can be numbers, strings, booleans or arrays of numbers. The effect restarts its visuals with the
   * new values, keeping its position and age.
   * <p>
   * Each distinct set of values is a separate effect that players download once, so use parameters for
   * settings chosen at spawn time, not for values that change every tick.
   *
   * @param params parameter names and values, for example {@code {size: 4, fireColor: [1, 0.2, 0]}}
   * @return this handle
   */
  ScriptVFXInstance setParams(Map<String, Object> params);

  /**
   * Changes one parameter declared in the effect's {@code "params"} block. See {@link #setParams(Map)}.
   *
   * @param name parameter name, without the {@code $}
   * @param value number, string, boolean or array of numbers
   * @return this handle
   */
  ScriptVFXInstance setParam(String name, Object value);

  /**
   * @return the parameters set on this instance as a JSON object string, {@code "{}"} when none
   */
  String getParams();
}
