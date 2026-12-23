package org.darkoro.zerosmod.dbcvfx.client;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * Reads OptiFine's shader and fast-render switches by reflection (OptiFine 1.7.10 keeps them in the default-package
 * class {@code Config}; older shader mods use {@code shadersmod.client.Shaders.shaderPackLoaded}).
 * Without OptiFine every check is false. Lookups are cached; a failing call is treated as "off".
 */
@SideOnly(Side.CLIENT)
final class OptiFineCompat {

    private static boolean looked;
    private static Method isShaders;
    private static Method isFastRender;
    private static Field shaderPackLoaded;

    private OptiFineCompat() {}

    private static void lookup() {
        if (looked) return;
        looked = true;
        try {
            Class<?> config = Class.forName("Config");
            isShaders = method(config, "isShaders");
            isFastRender = method(config, "isFastRender");
        } catch (Throwable ignored) {
        }
        try {
            Class<?> shaders = Class.forName("shadersmod.client.Shaders");
            shaderPackLoaded = shaders.getField("shaderPackLoaded");
        } catch (Throwable ignored) {
        }
    }

    private static Method method(Class<?> c, String name) {
        try {
            return c.getMethod(name);
        } catch (Throwable t) {
            return null;
        }
    }

    /** True while a shader pack is active: the world is not drawn into Minecraft's framebuffer then. */
    static boolean shadersActive() {
        lookup();
        if (call(isShaders)) return true;
        try {
            return shaderPackLoaded != null && shaderPackLoaded.getBoolean(null);
        } catch (Throwable t) {
            return false;
        }
    }

    /** True with OptiFine's Fast Render (it draws the world outside Minecraft's framebuffer). */
    static boolean fastRender() {
        lookup();
        return call(isFastRender);
    }

    private static boolean call(Method m) {
        if (m == null) return false;
        try {
            Object r = m.invoke(null);
            return r instanceof Boolean && (Boolean) r;
        } catch (Throwable t) {
            return false;
        }
    }
}
