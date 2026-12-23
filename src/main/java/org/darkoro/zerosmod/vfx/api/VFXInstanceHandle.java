package org.darkoro.zerosmod.vfx.api;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.lang.reflect.Array;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.entity.Entity;
import noppes.npcs.api.entity.IEntity;
import org.darkoro.zerosmod.api.vfx.ScriptVFXInstance;
import org.darkoro.zerosmod.vfx.client.vfx.VFXDiagnostics;
import org.darkoro.zerosmod.vfx.server.ServerVFXInstance;

/**
 * {@link ScriptVFXInstance} backed by a server instance. Scripts only see the published interface methods,
 * not the tracking internals of {@link ServerVFXInstance}.
 */
public final class VFXInstanceHandle implements ScriptVFXInstance {

  private final ServerVFXInstance instance;

  private VFXInstanceHandle(ServerVFXInstance instance) {
    this.instance = instance;
  }

  public static ScriptVFXInstance of(ServerVFXInstance instance) {
    return instance == null ? null : new VFXInstanceHandle(instance);
  }

  /** Wraps a just-spawned instance, applying spawn-time parameter overrides. */
  public static ScriptVFXInstance withParams(ServerVFXInstance instance, JsonObject params) {
    if (instance == null) {
      return null;
    }
    if (params != null && !params.entrySet().isEmpty() && !instance.applyParams(params)) {
      VFXDiagnostics.warn(instance.getBaseEffectId(), "parameters " + params + " could not be applied");
    }
    return new VFXInstanceHandle(instance);
  }

  /** Handles for the live instances of a collection. */
  public static List<ScriptVFXInstance> live(Collection<ServerVFXInstance> instances) {
    List<ScriptVFXInstance> out = new ArrayList<ScriptVFXInstance>();
    for (ServerVFXInstance inst : instances) {
      if (!inst.isDead()) {
        out.add(new VFXInstanceHandle(inst));
      }
    }
    return out;
  }

  public ServerVFXInstance getServerInstance() {
    return instance;
  }

  @Override public int getId() {
    return instance.getVirtualId();
  }

  @Override public String getEffectId() {
    return instance.getEffectId();
  }

  @Override public String getBaseEffectId() {
    return instance.getBaseEffectId();
  }

  @Override public boolean isAlive() {
    return !instance.isDead();
  }

  @Override public void kill() {
    instance.kill();
  }

  @Override public ScriptVFXInstance setPosition(double x, double y, double z) {
    instance.setPosition(x, y, z);
    return this;
  }

  @Override public double getX() {
    return instance.getPosX();
  }

  @Override public double getY() {
    return instance.getPosY();
  }

  @Override public double getZ() {
    return instance.getPosZ();
  }

  @Override public int getDimension() {
    return instance.getDimensionId();
  }

  @Override public ScriptVFXInstance setVelocity(double vx, double vy, double vz) {
    instance.setVelocity(vx, vy, vz);
    return this;
  }

  @Override public double getVelocityX() {
    return instance.getMotionX();
  }

  @Override public double getVelocityY() {
    return instance.getMotionY();
  }

  @Override public double getVelocityZ() {
    return instance.getMotionZ();
  }

  @Override public ScriptVFXInstance setRotation(float yaw, float pitch, float roll) {
    instance.setRotation(yaw, pitch, roll);
    return this;
  }

  @Override public float getYaw() {
    return instance.getYaw();
  }

  @Override public float getPitch() {
    return instance.getPitch();
  }

  @Override public float getRoll() {
    return instance.getRoll();
  }

  @Override public ScriptVFXInstance setRotationVelocity(float yawPerTick, float pitchPerTick, float rollPerTick) {
    instance.setRotationVelocity(yawPerTick, pitchPerTick, rollPerTick);
    return this;
  }

  @Override public ScriptVFXInstance setScale(float scale) {
    instance.setScale(scale);
    return this;
  }

  @Override public float getScale() {
    return instance.getScale();
  }

  @Override public ScriptVFXInstance setColor(int rgb) {
    instance.setColor(rgb);
    return this;
  }

  @Override public ScriptVFXInstance setColor(float red, float green, float blue) {
    instance.setColor(red, green, blue);
    return this;
  }

  @Override public int getColor() {
    return instance.getColorOverride();
  }

  @Override public ScriptVFXInstance setDuration(int ticks) {
    instance.setDuration(ticks);
    return this;
  }

  @Override public int getDuration() {
    return instance.getDuration();
  }

  @Override public int getAge() {
    return instance.getAge();
  }

  @Override public ScriptVFXInstance setLoop(boolean loop) {
    instance.setLoop(loop);
    return this;
  }

  @Override public boolean isLoop() {
    return instance.isLoop();
  }

  @Override public ScriptVFXInstance setTrackingRadius(double radius) {
    instance.setTrackingRadius(radius);
    return this;
  }

  @Override public double getTrackingRadius() {
    return instance.getTrackingRadius();
  }

  @Override public ScriptVFXInstance attachTo(IEntity entity) {
    Entity mcEntity = entity == null ? null : entity.getMCEntity();
    if (mcEntity != null) {
      instance.attachTo(mcEntity);
    }
    return this;
  }

  @Override public ScriptVFXInstance detach() {
    instance.detach();
    return this;
  }

  @Override public boolean isAttached() {
    return instance.getAttachedEntity() != null;
  }

  @Override public ScriptVFXInstance setOffset(double x, double y, double z) {
    instance.setOffset(x, y, z);
    return this;
  }

  @Override public ScriptVFXInstance setParams(Map<String, Object> params) {
    JsonObject json = toJsonObject(params);
    if (!json.entrySet().isEmpty() && !instance.applyParams(json)) {
      VFXDiagnostics.warn(instance.getBaseEffectId(), "parameters " + json + " could not be applied");
    }
    return this;
  }

  @Override public ScriptVFXInstance setParam(String name, Object value) {
    if (name == null) {
      return this;
    }
    Map<String, Object> single = new TreeMap<String, Object>();
    single.put(name, value);
    return setParams(single);
  }

  @Override public String getParams() {
    return instance.getParams().toString();
  }

  @Override public boolean equals(Object o) {
    return o instanceof VFXInstanceHandle && ((VFXInstanceHandle) o).instance == instance;
  }

  @Override public int hashCode() {
    return instance.getVirtualId();
  }

  @Override public String toString() {
    return "VFX#" + instance.getVirtualId() + "[" + instance.getEffectId() + "]";
  }

  /**
   * Converts script values (Java maps, lists and arrays, or script objects exposed as maps) to JSON.
   * A map whose keys are 0..n-1 (a script array) becomes a JSON array.
   */
  public static JsonObject toJsonObject(Map<String, ?> map) {
    JsonObject out = new JsonObject();
    if (map == null) {
      return out;
    }
    for (Map.Entry<String, ?> e : map.entrySet()) {
      if (e.getKey() != null) {
        out.add(String.valueOf(e.getKey()), toJson(e.getValue()));
      }
    }
    return out;
  }

  static JsonElement toJson(Object value) {
    if (value == null) {
      return JsonNull.INSTANCE;
    }
    if (value instanceof JsonElement) {
      return (JsonElement) value;
    }
    if (value instanceof Boolean) {
      return new JsonPrimitive((Boolean) value);
    }
    if (value instanceof Number) {
      double d = ((Number) value).doubleValue();
      return d == Math.rint(d) && Math.abs(d) < 1e15 ? new JsonPrimitive((long) d) : new JsonPrimitive(d);
    }
    if (value instanceof CharSequence) {
      String s = value.toString();
      String t = s.trim();
      if (t.startsWith("[") || t.startsWith("{")) {
        try {
          return new JsonParser().parse(t);
        } catch (RuntimeException ignored) {
          // not JSON: keep it as a string
        }
      }
      return new JsonPrimitive(s);
    }
    if (value instanceof Map) {
      Map<?, ?> map = (Map<?, ?>) value;
      if (isArrayLike(map)) {
        JsonArray array = new JsonArray();
        for (int i = 0; i < map.size(); i++) {
          Object v = map.containsKey(String.valueOf(i)) ? map.get(String.valueOf(i)) : map.get(i);
          array.add(toJson(v));
        }
        return array;
      }
      JsonObject obj = new JsonObject();
      for (Map.Entry<?, ?> e : map.entrySet()) {
        obj.add(String.valueOf(e.getKey()), toJson(e.getValue()));
      }
      return obj;
    }
    if (value instanceof Iterable) {
      JsonArray array = new JsonArray();
      for (Object v : (Iterable<?>) value) {
        array.add(toJson(v));
      }
      return array;
    }
    if (value.getClass().isArray()) {
      JsonArray array = new JsonArray();
      for (int i = 0; i < Array.getLength(value); i++) {
        array.add(toJson(Array.get(value, i)));
      }
      return array;
    }
    return new JsonPrimitive(value.toString());
  }

  private static boolean isArrayLike(Map<?, ?> map) {
    if (map.isEmpty()) {
      return false;
    }
    for (int i = 0; i < map.size(); i++) {
      if (!map.containsKey(String.valueOf(i)) && !map.containsKey(i)) {
        return false;
      }
    }
    return true;
  }
}
