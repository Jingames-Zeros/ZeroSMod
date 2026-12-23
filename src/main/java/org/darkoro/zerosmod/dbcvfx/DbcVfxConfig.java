package org.darkoro.zerosmod.dbcvfx;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.darkoro.zerosmod.vfx.client.vfx.VFXTint;

/**
 * Server mapping of DBC visuals to VFX effects ({@code config/zerosmod/dbc_vfx.json}, synced to clients).
 * <p>
 * Pure data, safe on both sides: parsing never throws. Problems (unknown keys, modes or anchors, missing effect
 * lists, inheritance loops) are collected in {@link #problems()} and the affected kind falls back to a safe value
 * (usually {@link Mode#OFF}, which keeps DBC's own drawing).
 *
 * <pre>
 * { "version": 1, "enabled": true, "maxAttacks": 32, "maxDistance": 96,
 *   "kinds": {
 *     "ki.wave":  { "mode": "replace", "size2d": 1.0, "size3d": 0.5,
 *                   "replace": { "suppressOriginalParticles": true, "effects": [
 *                     { "effect": "zs_dbc:wave_body", "anchor": "beam" } ] },
 *                   "destroyer": { "replace": { "effects": [ ... ] } } },
 *     "ki.laser": { "mode": "replace", "size2d": 0.5, "inherit": "ki.wave" },
 *     "ki.explosion": { "replace": { "effects": [ ... ], "terrain": [
 *                   { "effect": "zs_dbc:explosion_pulse", "at": "center", "every": 10, "maxAlive": 3 } ] } },
 *     "charge.*": { "mode": "replace", "chargeAnchor": { "point": "front", "distance": 1.0, "height": 0.7 },
 *                   "replace": { ... } } } }
 * </pre>
 * {@code inherit} copies another kind's fields, then the kind's own fields override them; {@code "<family>.*"}
 * keys apply to every kind of the family without a key of its own.
 * <p>
 * Each kind is either drawn by DBC ({@code off}) or by the effects instead of DBC ({@code replace}): there is no mode
 * that draws both. Files of earlier builds may still say {@code "overlay"}, with {@code overlay} blocks and a
 * {@code glowCapture} switch: that mode is read as {@code replace} and the rest is ignored.
 */
public final class DbcVfxConfig {

    public static final int VERSION = 1;
    /** Default mapping bundled in the jar (also written as the server's default file). */
    public static final String DEFAULT_RESOURCE = "/assets/zerosmod/dbcvfx/dbc_vfx.json";

    /** How a kind is drawn. A client may only lower it ({@code replace} to {@code off}). */
    public enum Mode {
        /** DBC's original drawing only. */
        OFF,
        /** Effects instead of DBC's drawing. */
        REPLACE;

        /**
         * The mode of a name, or null. {@code "overlay"} (DBC's drawing with effects on top) was removed: files of
         * earlier builds that still ask for it get {@code replace}.
         */
        public static Mode parse(String name) {
            if (name == null) return null;
            switch (name.trim().toLowerCase(Locale.ROOT)) {
                case "off": return OFF;
                case "overlay":
                case "replace": return REPLACE;
                default: return null;
            }
        }

        /** The lower of two modes. */
        public static Mode min(Mode a, Mode b) {
            return a.ordinal() <= b.ordinal() ? a : b;
        }

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** Where an effect instance sits on the attack. */
    public enum Anchor {
        /** Front of the attack: the ball of a projectile, the head of a beam. */
        HEAD,
        /** Tail of a beam, oriented towards the head (local +Z); variables len/lenN give the length. */
        BEAM,
        /** Start point of the attack (the caster's hands). */
        ORIGIN,
        /** The caster (charge ball position for charges). */
        OWNER,
        /** One-shot at a world point (explosions, death fizzle); not driven. */
        IMPACT;

        public static Anchor parse(String name) {
            if (name == null) return null;
            try {
                return valueOf(name.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                return null;
            }
        }
    }

    /** Rotation of an effect instance. */
    public enum Orient {
        /** Local +Z along the flight direction. */
        FLIGHT,
        /** Only the horizontal heading (discs). */
        YAW,
        /** World axes. */
        NONE;

        public static Orient parse(String name) {
            if (name == null) return null;
            try {
                return valueOf(name.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                return null;
            }
        }
    }

    /** One effect instance of a kind. */
    public static final class EffectRef {
        public final String effect;
        public final Anchor anchor;
        /** Attack colour fed to the effect's "primary" tint ({@link VFXTint#PRIMARY} by default). */
        public final int tint;
        public final Orient orient;

        public EffectRef(String effect, Anchor anchor, int tint, Orient orient) {
            this.effect = effect;
            this.anchor = anchor;
            this.tint = tint;
            this.orient = orient;
        }

        @Override
        public String toString() {
            return effect + "@" + anchor.name().toLowerCase(Locale.ROOT);
        }
    }

    /** Where a terrain impact of a sphere around its caster lands. */
    public enum ContactPoint {
        /** On the ground straight below the centre; the instance scale is the radius of the disc cut into it. */
        CENTER,
        /** Where the edge of the sphere meets the terrain, a new direction each time; the scale is the radius. */
        EDGE;

        public static ContactPoint parse(String name) {
            if (name == null) return null;
            try {
                return valueOf(name.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                return null;
            }
        }
    }

    /**
     * One-shot effect started where a sphere around its caster (the explosion technique, the shield) touches the
     * terrain, on the ticks it touches it. {@code power} reaches the effect as the {@code power} variable.
     */
    public static final class TerrainRef {
        public final String effect;
        public final ContactPoint at;
        public final int tint;
        /** Ticks between two spawns (1 = every tick). */
        public final int every;
        /** Impacts per spawn. */
        public final int perTick;
        /** Most impacts of this entry playing at once for one attack. */
        public final int maxAlive;
        /** Power of the first impact and of the repeats (0..1). */
        public final float firstPower;
        public final float power;
        /**
         * -1: counted from the first tick the sphere touches the terrain. 0 or more: on the attack's own clock, on the
         * ticks where {@code age - phase} is a multiple of {@code every} (so impacts line up with effects that pulse
         * with the attack's age).
         */
        public final int phase;

        public TerrainRef(String effect, ContactPoint at, int tint, int every, int perTick, int maxAlive,
                          float firstPower, float power) {
            this(effect, at, tint, every, perTick, maxAlive, firstPower, power, -1);
        }

        public TerrainRef(String effect, ContactPoint at, int tint, int every, int perTick, int maxAlive,
                          float firstPower, float power, int phase) {
            this.phase = phase;
            this.effect = effect;
            this.at = at;
            this.tint = tint;
            this.every = every;
            this.perTick = perTick;
            this.maxAlive = maxAlive;
            this.firstPower = firstPower;
            this.power = power;
        }

        @Override
        public String toString() {
            return effect + "@" + at.name().toLowerCase(Locale.ROOT);
        }
    }

    /** Effects and switches of the replacement of a kind. */
    public static final class ModeBlock {
        public final List<EffectRef> effects;
        /** Skip DBC's client particles for this kind. */
        public final boolean suppressOriginalParticles;
        /** Impacts where the attack touches the terrain (the explosion technique). */
        public final List<TerrainRef> terrain;

        public ModeBlock(List<EffectRef> effects, boolean suppressOriginalParticles) {
            this(effects, suppressOriginalParticles, Collections.<TerrainRef>emptyList());
        }

        public ModeBlock(List<EffectRef> effects, boolean suppressOriginalParticles, List<TerrainRef> terrain) {
            this.effects = Collections.unmodifiableList(new ArrayList<>(effects));
            this.suppressOriginalParticles = suppressOriginalParticles;
            this.terrain = Collections.unmodifiableList(new ArrayList<>(terrain));
        }

        public boolean isEmpty() {
            return effects.isEmpty() && terrain.isEmpty();
        }
    }

    /** Resolved settings of one kind. */
    public static final class KindRule {
        public final DbcKind kind;
        public final Mode mode;
        public final float size2d;
        public final float size3d;
        /** Most attacks of this kind bound at once (0 = only the global cap). */
        public final int maxInstances;
        private final ModeBlock replace;
        private final ModeBlock destroyerReplace;
        public final EffectRef onDeath;
        public final boolean onDeathOnlyIfNoExplosion;
        /** Charge kinds: where the charge ball (and the attack released from it) sits relative to the caster. */
        public final DbcCastAnchor chargeAnchor;

        KindRule(DbcKind kind, Mode mode, float size2d, float size3d, int maxInstances, ModeBlock replace,
                 ModeBlock destroyerReplace, EffectRef onDeath, boolean onDeathOnlyIfNoExplosion,
                 DbcCastAnchor chargeAnchor) {
            this.kind = kind;
            this.mode = mode;
            this.size2d = size2d;
            this.size3d = size3d;
            this.maxInstances = maxInstances;
            this.replace = replace;
            this.destroyerReplace = destroyerReplace;
            this.onDeath = onDeath;
            this.onDeathOnlyIfNoExplosion = onDeathOnlyIfNoExplosion;
            this.chargeAnchor = chargeAnchor;
        }

        static KindRule off(DbcKind kind) {
            return new KindRule(kind, Mode.OFF, 1f, 1f, 0, null, null, null, true, DbcCastAnchor.defaultFor(kind));
        }

        /**
         * The block to use for a mode, or null when the mode has nothing to draw. A destroyer block overrides the
         * normal one for destroyer attacks.
         */
        public ModeBlock block(Mode mode, boolean destroyer) {
            if (mode == Mode.REPLACE) return destroyer && destroyerReplace != null ? destroyerReplace : replace;
            return null;
        }

        /**
         * The mode actually usable for this rule: replace without replacement effects falls back to off (DBC draws
         * the attack: it is never hidden without something in its place).
         */
        public Mode usableMode(Mode wanted, boolean destroyer) {
            if (wanted == Mode.REPLACE) {
                ModeBlock b = block(Mode.REPLACE, destroyer);
                if (b == null || b.effects.isEmpty()) return Mode.OFF;
            }
            return wanted;
        }
    }

    public final boolean enabled;
    public final int maxAttacks;
    public final float maxDistance;
    public final boolean explosionColorFromAttack;
    private final Map<DbcKind, KindRule> rules;
    private final List<String> problems;
    /** The JSON text this config was parsed from (sent to clients as is). */
    public final String source;

    private DbcVfxConfig(boolean enabled, int maxAttacks, float maxDistance, boolean explosionColorFromAttack,
                         Map<DbcKind, KindRule> rules, List<String> problems, String source) {
        this.enabled = enabled;
        this.maxAttacks = maxAttacks;
        this.maxDistance = maxDistance;
        this.explosionColorFromAttack = explosionColorFromAttack;
        this.rules = rules;
        this.problems = Collections.unmodifiableList(problems);
        this.source = source;
    }

    /** Rule of a kind (never null; kinds without a key are {@link Mode#OFF}). */
    public KindRule rule(DbcKind kind) {
        KindRule r = rules.get(kind);
        return r != null ? r : KindRule.off(kind);
    }

    /** Problems found while parsing (empty for a clean file). */
    public List<String> problems() {
        return problems;
    }

    /** Every effect id referenced by the mapping (for validation). */
    public List<String> referencedEffects() {
        List<String> ids = new ArrayList<>();
        for (KindRule r : rules.values()) {
            for (boolean d : new boolean[]{false, true}) {
                ModeBlock b = r.block(Mode.REPLACE, d);
                if (b == null) continue;
                for (EffectRef ref : b.effects) if (!ids.contains(ref.effect)) ids.add(ref.effect);
                for (TerrainRef ref : b.terrain) if (!ids.contains(ref.effect)) ids.add(ref.effect);
            }
            if (r.onDeath != null && !ids.contains(r.onDeath.effect)) ids.add(r.onDeath.effect);
        }
        return ids;
    }

    /** A config that turns everything off (used when nothing else can be read). */
    public static DbcVfxConfig disabled(String reason) {
        List<String> problems = new ArrayList<>();
        if (reason != null) problems.add(reason);
        return new DbcVfxConfig(false, 0, 0f, false, new EnumMap<DbcKind, KindRule>(DbcKind.class), problems,
            "{\"version\":1,\"enabled\":false}");
    }

    /** The mapping bundled in the jar. */
    public static DbcVfxConfig builtin() {
        String text = readDefaultText();
        return text == null ? disabled("bundled " + DEFAULT_RESOURCE + " missing") : parse(text);
    }

    /** Bundled defaults of earlier builds: a server file identical to one of them was never edited. */
    private static final String[] PREVIOUS_DEFAULTS = {
        "/assets/zerosmod/dbcvfx/previous/dbc_vfx_0.json", "/assets/zerosmod/dbcvfx/previous/dbc_vfx_1.json",
        "/assets/zerosmod/dbcvfx/previous/dbc_vfx_2.json", "/assets/zerosmod/dbcvfx/previous/dbc_vfx_3.json",
        "/assets/zerosmod/dbcvfx/previous/dbc_vfx_4.json", "/assets/zerosmod/dbcvfx/previous/dbc_vfx_5.json",
        "/assets/zerosmod/dbcvfx/previous/dbc_vfx_6.json", "/assets/zerosmod/dbcvfx/previous/dbc_vfx_7.json",
        "/assets/zerosmod/dbcvfx/previous/dbc_vfx_8.json", "/assets/zerosmod/dbcvfx/previous/dbc_vfx_9.json",
        "/assets/zerosmod/dbcvfx/previous/dbc_vfx_10.json", "/assets/zerosmod/dbcvfx/previous/dbc_vfx_11.json",
        "/assets/zerosmod/dbcvfx/previous/dbc_vfx_12.json", "/assets/zerosmod/dbcvfx/previous/dbc_vfx_13.json",
        "/assets/zerosmod/dbcvfx/previous/dbc_vfx_14.json"};

    /**
     * The mapping a client uses for the text a server sent: the server's, unless it is the unedited default of an
     * earlier build (a server not updated yet; it would replace that file itself once updated), in which case this
     * build's own default, so an outdated server does not bring back older looks and modes. Edits are respected.
     */
    public static DbcVfxConfig fromServer(String json) {
        return isUnmodifiedPreviousDefault(json) ? builtin() : parse(json);
    }

    /** Text of the bundled default mapping, or null. */
    public static String readDefaultText() {
        return readResource(DEFAULT_RESOURCE);
    }

    /**
     * True when {@code text} is exactly (as JSON, ignoring formatting) the default mapping an earlier build wrote:
     * such a file was never edited and can be replaced by the current default without losing anything.
     */
    public static boolean isUnmodifiedPreviousDefault(String text) {
        if (text == null) return false;
        com.google.gson.JsonElement file;
        try {
            file = new com.google.gson.JsonParser().parse(text);
        } catch (RuntimeException e) {
            return false;
        }
        for (String res : PREVIOUS_DEFAULTS) {
            String old = readResource(res);
            if (old != null && new com.google.gson.JsonParser().parse(old).equals(file)) return true;
        }
        return false;
    }

    private static String readResource(String resource) {
        try (InputStream in = DbcVfxConfig.class.getResourceAsStream(resource)) {
            if (in == null) return null;
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return null;
        }
    }

    // ------------------------------------------------------------------
    // Parsing
    // ------------------------------------------------------------------

    /** Parses a mapping; never throws (see {@link #problems()}). */
    public static DbcVfxConfig parse(String json) {
        List<String> problems = new ArrayList<>();
        JsonObject root;
        try {
            String text = json != null && json.startsWith("﻿") ? json.substring(1) : json;
            JsonElement parsed = new JsonParser().parse(text == null ? "" : text);
            if (!parsed.isJsonObject()) return disabled("dbc_vfx.json: the file must contain a JSON object");
            root = parsed.getAsJsonObject();
        } catch (RuntimeException e) {
            return disabled("dbc_vfx.json: invalid JSON: " + e.getMessage());
        }

        int version = intOf(root, "version", VERSION, problems, "version");
        if (version > VERSION) problems.add("version " + version + " is newer than this mod understands (" + VERSION + ")");
        boolean enabled = boolOf(root, "enabled", true, problems, "enabled");
        int maxAttacks = Math.max(0, intOf(root, "maxAttacks", 32, problems, "maxAttacks"));
        float maxDistance = Math.max(0f, floatOf(root, "maxDistance", 96f, problems, "maxDistance"));
        // "glowCapture" (the glow around DBC's drawing in the removed overlay mode) is ignored
        boolean explColor = boolOf(root, "explosionColorFromAttack", true, problems, "explosionColorFromAttack");

        Map<DbcKind, KindRule> rules = new EnumMap<>(DbcKind.class);
        JsonElement kindsEl = root.get("kinds");
        if (kindsEl != null && !kindsEl.isJsonObject()) {
            problems.add("kinds: expected an object");
        } else if (kindsEl != null) {
            JsonObject kinds = kindsEl.getAsJsonObject();
            for (Map.Entry<String, JsonElement> e : kinds.entrySet()) {
                String key = e.getKey();
                if (DbcKind.byKey(key) == null && !isWildcard(key)) {
                    problems.add("kinds: unknown key '" + key + "'");
                }
            }
            for (DbcKind kind : DbcKind.values()) {
                String key = keyFor(kind, kinds);
                if (key == null) continue;
                JsonObject resolved = resolve(kinds, key, problems, 0);
                if (resolved == null) continue;
                rules.put(kind, parseRule(kind, resolved, problems, "kinds." + key));
            }
        }
        String source = json == null ? "" : json;
        return new DbcVfxConfig(enabled, maxAttacks, maxDistance, explColor, rules, problems, source);
    }

    private static boolean isWildcard(String key) {
        for (DbcKind.Family f : DbcKind.Family.values()) {
            if (f.wildcard().equals(key)) return true;
        }
        return false;
    }

    /** The exact key of a kind if present, else its family wildcard if present, else null. */
    private static String keyFor(DbcKind kind, JsonObject kinds) {
        if (kinds.has(kind.key)) return kind.key;
        String wild = kind.family.wildcard();
        return kinds.has(wild) ? wild : null;
    }

    /** The JSON of a key with its {@code inherit} chain merged in (child fields win). */
    private static JsonObject resolve(JsonObject kinds, String key, List<String> problems, int depth) {
        if (depth > 8) {
            problems.add("kinds." + key + ": inheritance loop or chain too long");
            return null;
        }
        JsonElement el = kinds.get(key);
        if (el == null || !el.isJsonObject()) {
            problems.add("kinds." + key + ": expected an object");
            return null;
        }
        JsonObject own = el.getAsJsonObject();
        JsonObject out = new JsonObject();
        if (own.has("inherit")) {
            String parentKey = own.get("inherit").isJsonPrimitive() ? own.get("inherit").getAsString() : null;
            if (parentKey == null || !kinds.has(parentKey)) {
                problems.add("kinds." + key + ": inherit '" + parentKey + "' not found");
            } else if (parentKey.equals(key)) {
                problems.add("kinds." + key + ": inherits from itself");
            } else {
                JsonObject parent = resolve(kinds, parentKey, problems, depth + 1);
                if (parent != null) {
                    for (Map.Entry<String, JsonElement> pe : parent.entrySet()) out.add(pe.getKey(), pe.getValue());
                }
            }
        }
        for (Map.Entry<String, JsonElement> oe : own.entrySet()) {
            if (!oe.getKey().equals("inherit")) out.add(oe.getKey(), oe.getValue());
        }
        return out;
    }

    private static KindRule parseRule(DbcKind kind, JsonObject o, List<String> problems, String path) {
        // "overlay" blocks (files of earlier builds) are ignored: the effects always replace DBC's drawing
        ModeBlock replace = parseBlock(o.get("replace"), null, kind, problems, path + ".replace");
        ModeBlock dReplace = null;
        JsonElement d = o.get("destroyer");
        if (d != null && d.isJsonObject()) {
            dReplace = parseBlock(d.getAsJsonObject().get("replace"), replace, kind, problems, path + ".destroyer.replace");
        } else if (d != null) {
            problems.add(path + ".destroyer: expected an object");
        }

        Mode mode;
        if (o.has("mode")) {
            mode = Mode.parse(o.get("mode").isJsonPrimitive() ? o.get("mode").getAsString() : null);
            if (mode == null) {
                problems.add(path + ".mode: unknown mode " + o.get("mode") + " (off or replace): using off");
                mode = Mode.OFF;
            }
        } else {
            mode = replace != null ? Mode.REPLACE : Mode.OFF;
        }
        if (mode == Mode.REPLACE && (replace == null || replace.effects.isEmpty())) {
            problems.add(path + ": mode replace without replace effects: DBC draws it (off)");
        }

        float size2d = Math.max(0.01f, floatOf(o, "size2d", 1f, problems, path + ".size2d"));
        float size3d = Math.max(0.01f, floatOf(o, "size3d", 1f, problems, path + ".size3d"));
        int maxInstances = Math.max(0, intOf(o, "maxInstances", 0, problems, path + ".maxInstances"));

        EffectRef onDeath = null;
        boolean onlyIfNoExplosion = true;
        JsonElement od = o.get("onDeath");
        if (od != null && od.isJsonObject()) {
            onDeath = parseRef(od.getAsJsonObject(), Anchor.IMPACT, problems, path + ".onDeath");
            onlyIfNoExplosion = boolOf(od.getAsJsonObject(), "onlyIfNoExplosion", true, problems, path + ".onDeath.onlyIfNoExplosion");
        } else if (od != null) {
            problems.add(path + ".onDeath: expected an object");
        }
        DbcCastAnchor anchor = DbcCastAnchor.defaultFor(kind);
        if (o.has("chargeAnchor")) {
            if (kind.family == DbcKind.Family.CHARGE) {
                anchor = DbcCastAnchor.parse(o.get("chargeAnchor"), anchor, problems, path + ".chargeAnchor");
            } else {
                problems.add(path + ".chargeAnchor: only charge.* kinds have a charge anchor (ignored)");
            }
        }
        return new KindRule(kind, mode, size2d, size3d, maxInstances, replace, dReplace, onDeath, onlyIfNoExplosion,
            anchor);
    }

    /** Parses a replace block; {@code base} provides the fields a destroyer block leaves out. */
    private static ModeBlock parseBlock(JsonElement el, ModeBlock base, DbcKind kind, List<String> problems,
                                        String path) {
        if (el == null) return null;
        if (!el.isJsonObject()) {
            problems.add(path + ": expected an object");
            return null;
        }
        JsonObject o = el.getAsJsonObject();
        List<EffectRef> effects = new ArrayList<>();
        if (o.has("effects")) {
            JsonElement arr = o.get("effects");
            if (!arr.isJsonArray()) {
                problems.add(path + ".effects: expected an array");
            } else {
                JsonArray a = arr.getAsJsonArray();
                for (int i = 0; i < a.size(); i++) {
                    if (!a.get(i).isJsonObject()) {
                        problems.add(path + ".effects[" + i + "]: expected an object");
                        continue;
                    }
                    Anchor def = kind.family == DbcKind.Family.EXPLOSION ? Anchor.IMPACT
                        : kind.family == DbcKind.Family.CHARGE ? Anchor.OWNER : Anchor.HEAD;
                    EffectRef ref = parseRef(a.get(i).getAsJsonObject(), def, problems, path + ".effects[" + i + "]");
                    if (ref != null) effects.add(ref);
                }
            }
        } else if (base != null) {
            effects.addAll(base.effects);
        }
        List<TerrainRef> terrain = new ArrayList<>();
        if (o.has("terrain")) {
            JsonElement arr = o.get("terrain");
            if (!arr.isJsonArray()) {
                problems.add(path + ".terrain: expected an array");
            } else if (kind != DbcKind.KI_EXPLOSION && kind != DbcKind.KI_SHIELD) {
                problems.add(path + ".terrain: only ki.explosion and ki.shield touch the terrain (ignored)");
            } else {
                JsonArray a = arr.getAsJsonArray();
                for (int i = 0; i < a.size(); i++) {
                    if (!a.get(i).isJsonObject()) {
                        problems.add(path + ".terrain[" + i + "]: expected an object");
                        continue;
                    }
                    TerrainRef ref = parseTerrainRef(a.get(i).getAsJsonObject(), problems, path + ".terrain[" + i + "]");
                    if (ref != null) terrain.add(ref);
                }
            }
        } else if (base != null) {
            terrain.addAll(base.terrain);
        }
        boolean suppressDefault = base != null && base.suppressOriginalParticles;
        boolean suppress = boolOf(o, "suppressOriginalParticles", suppressDefault, problems,
            path + ".suppressOriginalParticles");
        return new ModeBlock(effects, suppress, terrain);
    }

    private static TerrainRef parseTerrainRef(JsonObject o, List<String> problems, String path) {
        JsonElement id = o.get("effect");
        if (id == null || !id.isJsonPrimitive() || id.getAsString().trim().isEmpty()) {
            problems.add(path + ": missing \"effect\" id");
            return null;
        }
        ContactPoint at = ContactPoint.CENTER;
        if (o.has("at")) {
            at = o.get("at").isJsonPrimitive() ? ContactPoint.parse(o.get("at").getAsString()) : null;
            if (at == null) {
                problems.add(path + ": unknown contact point " + o.get("at") + " (center or edge): effect skipped");
                return null;
            }
        }
        int tint = VFXTint.PRIMARY;
        if (o.has("tint")) {
            try {
                tint = VFXTint.parseSlot(o.get("tint").getAsString());
            } catch (IllegalArgumentException e) {
                problems.add(path + ".tint: " + e.getMessage() + ": using primary");
            }
        }
        int every = Math.max(1, intOf(o, "every", 1, problems, path + ".every"));
        int perTick = Math.max(1, intOf(o, "perTick", 1, problems, path + ".perTick"));
        int maxAlive = Math.max(1, intOf(o, "maxAlive", 8, problems, path + ".maxAlive"));
        float power = clamp01(floatOf(o, "power", 1f, problems, path + ".power"));
        float first = clamp01(floatOf(o, "firstPower", power, problems, path + ".firstPower"));
        int phase = intOf(o, "phase", -1, problems, path + ".phase");
        if (phase < 0 && o.has("phase") && o.get("phase").isJsonPrimitive() && o.get("phase").getAsJsonPrimitive().isNumber()) {
            problems.add(path + ".phase: expected 0 or more: counted from the first contact instead");
        }
        phase = Math.max(-1, phase);
        return new TerrainRef(id.getAsString().trim(), at, tint, every, perTick, maxAlive, first, power, phase);
    }

    private static float clamp01(float v) {
        return Math.max(0f, Math.min(1f, v));
    }

    private static EffectRef parseRef(JsonObject o, Anchor defaultAnchor, List<String> problems, String path) {
        JsonElement id = o.get("effect");
        if (id == null || !id.isJsonPrimitive() || id.getAsString().trim().isEmpty()) {
            problems.add(path + ": missing \"effect\" id");
            return null;
        }
        Anchor anchor = defaultAnchor;
        if (o.has("anchor")) {
            anchor = Anchor.parse(o.get("anchor").getAsString());
            if (anchor == null) {
                problems.add(path + ": unknown anchor '" + o.get("anchor").getAsString()
                    + "' (head, beam, origin, owner or impact): effect skipped");
                return null;
            }
        }
        int tint = VFXTint.PRIMARY;
        if (o.has("tint")) {
            try {
                tint = VFXTint.parseSlot(o.get("tint").getAsString());
            } catch (IllegalArgumentException e) {
                problems.add(path + ".tint: " + e.getMessage() + ": using primary");
            }
        }
        Orient orient = Orient.FLIGHT;
        if (o.has("orient")) {
            orient = Orient.parse(o.get("orient").getAsString());
            if (orient == null) {
                problems.add(path + ": unknown orient '" + o.get("orient").getAsString() + "' (flight, yaw or none): using flight");
                orient = Orient.FLIGHT;
            }
        }
        return new EffectRef(id.getAsString().trim(), anchor, tint, orient);
    }

    private static boolean boolOf(JsonObject o, String key, boolean def, List<String> problems, String path) {
        JsonElement e = o.get(key);
        if (e == null) return def;
        if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isBoolean()) return e.getAsBoolean();
        problems.add(path + ": expected true or false");
        return def;
    }

    private static int intOf(JsonObject o, String key, int def, List<String> problems, String path) {
        JsonElement e = o.get(key);
        if (e == null) return def;
        if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber()) return e.getAsInt();
        problems.add(path + ": expected a number");
        return def;
    }

    private static float floatOf(JsonObject o, String key, float def, List<String> problems, String path) {
        JsonElement e = o.get(key);
        if (e == null) return def;
        if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber()) {
            float f = e.getAsFloat();
            if (!Float.isNaN(f) && !Float.isInfinite(f)) return f;
        }
        problems.add(path + ": expected a number");
        return def;
    }
}
