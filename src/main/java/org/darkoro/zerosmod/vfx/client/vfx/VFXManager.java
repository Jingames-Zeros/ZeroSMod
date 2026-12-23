package org.darkoro.zerosmod.vfx.client.vfx;

import org.darkoro.zerosmod.vfx.VFXEngine;
import org.darkoro.zerosmod.vfx.client.render.pipeline.VFXPipeline;
import org.darkoro.zerosmod.vfx.client.render.RenderState;
import org.darkoro.zerosmod.vfx.client.render.ShaderProgram;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;

import java.util.*;

/**
 * Main client-side manager of the life cycle and rendering of every active VFX.
 */
public class VFXManager {
    private static final VFXManager INSTANCE = new VFXManager();
    private static boolean loggedDepthLeak = false;

    private final List<VFXInstance> activeInstances = new ArrayList<>();
    private final List<VFXInstance> toAdd = new ArrayList<>();
    private final Map<Integer, VFXInstance> virtualInstances = new HashMap<>();
    private final Map<String, ShaderProgram> shaderCache = new HashMap<>();

    public static VFXManager getInstance() {
        return INSTANCE;
    }

    private VFXManager() {}

    public void init() {
        VFXRegistry.init();
    }

    public synchronized void addInstance(VFXInstance instance) {
        toAdd.add(instance);
    }

    /** True while {@link #tick()} iterates the live instances. */
    private boolean ticking;

    /**
     * Adds an instance right away, so it is drawn this frame (one-shot flashes would otherwise be up to a tick
     * late). Called from inside the tick loop (e.g. by a driver) it falls back to {@link #addInstance}.
     */
    public synchronized void addInstanceNow(VFXInstance instance) {
        if (ticking) {
            toAdd.add(instance);
        } else {
            activeInstances.add(instance);
        }
    }

    public synchronized void registerVirtualInstance(int virtualId, VFXInstance instance) {
        instance.setVirtualId(virtualId);
        VFXInstance old = virtualInstances.put(virtualId, instance);
        if (old != null && old != instance) {
            old.setDead(true);
        }
        toAdd.add(instance);
    }

    public synchronized VFXInstance getVirtualInstance(int virtualId) {
        return virtualInstances.get(virtualId);
    }

    public synchronized void removeVirtualInstance(int virtualId) {
        VFXInstance inst = virtualInstances.remove(virtualId);
        if (inst != null) {
            // Soft end: particles already born complete their life
            inst.finish();
        }
    }

    public synchronized void tick() {
        if (activeInstances.isEmpty() && toAdd.isEmpty()) return;
        if (!toAdd.isEmpty()) {
            activeInstances.addAll(toAdd);
            toAdd.clear();
        }

        ticking = true;
        try {
            Iterator<VFXInstance> it = activeInstances.iterator();
            while (it.hasNext()) {
                VFXInstance instance = it.next();
                // Driven instances read their source first; a vanished source finishes them
                if (instance.getDriver() != null && !instance.isDead()) instance.drive(1.0f, false);
                instance.tick();
                if (instance.isDead()) {
                    if (instance.getVirtualId() != -1) {
                        // Only if still mapped to this instance: a respawn may already reuse the id
                        virtualInstances.remove(instance.getVirtualId(), instance);
                    }
                    it.remove();
                }
            }
        } finally {
            ticking = false;
        }
    }

    public synchronized void render(float partialTicks) {
        if (activeInstances.isEmpty()) {
            return;
        }

        // The pipeline captures and binds the scene depth itself, only when something is visible
        try {
            VFXPipeline.get().render(activeInstances, partialTicks);
        } finally {
            // Safety net: restore the state if some component left RenderState unbalanced
            int leakedDepth = RenderState.getDepth();
            if (leakedDepth != 0) {
                if (!loggedDepthLeak) {
                    loggedDepthLeak = true;
                    VFXEngine.LOGGER.error("[VFX] Unbalanced RenderState depth (" + leakedDepth + ") after VFX rendering! Forcing it back to 0.");
                }
                RenderState.endAll();
            }
        }
    }

    /** True when at least one effect is alive or about to be added: rendering is skipped otherwise. */
    public synchronized boolean hasActiveInstances() {
        return !activeInstances.isEmpty() || !toAdd.isEmpty();
    }

    public synchronized List<VFXInstance> getActiveInstances() {
        return new ArrayList<>(activeInstances);
    }

    /** Removes every effect; components drop their per-instance state (particle pools, trail histories). */
    public synchronized void clearAll() {
        for (VFXInstance inst : activeInstances) {
            inst.triggerRemove();
        }
        for (VFXInstance inst : toAdd) {
            inst.triggerRemove();
        }
        activeInstances.clear();
        toAdd.clear();
        virtualInstances.clear();
    }

    public synchronized void removeAttachedTo(Entity entity) {
        for (VFXInstance inst : activeInstances) {
            if (inst.getAttachedEntity() == entity) {
                inst.setDead(true);
            }
        }
    }

    public synchronized boolean hasEffectAttached(Entity entity, String blueprintId) {
        for (VFXInstance inst : activeInstances) {
            if (inst.getAttachedEntity() == entity && inst.getBlueprint().getId().equals(blueprintId) && !inst.isDead()) {
                return true;
            }
        }
        return false;
    }

    public synchronized VFXInstance getAttachedInstance(Entity entity) {
        for (VFXInstance inst : activeInstances) {
            if (inst.getAttachedEntity() == entity && !inst.isDead()) {
                return inst;
            }
        }
        return null;
    }

    private final Set<String> failedShaders = new HashSet<>();

    /** Generic fallback vertex shader for custom shaders without their own .vert. */
    private static final String FALLBACK_VERTEX = "celestial_void";

    public ShaderProgram getShader(String name) {
        boolean namespaced = name != null && name.indexOf(':') >= 0;
        ShaderProgram program = loadShader(name, name, !namespaced);
        if (program == null && namespaced) {
            // Third-party shader with only the .frag: use the built-in generic vertex shader.
            program = loadShader(FALLBACK_VERTEX, name, true);
        }
        return program;
    }

    /**
     * @param vertName name (built-in, assets/zerosmod/shaders/vfx/&lt;name&gt;.vert) or "namespace:name"
     *                 (assets/&lt;ns&gt;/shaders/&lt;name&gt;.vert) of the vertex shader
     * @param fragName name or "namespace:name" of the fragment shader, resolved the same way
     */
    public ShaderProgram getShader(String vertName, String fragName) {
        return loadShader(vertName, fragName, true);
    }

    private ShaderProgram loadShader(String vertName, String fragName, boolean logFailure) {
        String key = vertName + "|" + fragName;
        if (shaderCache.containsKey(key)) {
            return shaderCache.get(key);
        }
        if (failedShaders.contains(key)) {
            return null;
        }

        try {
            ResourceLocation vert = shaderLocation(vertName, ".vert");
            ResourceLocation frag = shaderLocation(fragName, ".frag");
            ShaderProgram program = new ShaderProgram(vert, frag);
            shaderCache.put(key, program);
            return program;
        } catch (Exception e) {
            failedShaders.add(key);
            if (logFailure) {
                VFXDiagnostics.warn("shader " + fragName, "could not load (vert=" + vertName + "): " + e.getMessage());
            }
            return null;
        }
    }

    /**
     * Built-in shaders live in {@code assets/zerosmod/shaders/vfx/}; a {@code "namespace:name"} shader is read from
     * {@code assets/<namespace>/shaders/<name>}. The {@code unrealvfx:} and {@code zerosmod:} namespaces
     * both mean the built-in folder, so effects written for UnrealVFX keep working.
     */
    public static ResourceLocation shaderLocation(String name, String extension) {
        int colon = name.indexOf(':');
        String domain = colon >= 0 ? name.substring(0, colon) : BUILTIN_SHADER_DOMAIN;
        String path = colon >= 0 ? name.substring(colon + 1) : name;
        if (domain.equals(BUILTIN_SHADER_DOMAIN) || domain.equals(LEGACY_SHADER_DOMAIN)) {
            return new ResourceLocation(BUILTIN_SHADER_DOMAIN, BUILTIN_SHADER_FOLDER + path + extension);
        }
        return new ResourceLocation(domain, "shaders/" + path + extension);
    }

    private static final String BUILTIN_SHADER_DOMAIN = "zerosmod";
    private static final String BUILTIN_SHADER_FOLDER = "shaders/vfx/";
    private static final String LEGACY_SHADER_DOMAIN = "unrealvfx";

}
