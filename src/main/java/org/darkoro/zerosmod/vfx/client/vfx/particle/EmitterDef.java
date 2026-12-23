package org.darkoro.zerosmod.vfx.client.vfx.particle;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.darkoro.zerosmod.vfx.client.VFXSettings;
import org.darkoro.zerosmod.vfx.client.render.RenderState;
import org.darkoro.zerosmod.vfx.client.vfx.Easing;
import org.darkoro.zerosmod.vfx.client.vfx.JsonFields;
import org.darkoro.zerosmod.vfx.client.vfx.VFXDiagnostics;
import org.darkoro.zerosmod.vfx.client.vfx.VFXMaterial;
import org.darkoro.zerosmod.vfx.client.vfx.ValueSpec;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Immutable definition of a particle emitter, read from the JSON of the "emitter" component.
 * Describes how particles are born (spawn, shape, velocity), how they behave (modules), how they change over
 * their life (curves) and how they look (renderer + material); events spawn particles of child emitters.
 */
public final class EmitterDef {

    public enum ShapeType { POINT, SPHERE, RING, DISC, BOX, CONE, LINE }

    public enum VelocityMode { RADIAL, DIRECTION, CONE, NONE }

    public enum RenderMode { BILLBOARD, STRETCHED, TRAIL, HORIZONTAL, MESH }

    /** Procedural shapes of the particle shader (index passed to the shader). */
    public enum Sprite { SOFT, SPARK, RING, STAR, SMOKE, TEXTURE, SQUARE, SHARD, FLAME }

    public enum EventTrigger { DEATH, COLLISION, SPAWN }

    // Spawn
    public int capacity = 512;
    public ValueSpec rate = null;           // particles per second over the component progress
    public int[][] bursts = new int[0][];   // [tick, count]
    public int spawnTicks = -1;             // how many ticks it emits for (-1 = the whole component lifetime)
    public boolean optional = false;
    public VFXSettings.Quality minQuality = null;

    // Shape
    public ShapeType shape = ShapeType.POINT;
    public float radius = 1f;
    public boolean shell = false;
    public float[] boxSize = {1f, 1f, 1f};
    public float[] axis = {0f, 1f, 0f};
    public float coneAngle = 25f;
    public float[] offset = {0f, 0f, 0f};
    public float[] lineEnd = {0f, 3f, 0f};
    /** Line end evaluated at spawn time (expressions over the instance variables), or null. */
    public ValueSpec lineEndSpec = null;

    // Velocity
    public VelocityMode velocityMode = VelocityMode.RADIAL;
    public float[] speed = {1f, 2f};
    public float[] direction = {0f, 1f, 0f};
    public float spread = 0f;
    public float inheritVelocity = 0f;
    public boolean localSpace = false;

    // Life and initial look
    public float[] life = {1f, 1.5f};
    public float[] size = {0.15f, 0.25f};
    public float[] rotation = {0f, 360f};
    public float[] spin = {0f, 0f};
    public float[] color = {1f, 1f, 1f};
    public float[] colorB = null;           // if present: random colour between color and colorB
    public float intensity = 1f;            // HDR colour multiplier (above 1 it glows)
    /** Spawn colour bound to an instance tint ("tint"/"tintMix"). */
    public org.darkoro.zerosmod.vfx.client.vfx.VFXTint tint = org.darkoro.zerosmod.vfx.client.vfx.VFXTint.OFF;

    // Curves over the particle life (p = age / life)
    public ValueSpec sizeOverLife = null;
    public ValueSpec alphaOverLife = null;
    public ValueSpec colorOverLife = null;
    public ValueSpec speedOverLife = null;

    // Behaviour
    public List<ParticleModule> forces = new ArrayList<>();
    public List<ParticleModule> afterIntegrate = new ArrayList<>();

    // Drawing
    public RenderMode renderMode = RenderMode.BILLBOARD;
    public Sprite sprite = Sprite.SOFT;
    public float stretch = 0.08f;           // stretch per block/second (STRETCHED)
    public int trailLength = 0;
    public float trailWidth = 1f;           // size multiplier along the trail
    public int flipCols = 1, flipRows = 1;
    public float flipFps = 0f;              // 0 = frame picked from the particle life
    public boolean flipRandomStart = false;
    public String meshType = "LOW_POLY_ROCK";
    public boolean lit = false;             // colour multiplied by the world light
    public VFXMaterial material = new VFXMaterial(null, RenderState.BlendMode.ADDITIVE).setSoftFade(0.35f);

    // Events
    public final List<Event> events = new ArrayList<>();

    public static final class Event {
        public EventTrigger trigger = EventTrigger.DEATH;
        public int count = 1;
        public float chance = 1f;
        public float inherit = 0f;
        public int maxPerParticle = 4;
        public EmitterDef child;
    }

    public List<ParticleModule> allModules() {
        List<ParticleModule> all = new ArrayList<>(forces);
        all.addAll(afterIntegrate);
        return Collections.unmodifiableList(all);
    }

    public boolean needsTrail() {
        return renderMode == RenderMode.TRAIL && trailLength > 1;
    }

    // ------------------------------------------------------------------
    // Parsing
    // ------------------------------------------------------------------

    public static EmitterDef parse(JsonObject o, String path) {
        return parse(o, path, 0);
    }

    private static EmitterDef parse(JsonObject o, String path, int depth) {
        EmitterDef d = new EmitterDef();
        d.capacity = Math.max(1, Math.min(16384, JsonFields.i(o, "capacity", JsonFields.i(o, "maxParticles", 512))));
        d.optional = JsonFields.b(o, "optional", false);
        if (JsonFields.has(o, "minQuality")) {
            d.minQuality = VFXSettings.Quality.parse(o.get("minQuality").getAsString(), null);
        }

        // --- spawn
        JsonObject spawn = JsonFields.obj(o, "spawn");
        JsonObject s = spawn != null ? spawn : o;
        if (JsonFields.has(s, "rate")) d.rate = ValueSpec.parse(s.get("rate"));
        if (JsonFields.has(s, "bursts")) {
            JsonArray arr = s.getAsJsonArray("bursts");
            List<int[]> list = new ArrayList<>();
            for (JsonElement e : arr) {
                if (e.isJsonArray() && e.getAsJsonArray().size() >= 2) {
                    list.add(new int[]{e.getAsJsonArray().get(0).getAsInt(), e.getAsJsonArray().get(1).getAsInt()});
                } else if (e.isJsonPrimitive()) {
                    list.add(new int[]{0, e.getAsInt()});
                }
            }
            d.bursts = list.toArray(new int[0][]);
        } else if (JsonFields.has(s, "burst")) {
            d.bursts = new int[][]{{0, JsonFields.i(s, "burst", 0)}};
        }
        d.spawnTicks = JsonFields.i(s, "duration", JsonFields.i(s, "spawnTicks", -1));
        if (d.rate == null && d.bursts.length == 0) d.rate = ValueSpec.constant(20f);

        // --- shape
        JsonElement shapeEl = o.get("shape");
        if (shapeEl != null && shapeEl.isJsonPrimitive()) {
            d.shape = parseEnum(ShapeType.class, shapeEl.getAsString(), ShapeType.POINT);
        } else if (shapeEl != null && shapeEl.isJsonObject()) {
            JsonObject sh = shapeEl.getAsJsonObject();
            d.shape = parseEnum(ShapeType.class, JsonFields.s(sh, "type", "sphere"), ShapeType.SPHERE);
            d.radius = JsonFields.f(sh, "radius", d.radius);
            d.shell = JsonFields.b(sh, "shell", false) || JsonFields.b(sh, "surface", false);
            d.boxSize = JsonFields.vec3(sh, "size", d.boxSize);
            d.axis = JsonFields.normalize(JsonFields.vec3(sh, "axis", d.axis));
            d.coneAngle = JsonFields.f(sh, "angle", d.coneAngle);
            d.offset = JsonFields.vec3(sh, "offset", d.offset);
            JsonElement end = sh.get("end");
            if (end != null && (end.isJsonObject() || (end.isJsonPrimitive() && end.getAsJsonPrimitive().isString()))) {
                d.lineEndSpec = ValueSpec.parse(end);
                if (d.lineEndSpec.getDimension() != 3) {
                    throw new IllegalArgumentException("shape.end: 3 components needed, found " + d.lineEndSpec.getDimension());
                }
            } else {
                d.lineEnd = JsonFields.vec3(sh, "end", d.lineEnd);
            }
        }
        d.offset = JsonFields.vec3(o, "offset", d.offset);

        // --- velocity
        JsonObject vel = JsonFields.obj(o, "velocity");
        if (vel != null) {
            d.velocityMode = parseEnum(VelocityMode.class, JsonFields.s(vel, "mode", "radial"), VelocityMode.RADIAL);
            d.speed = JsonFields.range(vel, "speed", d.speed[0], d.speed[1]);
            d.direction = JsonFields.normalize(JsonFields.vec3(vel, "direction", d.direction));
            d.spread = JsonFields.f(vel, "spread", d.spread);
            if (JsonFields.has(vel, "direction") && !JsonFields.has(vel, "mode")) d.velocityMode = VelocityMode.DIRECTION;
        } else {
            d.speed = JsonFields.range(o, "speed", d.speed[0], d.speed[1]);
        }
        d.inheritVelocity = JsonFields.f(o, "inheritVelocity", 0f);
        d.localSpace = JsonFields.b(o, "localSpace", false);

        // --- life and initial look
        d.life = JsonFields.range(o, "life", d.life[0], d.life[1]);
        d.size = JsonFields.range(o, "size", d.size[0], d.size[1]);
        d.rotation = JsonFields.range(o, "rotation", d.rotation[0], d.rotation[1]);
        d.spin = JsonFields.range(o, "spin", d.spin[0], d.spin[1]);
        d.intensity = JsonFields.f(o, "intensity", 1f);
        d.tint = org.darkoro.zerosmod.vfx.client.vfx.VFXTint.parse(o);
        JsonElement col = o.get("color");
        if (col != null && col.isJsonObject() && col.getAsJsonObject().has("random")) {
            JsonArray two = col.getAsJsonObject().getAsJsonArray("random");
            d.color = JsonFields.vec3(two.get(0), "color.random[0]");
            d.colorB = JsonFields.vec3(two.get(1), "color.random[1]");
        } else if (col != null) {
            d.color = JsonFields.vec3(col, "color");
        }

        // --- curves over life
        d.sizeOverLife = curve(o, "sizeOverLife", path);
        d.alphaOverLife = curve(o, "alphaOverLife", path);
        d.colorOverLife = curve(o, "colorOverLife", path);
        d.speedOverLife = curve(o, "speedOverLife", path);
        if (d.colorOverLife != null && d.colorOverLife.getDimension() < 3) {
            VFXDiagnostics.warn(path + " -> colorOverLife", "3 components needed (r,g,b): curve ignored");
            d.colorOverLife = null;
        }
        if (d.alphaOverLife == null) {
            // Pleasant default: quick fade in, soft fade out
            d.alphaOverLife = ValueSpec.keys(Easing.LINEAR, new float[]{0f, 0.08f, 0.6f, 1f}, new float[]{0f, 1f, 0.8f, 0f});
        }

        // --- modules
        if (JsonFields.has(o, "modules")) {
            JsonArray mods = o.getAsJsonArray("modules");
            for (int i = 0; i < mods.size(); i++) {
                String mpath = path + " -> modules[" + i + "]";
                JsonElement e = mods.get(i);
                if (!e.isJsonObject()) {
                    VFXDiagnostics.warn(mpath, "module ignored: expected an object");
                    continue;
                }
                JsonObject mo = e.getAsJsonObject();
                String type = JsonFields.s(mo, "type", "");
                if (!JsonFields.b(mo, "enabled", true)) continue;
                ModuleRegistry.Parser parser = ModuleRegistry.get(type);
                if (parser == null) {
                    String hint = ModuleRegistry.suggest(type);
                    VFXDiagnostics.warn(mpath, "unknown module '" + type + "'"
                        + (hint != null ? ", did you mean '" + hint + "'?" : ". Available: " + ModuleRegistry.types()));
                    continue;
                }
                try {
                    ParticleModule m = parser.parse(mo);
                    if (m.afterIntegrate()) d.afterIntegrate.add(m); else d.forces.add(m);
                } catch (Exception ex) {
                    VFXDiagnostics.warn(mpath + " (" + type + ")", "module skipped: " + ex.getMessage());
                }
            }
        }

        // --- drawing
        JsonObject render = JsonFields.obj(o, "render");
        JsonObject r = render != null ? render : o;
        d.renderMode = parseEnum(RenderMode.class, JsonFields.s(r, "mode", "billboard"), RenderMode.BILLBOARD);
        Sprite defaultSprite = d.renderMode == RenderMode.STRETCHED || d.renderMode == RenderMode.TRAIL ? Sprite.SPARK : Sprite.SOFT;
        String spriteName = JsonFields.s(r, "sprite", null);
        if (spriteName == null && render != null && JsonFields.has(render, "shape") && render.get("shape").isJsonPrimitive()) {
            spriteName = render.get("shape").getAsString();
        }
        d.sprite = spriteName != null ? parseEnum(Sprite.class, spriteName, defaultSprite) : defaultSprite;
        d.stretch = JsonFields.f(r, "stretch", d.stretch);
        d.trailLength = Math.max(0, Math.min(32, JsonFields.i(r, "trailLength", d.renderMode == RenderMode.TRAIL ? 8 : 0)));
        d.trailWidth = JsonFields.f(r, "trailWidth", 1f);
        d.meshType = JsonFields.s(r, "mesh", d.meshType).toUpperCase();
        d.lit = JsonFields.b(r, "lit", JsonFields.b(o, "lit", false));
        JsonObject flip = JsonFields.obj(r, "flipbook");
        if (flip != null) {
            d.flipCols = Math.max(1, JsonFields.i(flip, "cols", 1));
            d.flipRows = Math.max(1, JsonFields.i(flip, "rows", 1));
            d.flipFps = JsonFields.f(flip, "fps", 0f);
            d.flipRandomStart = JsonFields.b(flip, "randomStart", false);
        }
        if (d.sprite == Sprite.SMOKE) {
            // Smoke blends "over" by default, does not glow and takes the world light
            d.material.setBlend(RenderState.BlendMode.NORMAL).setGlow(0f);
            d.lit = JsonFields.b(r, "lit", JsonFields.b(o, "lit", true));
        }
        if (d.renderMode == RenderMode.MESH) {
            d.material.setBlend(RenderState.BlendMode.NORMAL).setDepthWrite(true).setGlow(0f);
        }
        d.material.read(JsonFields.obj(o, "material"));
        if (d.material.getTexture() != null && spriteName == null) {
            d.sprite = Sprite.TEXTURE;
        }

        // --- events
        if (JsonFields.has(o, "events") && depth < 2) {
            JsonArray evs = o.getAsJsonArray("events");
            for (int i = 0; i < evs.size(); i++) {
                String epath = path + " -> events[" + i + "]";
                try {
                    JsonObject eo = evs.get(i).getAsJsonObject();
                    Event ev = new Event();
                    ev.trigger = parseEnum(EventTrigger.class, JsonFields.s(eo, "on", "death"), EventTrigger.DEATH);
                    ev.count = Math.max(1, JsonFields.i(eo, "count", 1));
                    ev.chance = JsonFields.f(eo, "chance", 1f);
                    ev.inherit = JsonFields.f(eo, "inherit", JsonFields.f(eo, "inheritVelocity", 0f));
                    ev.maxPerParticle = JsonFields.i(eo, "maxPerParticle", 4);
                    JsonObject child = JsonFields.obj(eo, "emitter");
                    if (child == null) child = JsonFields.obj(eo, "spawn");
                    if (child == null) throw new IllegalArgumentException("missing 'emitter' (the children definition)");
                    if (!child.has("spawn") && !child.has("rate") && !child.has("burst") && !child.has("bursts")) {
                        child.addProperty("rate", 0);
                    }
                    ev.child = parse(child, epath + " -> emitter", depth + 1);
                    ev.child.rate = null;
                    ev.child.bursts = new int[0][];
                    d.events.add(ev);
                } catch (Exception ex) {
                    VFXDiagnostics.warn(epath, "event ignored: " + ex.getMessage());
                }
            }
        }
        return d;
    }

    private static ValueSpec curve(JsonObject o, String name, String path) {
        if (!JsonFields.has(o, name)) return null;
        JsonElement e = o.get(name);
        try {
            if (e.isJsonObject() && e.getAsJsonObject().has("gradient")) {
                // Gradient: alias of keys
                JsonObject g = new JsonObject();
                g.add("keys", e.getAsJsonObject().get("gradient"));
                if (e.getAsJsonObject().has("easing")) g.add("easing", e.getAsJsonObject().get("easing"));
                return ValueSpec.parse(g);
            }
            return ValueSpec.parse(e);
        } catch (Exception ex) {
            VFXDiagnostics.warn(path + " -> " + name, "curve ignored: " + ex.getMessage());
            return null;
        }
    }

    static <E extends Enum<E>> E parseEnum(Class<E> type, String name, E def) {
        if (name == null) return def;
        try {
            return Enum.valueOf(type, name.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            VFXDiagnostics.warn(type.getSimpleName(), "unknown value '" + name + "', using " + def);
            return def;
        }
    }
}
