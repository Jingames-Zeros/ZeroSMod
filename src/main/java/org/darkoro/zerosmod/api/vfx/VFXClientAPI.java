package org.darkoro.zerosmod.api.vfx;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.entity.Entity;
import net.minecraft.world.World;
import org.darkoro.zerosmod.vfx.client.vfx.ComponentRegistry;
import org.darkoro.zerosmod.vfx.client.vfx.VFXInstance;
import org.darkoro.zerosmod.vfx.client.vfx.VFXRegistry;
import org.darkoro.zerosmod.vfx.client.vfx.particle.ModuleRegistry;

/**
 * Client-only extension points of the visual effects engine, for other mods (Java).
 * <p>
 * Register new JSON component types and particle modules during client init, before effects are compiled:
 * <pre>
 * VFXClientAPI.registerComponent("mymod_laser_grid", json -&gt; new MyLaserGridComponent(json));
 * VFXClientAPI.registerModule("mymod_spiral", json -&gt; (pool, ctx) -&gt; {
 *     for (int i = 0; i &lt; pool.count; i++) pool.vy[i] += 2f * ctx.dt;
 * });
 * </pre>
 * Effects using unknown types are still loaded: the unknown part is skipped and reported, with a suggestion
 * when the name looks like a typo of a known type.
 */
@SideOnly(Side.CLIENT)
public final class VFXClientAPI {

  private VFXClientAPI() {}

  /**
   * Registers (or replaces) a component type usable as {@code "type"} in an effect's {@code components}.
   *
   * @param type JSON type name, case-insensitive
   * @param parser builds the component from its JSON object
   */
  public static void registerComponent(String type, ComponentRegistry.Parser parser) {
    ComponentRegistry.register(type, parser);
  }

  /**
   * Registers (or replaces) a particle behaviour usable as {@code "type"} in an emitter's {@code modules}.
   *
   * @param type JSON type name, case-insensitive
   * @param parser builds the module from its JSON object
   */
  public static void registerModule(String type, ModuleRegistry.Parser parser) {
    ModuleRegistry.register(type, parser);
  }

  /**
   * Shows an effect on this client only (not tracked by the server, not seen by other players).
   *
   * @param effectId effect id
   * @param world client world
   * @param x world X
   * @param y world Y
   * @param z world Z
   * @param scale size multiplier, 1 is the designed size
   * @return the local instance, or null when the effect is unknown on this client
   */
  public static VFXInstance spawnLocal(String effectId, World world, double x, double y, double z, float scale) {
    return VFXRegistry.spawn(effectId, world, x, y, z, scale);
  }

  /**
   * Shows an effect following an entity on this client only.
   *
   * @param effectId effect id
   * @param entity entity to follow
   * @param scale size multiplier, 1 is the designed size
   * @return the local instance, or null when the effect is unknown on this client
   */
  public static VFXInstance attachLocal(String effectId, Entity entity, float scale) {
    return VFXRegistry.attach(effectId, entity, scale);
  }

  /**
   * Recompiles the effects bundled in the jars, e.g. after registering new component types late.
   *
   * @return number of compiled effects
   */
  public static int reloadBundledEffects() {
    return VFXRegistry.loadBundled();
  }
}
