package org.darkoro.zerosmod.vfx.schematic;

/**
 * Immutable definition of a VFX "schematic" saved as JSON.
 * Can be loaded on the server (for logic, tracking and network syncing)
 * and on the client (for parsing into visual components and GPU rendering).
 */
public class VFXSchematic {
    private final String id;
    private final int duration;
    private final boolean loop;
    private final double trackingRadius;
    private final String jsonSource;

    public VFXSchematic(String id, int duration, boolean loop, double trackingRadius, String jsonSource) {
        this.id = id;
        this.duration = Math.max(1, duration);
        this.loop = loop;
        this.trackingRadius = Math.max(8.0, trackingRadius);
        this.jsonSource = jsonSource;
    }

    public String getId() {
        return id;
    }

    public int getDuration() {
        return duration;
    }

    public boolean isLoop() {
        return loop;
    }

    public double getTrackingRadius() {
        return trackingRadius;
    }

    /** Resolved JSON definition, or null for effects coded in Java on the client. */
    public String getJsonSource() {
        return jsonSource;
    }

    /** True for client presets coded in Java: they have no JSON and are never synced. */
    public boolean isCoded() {
        return jsonSource == null;
    }
}
