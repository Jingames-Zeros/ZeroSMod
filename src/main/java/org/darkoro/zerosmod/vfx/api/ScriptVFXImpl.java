package org.darkoro.zerosmod.vfx.api;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.entity.Entity;
import net.minecraft.world.World;
import noppes.npcs.api.IWorld;
import noppes.npcs.api.entity.IEntity;
import org.darkoro.zerosmod.api.vfx.ScriptVFX;
import org.darkoro.zerosmod.api.vfx.ScriptVFXInstance;
import org.darkoro.zerosmod.api.vfx.VFXAPI;
import org.darkoro.zerosmod.vfx.server.ServerVFXInstance;
import org.darkoro.zerosmod.vfx.server.ServerVFXManager;

/**
 * The object scripts get from {@code ZSAPI.vfx()}: CNPC wrappers in, {@link VFXAPI} underneath.
 */
public final class ScriptVFXImpl implements ScriptVFX {

  public static final ScriptVFXImpl INSTANCE = new ScriptVFXImpl();

  private ScriptVFXImpl() {}

  @Override public ScriptVFXInstance spawn(String effectId, IWorld world, double x, double y, double z) {
    return spawn(effectId, world, x, y, z, 1.0f, null);
  }

  @Override public ScriptVFXInstance spawn(String effectId, IWorld world, double x, double y, double z, float scale) {
    return spawn(effectId, world, x, y, z, scale, null);
  }

  @Override public ScriptVFXInstance spawn(String effectId, IWorld world, double x, double y, double z, float scale,
      Map<String, Object> params) {
    World mcWorld = world == null ? null : world.getMCWorld();
    return VFXAPI.spawn(mcWorld, x, y, z, effectId, scale, VFXInstanceHandle.toJsonObject(params));
  }

  @Override public ScriptVFXInstance spawnAt(String effectId, IEntity entity, float scale) {
    Entity mcEntity = mcEntity(entity);
    if (mcEntity == null) {
      return null;
    }
    return VFXAPI.spawn(mcEntity.worldObj, mcEntity.posX, mcEntity.posY, mcEntity.posZ, effectId, scale);
  }

  @Override public ScriptVFXInstance attach(String effectId, IEntity entity, float scale) {
    return attach(effectId, entity, scale, null);
  }

  @Override public ScriptVFXInstance attach(String effectId, IEntity entity, float scale, Map<String, Object> params) {
    return VFXAPI.attach(mcEntity(entity), effectId, scale, VFXInstanceHandle.toJsonObject(params));
  }

  @Override public ScriptVFXInstance getInstance(int id) {
    return VFXAPI.getInstance(id);
  }

  @Override public ScriptVFXInstance[] getInstances() {
    List<ScriptVFXInstance> list = VFXAPI.getInstances();
    return list.toArray(new ScriptVFXInstance[0]);
  }

  @Override public ScriptVFXInstance[] getAttached(IEntity entity) {
    Entity mcEntity = mcEntity(entity);
    List<ScriptVFXInstance> out = new ArrayList<ScriptVFXInstance>();
    if (mcEntity != null) {
      for (ServerVFXInstance inst : ServerVFXManager.getInstance().getAllInstances()) {
        if (!inst.isDead() && inst.getAttachedEntity() == mcEntity) {
          out.add(VFXInstanceHandle.of(inst));
        }
      }
    }
    return out.toArray(new ScriptVFXInstance[0]);
  }

  @Override public int killAttached(IEntity entity) {
    int killed = 0;
    for (ScriptVFXInstance inst : getAttached(entity)) {
      inst.kill();
      killed++;
    }
    return killed;
  }

  @Override public boolean kill(int id) {
    return VFXAPI.kill(id);
  }

  @Override public void clear() {
    VFXAPI.clear();
  }

  @Override public boolean hasEffect(String effectId) {
    return VFXAPI.hasEffect(effectId);
  }

  @Override public String[] getEffectIds() {
    return VFXAPI.getEffectIds().toArray(new String[0]);
  }

  @Override public int reload() {
    return VFXAPI.reload();
  }

  private static Entity mcEntity(IEntity entity) {
    return entity == null ? null : entity.getMCEntity();
  }
}
