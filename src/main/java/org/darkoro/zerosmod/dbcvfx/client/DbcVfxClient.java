package org.darkoro.zerosmod.dbcvfx.client;

import JinRyuu.JRMCore.entity.EntityEnergyAtt;
import JinRyuu.JRMCore.entity.EntityEnergyAttJ;
import JinRyuu.JRMCore.entity.EntityEng;
import JinRyuu.JRMCore.entity.EntityJRMCexpl;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.network.FMLNetworkEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.world.World;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.event.world.WorldEvent;
import org.darkoro.zerosmod.dbcvfx.DbcCastAnchor;
import org.darkoro.zerosmod.dbcvfx.DbcKind;
import org.darkoro.zerosmod.dbcvfx.DbcVfxClientOptions;
import org.darkoro.zerosmod.dbcvfx.DbcVfxConfig;
import org.darkoro.zerosmod.dbcvfx.DbcVfxConfig.EffectRef;
import org.darkoro.zerosmod.dbcvfx.DbcVfxConfig.Mode;
import org.darkoro.zerosmod.vfx.VFXEngine;
import org.darkoro.zerosmod.vfx.client.VFXSettings;
import org.darkoro.zerosmod.vfx.client.debug.DevAutomation;
import org.darkoro.zerosmod.vfx.client.render.pipeline.VFXPipeline;
import org.darkoro.zerosmod.vfx.client.vfx.VFXBlueprint;
import org.darkoro.zerosmod.vfx.client.vfx.VFXInstance;
import org.darkoro.zerosmod.vfx.client.vfx.VFXManager;
import org.darkoro.zerosmod.vfx.client.vfx.VFXParams;

/**
 * Client side of the DBC visuals: binds DBC attack, charge, jutsu and explosion entities to VFX effects according
 * to the server mapping lowered by the client options, keeps the caps, and falls back to DBC's own drawing whenever
 * something is off (OptiFine shaders, engine errors, missing effects).
 * <p>
 * Purely visual: nothing is sent to the server and no game state changes. With nothing bound every hook returns
 * after a map lookup; while the DBC overlay is active the JVM property {@value #ACTIVE_PROPERTY} is {@code "true"}
 * (informational only: nothing here reads it, and stock DBC/JRMCore jars need nothing else).
 */
@SideOnly(Side.CLIENT)
public final class DbcVfxClient {

    /** JVM property set to "true" while the DBC overlay is active on this client, "false" otherwise. */
    public static final String ACTIVE_PROPERTY = "zerosmod.vfx.dbc.active";

    private static DbcVfxClient instance;

    private final Map<Entity, AttackBinding> bindings = new IdentityHashMap<>();
    private final DbcEffectCache cache = new DbcEffectCache();
    private final ExplosionCorrelator correlator = new ExplosionCorrelator();
    private final boolean jutsu;

    private DbcVfxConfig config = DbcVfxConfig.builtin();
    private volatile String pendingJson;
    private volatile boolean pendingReset;

    private int tick;
    private boolean shaders;
    private boolean fastRender;
    private boolean engineDown;
    private int errorBaseline;
    private int errorWindowTick;
    private int optionsVersion = -1;
    private VFXSettings.Quality quality = VFXSettings.quality;
    private Boolean publishedActive;

    private final List<AttackBinding> scratch = new ArrayList<>();
    private final List<Fizzle> fizzles = new ArrayList<>();

    /** Death effect waiting to see whether an explosion takes the attack's place. */
    private static final class Fizzle {
        AttackBinding binding;
        ExplosionCorrelator.Record record;
        int deadline;
    }

    private DbcVfxClient(boolean jutsu) {
        this.jutsu = jutsu;
    }

    /** Sets everything up; only call when JRMCore and DBC are loaded. */
    public static void init() {
        if (instance != null) return;
        instance = new DbcVfxClient(Loader.isModLoaded("jinryuunarutoc"));
        MinecraftForge.EVENT_BUS.register(instance);
        MinecraftForge.EVENT_BUS.register(new DbcVfxVideoSettingsGui());
        FMLCommonHandler.instance().bus().register(instance);
        instance.logProblems("bundled mapping", instance.config);
        if (DevAutomation.isRequested()) DbcVfxDev.register();
    }

    static DbcVfxClient instance() {
        return instance;
    }

    boolean hasBindings() {
        return !bindings.isEmpty();
    }

    AttackBinding bindingOf(Object entity) {
        return bindings.get(entity);
    }

    /** False while OptiFine shaders are on or the engine failed: every kind is then drawn by DBC alone. */
    static boolean isOperational() {
        DbcVfxClient c = instance;
        return c != null && !c.shaders && !c.engineDown;
    }

    /** Kinds and causes of effect update failures already logged (client thread). */
    private static final java.util.Set<String> FAILURES = new java.util.HashSet<>();

    /** Logs an exception thrown while updating the effects of an attack, once per kind and cause. */
    static void reportFailure(DbcKind kind, Throwable t) {
        String key = kind.key + "|" + t.getClass().getName() + "|" + t.getMessage();
        if (FAILURES.size() < 64 && FAILURES.add(key)) {
            VFXEngine.LOGGER.warn("[VFX] [DBC] " + kind.key + ": effect update failed (after "
                + AttackBinding.MAX_FAILURES + " in a row DBC draws the attack)", t);
        }
    }

    /** Server mapping received (network thread): applied on the next client tick. */
    public static void receiveConfig(String json) {
        DbcVfxClient c = instance;
        if (c != null) c.pendingJson = json;
    }

    // ------------------------------------------------------------------
    // Events
    // ------------------------------------------------------------------

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onEntityJoin(EntityJoinWorldEvent event) {
        if (event.world == null || !event.world.isRemote || event.isCanceled()) return;
        Entity e = event.entity;
        try {
            if (e instanceof EntityEnergyAtt) {
                track(e, DbcKind.ki(((EntityEnergyAtt) e).getType()), AttackBinding.Source.KI);
            } else if (e instanceof EntityEng) {
                track(e, DbcKind.charge(((EntityEng) e).getType()), AttackBinding.Source.CHARGE);
            } else if (jutsu && e instanceof EntityEnergyAttJ) {
                track(e, DbcKind.jutsu(((EntityEnergyAttJ) e).getType()), AttackBinding.Source.JUTSU);
            } else if (e instanceof EntityJRMCexpl) {
                explosion((EntityJRMCexpl) e);
            }
        } catch (Throwable t) {
            VFXEngine.LOGGER.error("[VFX] [DBC] Could not bind " + e, t);
        }
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (pendingReset) {
            pendingReset = false;
            applyConfig(DbcVfxConfig.builtin(), "bundled mapping");
        }
        String json = pendingJson;
        if (json != null) {
            pendingJson = null;
            applyConfig(serverMapping(json), "server mapping");
        }
        World world = mc.theWorld;
        if (world == null || mc.isGamePaused()) return;
        tick++;

        if (tick % 40 == 0) checkEnvironment();
        if (tick % 100 == 0) checkEngine();
        if (optionsVersion != DbcVfxClientOptions.version() || quality != VFXSettings.quality) {
            if (quality != VFXSettings.quality) cache.clear(); // effects were recompiled at the new level
            optionsVersion = DbcVfxClientOptions.version();
            quality = VFXSettings.quality;
            evaluate(true);
        } else if (tick % 10 == 0) {
            evaluate(false);
        }

        if (!bindings.isEmpty()) {
            float maxDistance = DbcVfxClientOptions.current().maxDistance(config);
            Iterator<AttackBinding> it = bindings.values().iterator();
            while (it.hasNext()) {
                AttackBinding b = it.next();
                if (b.entityAlive(world)) {
                    if (b.source != AttackBinding.Source.EXPLOSION) b.tickHead();
                    if (b.terrain != null && b.isActive()) b.terrain.tick(world, cache, maxDistance);
                    continue;
                }
                it.remove();
                died(b);
            }
        }
        if (!fizzles.isEmpty()) runFizzles();
        publishActive();
    }

    @SubscribeEvent
    public void onWorldUnload(WorldEvent.Unload event) {
        if (event.world != null && event.world.isRemote) dropAll();
    }

    @SubscribeEvent
    public void onDisconnect(FMLNetworkEvent.ClientDisconnectionFromServerEvent event) {
        pendingJson = null;
        pendingReset = true; // back to the bundled mapping (applied on the client thread)
    }

    // ------------------------------------------------------------------
    // Binding life cycle
    // ------------------------------------------------------------------

    private void track(Entity e, DbcKind kind, AttackBinding.Source source) {
        if (kind == null || bindings.containsKey(e)) return;
        DbcVfxClientOptions options = DbcVfxClientOptions.current();
        if (!isOperational() || options.effectiveMode(config, kind, false) == Mode.OFF
            && options.effectiveMode(config, kind, true) == Mode.OFF) {
            return; // nothing to do for this kind: no binding, no cost
        }
        AttackBinding b = new AttackBinding(e, kind, source);
        bindings.put(e, b);
        Mode desired = desiredMode(b, options);
        if (desired != Mode.OFF && fitsUnderCaps(b, options)) {
            apply(b, desired, options, false);
        } else {
            b.capped = desired != Mode.OFF;
        }
    }

    private void explosion(EntityJRMCexpl e) {
        DbcKind kind = DbcKind.explosion(e.type);
        if (kind == null || bindings.containsKey(e)) return;
        DbcVfxClientOptions options = DbcVfxClientOptions.current();
        if (!isOperational()) return;
        Mode mode = options.effectiveMode(config, kind, false);
        if (mode == Mode.OFF) return;
        AttackBinding b = new AttackBinding(e, kind, AttackBinding.Source.EXPLOSION);
        correlate(b, e);
        bindings.put(e, b);
        apply(b, mode, options, false);
    }

    /** Colours (and destroyer look) of the attack that caused an explosion; JRMCore's packet carries none. */
    private void correlate(AttackBinding b, EntityJRMCexpl e) {
        boolean found = false;
        if (config.explosionColorFromAttack) {
            double radius = e.explsiz + 3.0;
            AttackBinding best = null;
            double bestD = radius * radius;
            for (AttackBinding a : bindings.values()) {
                if (a.source != AttackBinding.Source.KI && a.source != AttackBinding.Source.JUTSU) continue;
                if (a.entity.worldObj != e.worldObj) continue;
                double dx = a.entity.posX - e.posX, dy = a.entity.posY - e.posY, dz = a.entity.posZ - e.posZ;
                double d = dx * dx + dy * dy + dz * dz;
                if (d <= bestD) {
                    bestD = d;
                    best = a;
                }
            }
            if (best != null) {
                best.refreshColours();
                b.primary = best.primary;
                b.secondary = best.secondary;
                b.accent = best.accent;
                best.exploded = true;
                found = true;
            } else {
                ExplosionCorrelator.Record r = correlator.nearestDead(e.worldObj, e.posX, e.posY, e.posZ, radius, tick);
                if (r != null) {
                    b.primary = r.primary;
                    b.secondary = r.secondary;
                    b.accent = r.accent;
                    r.exploded = true;
                    found = true;
                }
            }
        }
        if (!found) {
            int def = e.type == 10 ? 0xF562FA : 0x74BBFF;
            b.primary = def;
            b.secondary = def;
            b.accent = def;
        }
    }

    private void died(AttackBinding b) {
        if (b.source != AttackBinding.Source.EXPLOSION && b.source != AttackBinding.Source.CHARGE) {
            ExplosionCorrelator.Record r = correlator.recordDeath(b, tick);
            EffectRef onDeath = b.rule != null ? b.rule.onDeath : null;
            if (onDeath != null && b.isActive() && !b.exploded) {
                Fizzle f = new Fizzle();
                f.binding = b;
                f.record = r;
                f.deadline = tick + (b.rule.onDeathOnlyIfNoExplosion ? ExplosionCorrelator.MAX_AGE : 0);
                fizzles.add(f);
            }
        }
        b.release();
    }

    private void runFizzles() {
        Iterator<Fizzle> it = fizzles.iterator();
        while (it.hasNext()) {
            Fizzle f = it.next();
            if (tick < f.deadline) continue;
            it.remove();
            if (f.record.exploded && f.binding.rule.onDeathOnlyIfNoExplosion) continue;
            VFXBlueprint bp = cache.get(f.binding.rule.onDeath.effect);
            World world = Minecraft.getMinecraft().theWorld;
            if (bp == null || world == null || f.binding.entity.worldObj != world) continue;
            VFXInstance inst = new VFXInstance(bp, world, f.binding.headX, f.binding.headY, f.binding.headZ);
            inst.setScaleModifier(Math.max(0.1f, f.binding.lastSize));
            f.binding.applyColours(inst, f.binding.rule.onDeath);
            inst.setParam(VFXParams.SIZE, f.binding.lastSize);
            VFXManager.getInstance().addInstanceNow(inst);
        }
    }

    private void dropAll() {
        for (AttackBinding b : bindings.values()) b.release();
        bindings.clear();
        fizzles.clear();
        correlator.clear();
        DbcCasterPose.clear();
    }

    // ------------------------------------------------------------------
    // Modes, caps and environment
    // ------------------------------------------------------------------

    private Mode desiredMode(AttackBinding b, DbcVfxClientOptions options) {
        if (!isOperational() || b.broken) return Mode.OFF;
        return options.effectiveMode(config, b.kind, b.destroyer());
    }

    /** Applies a mode to a binding, recreating its instances when the mode (or, forced, anything) changed. */
    private void apply(AttackBinding b, Mode mode, DbcVfxClientOptions options, boolean force) {
        // Already active (instances, or terrain impacts only): keep it, so impact counters are not restarted. An
        // instance that ended while the attack lives (a VFX clear, a failed tick) is created again: otherwise a
        // replaced attack would show DBC's drawing under the remaining effects for the rest of its life
        boolean lost = b.instancesLost();
        if (b.mode == mode && !force && !lost && (mode == Mode.OFF || b.replaceReady || b.terrain != null
            || b.source == AttackBinding.Source.EXPLOSION)) {
            return;
        }
        b.releaseInstances();
        b.rule = config.rule(b.kind);
        b.mode = mode;
        b.block = b.rule.block(mode, b.destroyer());
        b.suppressParticles = options.suppressOriginalParticles(mode, b.block);
        b.castAnchor = mode == Mode.OFF ? null : castAnchorFor(b, options);
        if (mode == Mode.OFF) return;
        if (b.source != AttackBinding.Source.EXPLOSION && b.frameId < 0) {
            b.lastSize = Math.max(0.01f, initialSize(b));
        }
        if (!b.activate(cache, options.maxDistance(config))) {
            // A missing effect: never cancel DBC's drawing without a replacement
            b.mode = Mode.OFF;
            b.suppressParticles = false;
        }
    }

    /**
     * The charge anchor that applies to a binding: the anchor of the charge kind of the same attack type, as long as
     * that charge kind is drawn with effects on this client (otherwise DBC's charge stays where DBC draws it, and so
     * does the start of the released attack). Null keeps DBC's points.
     */
    private DbcCastAnchor castAnchorFor(AttackBinding b, DbcVfxClientOptions options) {
        DbcKind chargeKind;
        if (b.source == AttackBinding.Source.CHARGE) {
            chargeKind = b.kind;
        } else if (b.source == AttackBinding.Source.KI && b.entity instanceof EntityEnergyAtt) {
            chargeKind = DbcKind.charge(((EntityEnergyAtt) b.entity).getType());
        } else {
            return null;
        }
        if (chargeKind == null || !isOperational()) return null;
        if (options.effectiveMode(config, chargeKind, b.destroyer()) == Mode.OFF) return null;
        DbcCastAnchor a = config.rule(chargeKind).chargeAnchor;
        return a != null && a.moves() ? a : null;
    }

    private static float initialSize(AttackBinding b) {
        if (b.entity instanceof EntityEnergyAtt) return ((EntityEnergyAtt) b.entity).getSize();
        if (b.entity instanceof EntityEng) return ((EntityEng) b.entity).getSize();
        if (b.entity instanceof EntityEnergyAttJ) return ((EntityEnergyAttJ) b.entity).getSize();
        return 1f;
    }

    private boolean fitsUnderCaps(AttackBinding b, DbcVfxClientOptions options) {
        Entity view = Minecraft.getMinecraft().renderViewEntity;
        float maxDistance = options.maxDistance(config);
        if (view != null && maxDistance > 0f && b.entity.getDistanceSqToEntity(view) > (double) maxDistance * maxDistance) {
            return false;
        }
        int active = 0;
        int sameKind = 0;
        for (AttackBinding a : bindings.values()) {
            if (!a.isActive() || a.source == AttackBinding.Source.EXPLOSION) continue;
            active++;
            if (a.kind == b.kind) sameKind++;
        }
        DbcVfxConfig.KindRule rule = config.rule(b.kind);
        return active < options.maxAttacks(config) && (rule.maxInstances <= 0 || sameKind < rule.maxInstances);
    }

    /**
     * Re-decides every binding: modes (config, options, environment), distance and count caps (nearest first, then
     * largest; bound attacks get a 20% bonus so they do not flap at the boundary).
     */
    private void evaluate(boolean force) {
        if (bindings.isEmpty()) return;
        DbcVfxClientOptions options = DbcVfxClientOptions.current();
        Entity view = Minecraft.getMinecraft().renderViewEntity;
        float maxDistance = options.maxDistance(config);
        int maxAttacks = options.maxAttacks(config);

        scratch.clear();
        for (AttackBinding b : bindings.values()) {
            if (b.source == AttackBinding.Source.EXPLOSION) {
                // One-shot: never started late, only stopped (e.g. OptiFine shaders turned on)
                Mode m = isOperational() ? options.effectiveMode(config, b.kind, false) : Mode.OFF;
                if (m == Mode.OFF && b.mode != Mode.OFF) apply(b, Mode.OFF, options, false);
                continue;
            }
            b.sortKey = view == null ? 0 : b.entity.getDistanceSqToEntity(view);
            if (b.isActive()) b.sortKey *= 0.64; // 0.8 squared: hysteresis on the distance
            scratch.add(b);
        }
        Collections.sort(scratch, BY_PRIORITY);

        int active = 0;
        int[] perKind = new int[DbcKind.values().length];
        for (AttackBinding b : scratch) {
            Mode desired = desiredMode(b, options);
            boolean far = maxDistance > 0f && view != null
                && b.entity.getDistanceSqToEntity(view) > (double) maxDistance * maxDistance;
            DbcVfxConfig.KindRule rule = config.rule(b.kind);
            boolean fits = !far && active < maxAttacks
                && (rule.maxInstances <= 0 || perKind[b.kind.ordinal()] < rule.maxInstances);
            if (desired != Mode.OFF && fits) {
                active++;
                perKind[b.kind.ordinal()]++;
                b.capped = false;
                apply(b, desired, options, force);
            } else {
                b.capped = desired != Mode.OFF;
                apply(b, Mode.OFF, options, false);
            }
        }
        scratch.clear();
    }

    private static final Comparator<AttackBinding> BY_PRIORITY = new Comparator<AttackBinding>() {
        @Override
        public int compare(AttackBinding a, AttackBinding b) {
            int d = Double.compare(a.sortKey, b.sortKey);
            return d != 0 ? d : Float.compare(b.lastSize, a.lastSize);
        }
    };

    /**
     * The mapping to use for a server's text. A server running an earlier build sends the default that build wrote,
     * never edited by its owner (it would be upgraded by the server itself with this build): this client's own default
     * is used instead, so an outdated server does not bring back the looks and modes of an older version (for
     * example DBC's drawing under the effects, a mode that no longer exists). An edited mapping is the server's
     * choice and is kept.
     */
    static DbcVfxConfig serverMapping(String json) {
        if (DbcVfxConfig.isUnmodifiedPreviousDefault(json)) {
            VFXEngine.LOGGER.info("[VFX] [DBC] the server sent the unedited mapping of an earlier version: using this"
                + " client's default instead");
            return DbcVfxConfig.builtin();
        }
        return DbcVfxConfig.parse(json);
    }

    private void applyConfig(DbcVfxConfig next, String what) {
        config = next;
        logProblems(what, next);
        evaluate(true);
        publishActive();
    }

    private void logProblems(String what, DbcVfxConfig c) {
        for (String p : c.problems()) VFXEngine.LOGGER.warn("[VFX] [DBC] " + what + ": " + p);
    }

    /** OptiFine shaders turn everything off. */
    private void checkEnvironment() {
        boolean s = OptiFineCompat.shadersActive();
        boolean f = OptiFineCompat.fastRender();
        if (s != shaders) {
            shaders = s;
            VFXEngine.LOGGER.info("[VFX] [DBC] OptiFine shaders " + (s ? "on: DBC draws its attacks alone" : "off: DBC VFX back on"));
            evaluate(true);
        }
        fastRender = f;
    }

    /** Repeated drawing errors mean the effects cannot be trusted: fall back to DBC's drawing for the session. */
    private void checkEngine() {
        int errors = VFXPipeline.get().getRenderErrors();
        if (tick - errorWindowTick >= 600) {
            errorWindowTick = tick;
            errorBaseline = errors;
        }
        if (!engineDown && errors - errorBaseline >= 20) {
            engineDown = true;
            VFXEngine.LOGGER.error("[VFX] [DBC] Too many effect errors: DBC attacks are drawn by DBC alone for this session");
            evaluate(true);
        }
    }

    /** Publishes {@value #ACTIVE_PROPERTY} when it changes. */
    private void publishActive() {
        boolean active = isOperational() && anyTrackedKindOn();
        if (publishedActive == null || publishedActive != active) {
            publishedActive = active;
            System.setProperty(ACTIVE_PROPERTY, Boolean.toString(active));
        }
    }

    private boolean anyTrackedKindOn() {
        DbcVfxClientOptions options = DbcVfxClientOptions.current();
        for (DbcKind k : DbcKind.values()) {
            if (k.family == DbcKind.Family.EXPLOSION) continue;
            if (k.family == DbcKind.Family.JUTSU && !jutsu) continue;
            if (options.effectiveMode(config, k, false) != Mode.OFF) return true;
        }
        return false;
    }

    // ------------------------------------------------------------------
    // Status (client command and dev scripts)
    // ------------------------------------------------------------------

    /** One-line summary for diagnostics. */
    public static String status() {
        DbcVfxClient c = instance;
        if (c == null) return "DBC VFX: not loaded";
        int active = 0, capped = 0, replace = 0;
        for (AttackBinding b : c.bindings.values()) {
            if (b.isActive()) active++;
            if (b.capped) capped++;
            if (b.mode == Mode.REPLACE) replace++;
        }
        return "DBC VFX: " + (isOperational() ? "on" : c.shaders ? "off (OptiFine shaders)" : "off (engine errors)")
            + ", mapping " + (c.config.enabled ? "enabled" : "disabled")
            + ", bound " + c.bindings.size() + " (active " + active + ", replace " + replace + ", capped " + capped + ")"
            + (c.fastRender ? ", fast render" : "")
            + ", " + ACTIVE_PROPERTY + "=" + System.getProperty(ACTIVE_PROPERTY);
    }

    /** Effective mode of each kind on this client (dev scripts, diagnostics). */
    public static String modes() {
        DbcVfxClient c = instance;
        if (c == null) return "";
        StringBuilder sb = new StringBuilder();
        DbcVfxClientOptions options = DbcVfxClientOptions.current();
        for (DbcKind k : DbcKind.values()) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(k.key).append('=').append(options.effectiveMode(c.config, k, false).key());
        }
        return sb.toString();
    }
}
