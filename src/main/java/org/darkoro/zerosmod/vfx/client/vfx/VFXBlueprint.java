package org.darkoro.zerosmod.vfx.client.vfx;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Immutable blueprint describing the recipe of a visual effect (VFX).
 * Can be freely composed of several visual components (mesh, shockwave, etc.).
 */
public class VFXBlueprint {
    private String id;
    private int duration = 40; // Default duration of 2 seconds (40 ticks)
    private int fadeOutTicks = 0;
    private boolean loop = false;
    private final List<VFXComponent> components = new ArrayList<>();

    public VFXBlueprint() {}

    public VFXBlueprint(String id) {
        this.id = id;
    }

    public String getId() {
        return id;
    }

    public VFXBlueprint setId(String id) {
        this.id = id;
        return this;
    }

    public int getDuration() {
        return duration;
    }

    public VFXBlueprint setDuration(int duration) {
        this.duration = Math.max(1, duration);
        return this;
    }

    /** Ticks to smoothly fade/dissolve out (driving the {@code fade} variable 1..0) when the instance finishes. */
    public int getFadeOutTicks() {
        return fadeOutTicks;
    }

    public VFXBlueprint setFadeOutTicks(int fadeOutTicks) {
        this.fadeOutTicks = Math.max(0, fadeOutTicks);
        return this;
    }

    public boolean isLoop() {
        return loop;
    }

    public VFXBlueprint setLoop(boolean loop) {
        this.loop = loop;
        return this;
    }

    /** Maximum camera distance per component (same index as {@link #getComponents()}), 0 = unlimited. */
    private float[] maxDistances = new float[0];

    public VFXBlueprint addComponent(VFXComponent component) {
        return addComponent(component, 0f);
    }

    /**
     * Adds a component that is drawn only within {@code maxDistance} blocks of the camera
     * ({@code "maxDistance"} in JSON; 0 = unlimited). It keeps ticking beyond that distance.
     */
    public VFXBlueprint addComponent(VFXComponent component, float maxDistance) {
        if (component != null) {
            this.components.add(component);
            if (maxDistances.length < components.size()) {
                maxDistances = java.util.Arrays.copyOf(maxDistances, Math.max(4, components.size() * 2));
            }
            maxDistances[components.size() - 1] = Math.max(0f, maxDistance);
        }
        return this;
    }

    /** Maximum camera distance of the component at {@code index} (0 = unlimited). */
    public float getMaxDistance(int index) {
        return index >= 0 && index < maxDistances.length ? maxDistances[index] : 0f;
    }

    public List<VFXComponent> getComponents() {
        return Collections.unmodifiableList(components);
    }

    /** Continuous rotation of the effect in degrees per second (yaw, pitch, roll): makes offsets, trails and emitters orbit. */
    private float[] spin = {0f, 0f, 0f};

    public float[] getSpin() {
        return spin;
    }

    public VFXBlueprint setSpin(float[] spin) {
        this.spin = spin != null ? spin : new float[]{0f, 0f, 0f};
        return this;
    }

    /** Entity point the effect attaches to ("socket"), null = historical behaviour. */
    private VFXSocket socket;
    /** If attached, rotates with the entity: "none", "yaw" (body/head direction) or "look" (pitch too). */
    private String followRotation = "none";

    public VFXSocket getSocket() {
        return socket;
    }

    public VFXBlueprint setSocket(VFXSocket socket) {
        this.socket = socket;
        return this;
    }

    public String getFollowRotation() {
        return followRotation;
    }

    public VFXBlueprint setFollowRotation(String mode) {
        this.followRotation = mode == null ? "none" : mode.toLowerCase();
        return this;
    }

    /** JSON source the blueprint was compiled from (null for presets built in Java). */
    private String sourceJson;

    public VFXBlueprint setSourceJson(String json) {
        this.sourceJson = json;
        return this;
    }

    public String getSourceJson() {
        return sourceJson;
    }

    /**
     * Components for a new instance. Stateless components are shared; if the blueprint contains
     * stateful ones (particles, arcs, debris) and knows its own JSON, the instance gets a private copy,
     * so two identical explosions do not swap particles.
     */
    public List<VFXComponent> createInstanceComponents() {
        boolean stateful = false;
        for (VFXComponent c : components) {
            if (c.isStateful()) {
                stateful = true;
                break;
            }
        }
        if (!stateful || sourceJson == null) return getComponents();
        VFXDiagnostics.setMuted(true);
        try {
            VFXBlueprint copy = VFXClientBlueprintCompiler.compile(sourceJson);
            if (copy.components.size() == components.size()) {
                // Stateless components stay shared: only the ones that need it are copied
                List<VFXComponent> result = new ArrayList<>(components.size());
                for (int i = 0; i < components.size(); i++) {
                    result.add(components.get(i).isStateful() ? copy.components.get(i) : components.get(i));
                }
                return Collections.unmodifiableList(result);
            }
            return copy.getComponents();
        } catch (Exception e) {
            return getComponents();
        } finally {
            VFXDiagnostics.setMuted(false);
        }
    }
}
