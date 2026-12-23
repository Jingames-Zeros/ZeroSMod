package org.darkoro.zerosmod.dbcvfx;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import org.darkoro.zerosmod.dbcvfx.DbcVfxConfig.Mode;

/**
 * Client choices for the DBC visuals ({@code [DBC]} section of {@code config/zerosmod/vfx_client.cfg}).
 * They can only lower what the server mapping asks for, never raise it:
 * <ul>
 *   <li>{@code dbcEnabled = false}: every kind behaves as {@code off} (DBC's original drawing);</li>
 *   <li>{@code dbcModeCeiling}: {@code server} (no limit) or {@code off} ({@code overlay}, a mode that no longer
 *       exists, reads as {@code server});</li>
 *   <li>{@code dbcKindModes}: the same ceiling per kind, e.g. {@code ki.barrage:off, charge.*:off};</li>
 *   <li>{@code dbcMaxAttacks}, {@code dbcMaxDistance}: the smaller of server and client value wins;</li>
 *   <li>{@code dbcSuppressOriginalParticles}: switch it off even if the server asks.</li>
 * </ul>
 * Not synced and pure data (testable without Minecraft).
 */
public final class DbcVfxClientOptions {

    /** Global ceiling of the modes. */
    public enum Ceiling {
        SERVER, OFF;

        /** {@code overlay} (the removed mode, from older files) reads as {@code server}. */
        public static Ceiling parse(String s, Ceiling def) {
            if (s == null) return def;
            switch (s.trim().toLowerCase(Locale.ROOT)) {
                case "server":
                case "replace":
                case "overlay": return SERVER;
                case "off": return OFF;
                default: return def;
            }
        }

        Mode asMode() {
            return this == SERVER ? Mode.REPLACE : Mode.OFF;
        }
    }

    public boolean enabled = true;
    public Ceiling modeCeiling = Ceiling.SERVER;
    public int maxAttacks = 32;
    public float maxDistance = 96f;
    public boolean suppressOriginalParticles = true;
    /** Per-kind ceilings ({@code dbcKindModes}). */
    public final Map<DbcKind, Mode> kindCeilings = new EnumMap<>(DbcKind.class);

    /** Options in use on this client (replaced as a whole on reload). */
    private static volatile DbcVfxClientOptions current = new DbcVfxClientOptions();
    private static volatile int version;

    public static DbcVfxClientOptions current() {
        return current;
    }

    /** Changes on every {@link #install}, so users of the options know when to re-evaluate. */
    public static int version() {
        return version;
    }

    public static void install(DbcVfxClientOptions options) {
        current = options == null ? new DbcVfxClientOptions() : options;
        version++;
    }

    /** Returns an independent copy of these options so callers can swap in an updated snapshot atomically. */
    public DbcVfxClientOptions copy() {
        DbcVfxClientOptions out = new DbcVfxClientOptions();
        out.enabled = enabled;
        out.modeCeiling = modeCeiling;
        out.maxAttacks = maxAttacks;
        out.maxDistance = maxDistance;
        out.suppressOriginalParticles = suppressOriginalParticles;
        out.kindCeilings.putAll(kindCeilings);
        return out;
    }

    /** True when the client lets the server's modes through ("VFX Replace" in Video Settings). */
    public boolean isVfxReplaceActive() {
        return enabled && modeCeiling == Ceiling.SERVER;
    }

    /**
     * Parses {@code dbcKindModes}: comma-separated {@code key:mode} pairs; keys are kind keys or
     * {@code <family>.*} wildcards. Unknown entries are ignored.
     */
    public DbcVfxClientOptions parseKindModes(String list) {
        kindCeilings.clear();
        if (list == null) return this;
        for (String part : list.split("[,;]")) {
            int colon = part.lastIndexOf(':');
            if (colon <= 0) continue;
            String key = part.substring(0, colon).trim().toLowerCase(Locale.ROOT);
            Mode mode = Mode.parse(part.substring(colon + 1));
            if (mode == null) continue;
            if (key.endsWith(".*")) {
                String prefix = key.substring(0, key.length() - 2);
                for (DbcKind k : DbcKind.values()) {
                    if (k.family.prefix.equals(prefix) && !kindCeilings.containsKey(k)) kindCeilings.put(k, mode);
                }
            } else {
                DbcKind k = DbcKind.byKey(key);
                if (k != null) kindCeilings.put(k, mode);
            }
        }
        return this;
    }

    /**
     * Mode of a kind after the client lowering: the server's mode, capped by the global and per-kind ceilings,
     * then reduced to what the rule can actually draw ({@link DbcVfxConfig.KindRule#usableMode}).
     */
    public Mode effectiveMode(DbcVfxConfig config, DbcKind kind, boolean destroyer) {
        if (!enabled || config == null || !config.enabled) return Mode.OFF;
        DbcVfxConfig.KindRule rule = config.rule(kind);
        Mode m = Mode.min(rule.mode, modeCeiling.asMode());
        Mode perKind = kindCeilings.get(kind);
        if (perKind != null) m = Mode.min(m, perKind);
        return rule.usableMode(m, destroyer);
    }

    /** Most attacks bound at once: the smaller of server and client value. */
    public int maxAttacks(DbcVfxConfig config) {
        return Math.max(0, Math.min(config.maxAttacks, maxAttacks));
    }

    /** Farthest bound attack in blocks: the smaller of server and client value. */
    public float maxDistance(DbcVfxConfig config) {
        return Math.max(0f, Math.min(config.maxDistance, maxDistance));
    }

    /** DBC's own particles are skipped only in replace mode, when the server asks and the client allows it. */
    public boolean suppressOriginalParticles(Mode mode, DbcVfxConfig.ModeBlock block) {
        return mode == Mode.REPLACE && suppressOriginalParticles && block != null && block.suppressOriginalParticles;
    }
}
