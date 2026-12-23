package org.darkoro.zerosmod.dbcvfx;

import java.util.Locale;

/**
 * The Dragon Block C / JRMCore visuals that can be restyled with the VFX engine, with their configuration keys.
 * <ul>
 *   <li>{@code ki.*}: ki attacks ({@code EntityEnergyAtt}, by {@code getType()} 0..8);</li>
 *   <li>{@code charge.*}: the ki charge ball in front of a charging player ({@code EntityEng}, same type table);</li>
 *   <li>{@code jutsu.*}: Naruto C jutsu attacks ({@code EntityEnergyAttJ}, types 0..2);</li>
 *   <li>{@code expl.*}: JRMCore explosions ({@code EntityJRMCexpl}, by {@code type}).</li>
 * </ul>
 */
public enum DbcKind {
    KI_WAVE("ki.wave", Family.KI, true),
    KI_BLAST("ki.blast", Family.KI, false),
    KI_DISK("ki.disk", Family.KI, false),
    KI_LASER("ki.laser", Family.KI, true),
    KI_SPIRAL("ki.spiral", Family.KI, true),
    KI_LARGE_BLAST("ki.large_blast", Family.KI, false),
    KI_BARRAGE("ki.barrage", Family.KI, false),
    KI_SHIELD("ki.shield", Family.KI, false),
    KI_EXPLOSION("ki.explosion", Family.KI, false),

    CHARGE_WAVE("charge.wave", Family.CHARGE, false),
    CHARGE_BLAST("charge.blast", Family.CHARGE, false),
    CHARGE_DISK("charge.disk", Family.CHARGE, false),
    CHARGE_LASER("charge.laser", Family.CHARGE, false),
    CHARGE_SPIRAL("charge.spiral", Family.CHARGE, false),
    CHARGE_LARGE_BLAST("charge.large_blast", Family.CHARGE, false),
    CHARGE_BARRAGE("charge.barrage", Family.CHARGE, false),
    CHARGE_SHIELD("charge.shield", Family.CHARGE, false),
    CHARGE_EXPLOSION("charge.explosion", Family.CHARGE, false),

    JUTSU_WAVE("jutsu.wave", Family.JUTSU, true),
    JUTSU_BLAST("jutsu.blast", Family.JUTSU, false),
    JUTSU_DISK("jutsu.disk", Family.JUTSU, false),

    EXPL_JUTSU("expl.jutsu", Family.EXPLOSION, false),
    EXPL_KI_BLOCK("expl.ki_block", Family.EXPLOSION, false),
    EXPL_KI("expl.ki", Family.EXPLOSION, false),
    EXPL_HAND("expl.hand", Family.EXPLOSION, false),
    EXPL_PROJECTILE("expl.projectile", Family.EXPLOSION, false),
    EXPL_DESTROYER("expl.destroyer", Family.EXPLOSION, false);

    /** Group of kinds; also the prefix of the {@code "<prefix>.*"} wildcard keys. */
    public enum Family {
        KI("ki"), CHARGE("charge"), JUTSU("jutsu"), EXPLOSION("expl");

        public final String prefix;

        Family(String prefix) {
            this.prefix = prefix;
        }

        public String wildcard() {
            return prefix + ".*";
        }
    }

    public final String key;
    public final Family family;
    /** Beams have a length (tail at the caster, head at the front): wave, laser, spiral. */
    public final boolean beam;

    DbcKind(String key, Family family, boolean beam) {
        this.key = key;
        this.family = family;
        this.beam = beam;
    }

    private static final DbcKind[] KI = {KI_WAVE, KI_BLAST, KI_DISK, KI_LASER, KI_SPIRAL, KI_LARGE_BLAST, KI_BARRAGE, KI_SHIELD, KI_EXPLOSION};
    private static final DbcKind[] CHARGE = {CHARGE_WAVE, CHARGE_BLAST, CHARGE_DISK, CHARGE_LASER, CHARGE_SPIRAL,
        CHARGE_LARGE_BLAST, CHARGE_BARRAGE, CHARGE_SHIELD, CHARGE_EXPLOSION};
    private static final DbcKind[] JUTSU = {JUTSU_WAVE, JUTSU_BLAST, JUTSU_DISK};

    /** Ki attack kind for {@code EntityEnergyAtt.getType()}, or null. */
    public static DbcKind ki(int type) {
        return type >= 0 && type < KI.length ? KI[type] : null;
    }

    /** Charge ball kind for {@code EntityEng.getType()}, or null. */
    public static DbcKind charge(int type) {
        return type >= 0 && type < CHARGE.length ? CHARGE[type] : null;
    }

    /** Jutsu kind for {@code EntityEnergyAttJ.getType()} (only 0..2 are drawn), or null. */
    public static DbcKind jutsu(int type) {
        return type >= 0 && type < JUTSU.length ? JUTSU[type] : null;
    }

    /** Explosion kind for {@code EntityJRMCexpl.type}, or null for types without a visual of their own. */
    public static DbcKind explosion(int type) {
        switch (type) {
            case 0: return EXPL_JUTSU;
            case 1: return EXPL_KI_BLOCK;
            case 2: return EXPL_KI;
            case 3:
            case 4: return EXPL_HAND;
            case 5: return EXPL_PROJECTILE;
            case 10: return EXPL_DESTROYER;
            default: return null;
        }
    }

    /** Kind for a configuration key (case-insensitive), or null. */
    public static DbcKind byKey(String key) {
        if (key == null) return null;
        String k = key.trim().toLowerCase(Locale.ROOT);
        for (DbcKind kind : values()) {
            if (kind.key.equals(k)) return kind;
        }
        return null;
    }

    /** Ki attacks, jutsu and charge balls follow an entity; explosions are one-shot. */
    public boolean isTracked() {
        return family != Family.EXPLOSION;
    }
}
