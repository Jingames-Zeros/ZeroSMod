package org.darkoro.zerosmod.dbcvfx.client;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.darkoro.zerosmod.dbcvfx.DbcVfxSafety;
import org.darkoro.zerosmod.vfx.VFXEngine;
import org.darkoro.zerosmod.vfx.client.vfx.VFXBlueprint;
import org.darkoro.zerosmod.vfx.client.vfx.VFXClientBlueprintCompiler;
import org.darkoro.zerosmod.vfx.client.vfx.VFXComponent;
import org.darkoro.zerosmod.vfx.client.vfx.VFXDiagnostics;
import org.darkoro.zerosmod.vfx.client.vfx.VFXRegistry;

/**
 * DBC-safe compiled copies of the effects used on DBC attacks: the effect's resolved JSON goes through
 * {@link DbcVfxSafety} (no camera shake, nothing that moves entities, no per-instance recompilation) and is compiled
 * once. The copy is rebuilt when the registry entry changes (server sync, reload, quality change).
 */
@SideOnly(Side.CLIENT)
final class DbcEffectCache {

    private static final class Entry {
        final VFXBlueprint source;
        final VFXBlueprint safe;

        Entry(VFXBlueprint source, VFXBlueprint safe) {
            this.source = source;
            this.safe = safe;
        }
    }

    private final Map<String, Entry> cache = new HashMap<>();
    private final Set<String> reported = new HashSet<>();

    /** The safe blueprint of an effect id, or null when the effect is missing or unusable (reported once). */
    VFXBlueprint get(String id) {
        VFXBlueprint source = VFXRegistry.get(id);
        if (source == null) {
            report(id, "effect not found: the DBC kinds using it stay off");
            return null;
        }
        Entry e = cache.get(id);
        if (e != null && e.source == source) return e.safe;

        String json = source.getSourceJson();
        VFXBlueprint safe = null;
        if (json == null) {
            report(id, "effects coded in Java cannot be checked for DBC use: use a JSON effect");
        } else {
            List<String> removed = new ArrayList<>();
            String filtered = DbcVfxSafety.filter(json, removed);
            if (!removed.isEmpty()) {
                report(id, "removed components not allowed on DBC attacks: " + removed);
            }
            try {
                safe = VFXClientBlueprintCompiler.compile(filtered);
                safe.setId(id);
                for (VFXComponent c : safe.getComponents()) {
                    if (c.isStateful()) {
                        report(id, "stateful component left after filtering: effect not used");
                        safe = null;
                        break;
                    }
                }
            } catch (Throwable t) {
                report(id, "could not compile: " + t);
                safe = null;
            }
        }
        cache.put(id, new Entry(source, safe));
        return safe;
    }

    /** Forgets every compiled copy (quality change, disconnect). */
    void clear() {
        cache.clear();
        reported.clear();
    }

    private void report(String id, String message) {
        if (reported.add(id + "|" + message)) {
            VFXEngine.LOGGER.warn("[VFX] [DBC] " + id + ": " + message);
            VFXDiagnostics.warn("dbc " + id, message);
        }
    }
}
