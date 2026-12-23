package org.darkoro.zerosmod.vfx.client.vfx;

import org.apache.logging.log4j.Logger;
import org.darkoro.zerosmod.vfx.VFXEngine;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Central collection of effect loading warnings/errors.
 * Every message carries its path (effect -> component -> field) to make the JSON debuggable.
 */
public final class VFXDiagnostics {

    private static final Logger LOG = VFXEngine.LOGGER;
    private static final int MAX_KEPT = 200;
    private static final List<String> ISSUES = Collections.synchronizedList(new ArrayList<String>());

    /** Mutes messages while recompiling an already validated effect (copy for a new instance). */
    private static final ThreadLocal<Boolean> MUTED = new ThreadLocal<Boolean>() {
        @Override
        protected Boolean initialValue() {
            return Boolean.FALSE;
        }
    };

    private VFXDiagnostics() {}

    public static void setMuted(boolean muted) {
        MUTED.set(muted);
    }

    public static void warn(String path, String message) {
        if (MUTED.get()) return;
        String line = path + ": " + message;
        LOG.warn("[VFX] " + line);
        keep("[WARN] " + line);
    }

    public static void error(String path, String message) {
        if (MUTED.get()) return;
        String line = path + ": " + message;
        LOG.error("[VFX] " + line);
        keep("[ERROR] " + line);
    }

    private static void keep(String line) {
        synchronized (ISSUES) {
            if (ISSUES.size() >= MAX_KEPT) ISSUES.remove(0);
            ISSUES.add(line);
        }
    }

    /** Copy of the latest recorded problems (useful for chat commands). */
    public static List<String> getIssues() {
        synchronized (ISSUES) {
            return new ArrayList<>(ISSUES);
        }
    }

    public static void clear() {
        ISSUES.clear();
    }
}
