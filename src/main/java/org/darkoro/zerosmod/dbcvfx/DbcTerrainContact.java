package org.darkoro.zerosmod.dbcvfx;

/**
 * Where a DBC energy sphere around its caster (the explosion technique, the shield) touches the terrain, and when to
 * show an impact there. Pure math over a {@link Terrain} lookup, so it runs (and is tested) without Minecraft.
 * <ul>
 *   <li>{@link #ground}: the ground straight below the centre and the radius of the disc the sphere cuts into it;</li>
 *   <li>{@link #edge}: the point, in one horizontal direction, where the lower surface of the sphere meets the
 *       terrain (the dome edge scraping the ground; follows slopes and steps);</li>
 *   <li>{@link #due}, {@link #power}, {@link #edgeAngle}: how many impacts to start this tick, how strong, and where
 *       around the edge, so impacts repeated every tick never pile up into a white-out.</li>
 * </ul>
 */
public final class DbcTerrainContact {

    /** Is the block at a position something an impact can land on (solid or liquid)? */
    public interface Terrain {
        boolean solid(int x, int y, int z);
    }

    /** Golden angle (radians): consecutive edge impacts land far apart and cover the circle evenly. */
    public static final double GOLDEN_ANGLE = Math.PI * (3.0 - Math.sqrt(5.0));

    private DbcTerrainContact() {}

    /**
     * Top of the first landing block in the column {@code (x, z)}, scanning down from height {@code yFrom} to
     * {@code yTo}, or NaN when there is none in that range.
     */
    public static double surfaceBelow(Terrain terrain, double x, double yFrom, double yTo, double z) {
        int bx = floor(x);
        int bz = floor(z);
        int top = floor(yFrom);
        int bottom = floor(yTo);
        for (int y = top; y >= bottom; y--) {
            if (terrain.solid(bx, y, bz)) return y + 1.0;
        }
        return Double.NaN;
    }

    /**
     * The ground below a sphere of radius {@code r} centred at {@code (cx, cy, cz)}.
     *
     * @param out {x, y, z, discRadius, depth}: the point on the ground below the centre, the radius of the disc the
     *            sphere cuts into a flat ground there, and how far below the centre the ground is
     * @return false when the ground is farther below than the radius (the sphere touches nothing below)
     */
    public static boolean ground(Terrain terrain, double cx, double cy, double cz, double r, double[] out) {
        if (!(r > 0)) return false;
        double surface = surfaceBelow(terrain, cx, cy, cy - r, cz);
        if (Double.isNaN(surface)) return false;
        double depth = Math.max(0.0, cy - surface);
        if (depth >= r) return false;
        out[0] = cx;
        out[1] = Math.min(surface, cy);
        out[2] = cz;
        out[3] = Math.sqrt(r * r - depth * depth);
        out[4] = depth;
        return true;
    }

    /**
     * Where the lower surface of the sphere meets the terrain in the horizontal direction {@code angle} (radians,
     * from +X towards +Z), refined over a few steps so slopes and steps are followed.
     *
     * @param startRadius horizontal distance to start from (the flat-ground disc radius from {@link #ground})
     * @param out         {x, y, z} on the terrain surface
     * @return false when the terrain in that direction is out of the sphere's reach
     */
    public static boolean edge(Terrain terrain, double cx, double cy, double cz, double r, double angle,
                               double startRadius, double[] out) {
        if (!(r > 0) || !(startRadius >= 0)) return false;
        double dx = Math.cos(angle), dz = Math.sin(angle);
        double rho = Math.min(startRadius, r);
        double surface = Double.NaN;
        for (int i = 0; i < 4; i++) {
            surface = surfaceBelow(terrain, cx + dx * rho, cy, cy - r, cz + dz * rho);
            if (Double.isNaN(surface)) return false;
            double depth = Math.max(0.0, cy - surface);
            if (depth >= r) return false;
            double next = Math.sqrt(r * r - depth * depth);
            if (Math.abs(next - rho) < 0.05) {
                rho = next;
                break;
            }
            rho = next;
        }
        // The last column read decides the height (the radius may have moved a little since)
        surface = surfaceBelow(terrain, cx + dx * rho, cy, cy - r, cz + dz * rho);
        if (Double.isNaN(surface)) return false;
        out[0] = cx + dx * rho;
        out[1] = Math.min(surface, cy);
        out[2] = cz + dz * rho;
        return true;
    }

    /**
     * Impacts to start on this tick of the contact.
     *
     * @param tick     ticks since the sphere first touched the terrain (0 = the first)
     * @param every    ticks between two spawns (1 = every tick)
     * @param perTick  impacts per spawn
     * @param alive    impacts of this kind still playing
     * @param maxAlive most impacts of this kind playing at once
     */
    public static int due(int tick, int every, int perTick, int alive, int maxAlive) {
        if (tick < 0 || every <= 0 || perTick <= 0 || tick % every != 0) return 0;
        return Math.max(0, Math.min(perTick, maxAlive - alive));
    }

    /**
     * The tick an entry counts with: ticks since the first contact ({@code phase < 0}), or the attack's age minus
     * {@code phase}, so the entry fires on the same ticks as effects that pulse with the attack's age.
     */
    public static int clockTick(int phase, int age, int contactTick) {
        return phase < 0 ? contactTick : age - phase;
    }

    /**
     * Strength (0..1, the effect's {@code power}) of impact number {@code n}: the first one hits with {@code first},
     * the repeats with {@code repeat}, softened down to half as more impacts still play (no white-out).
     */
    public static float power(int n, float first, float repeat, int alive, int maxAlive) {
        float base = n == 0 ? first : repeat;
        float crowd = maxAlive <= 0 ? 1f : 1f - 0.5f * Math.min(1f, Math.max(0, alive) / (float) maxAlive);
        return Math.max(0f, Math.min(1f, base * crowd));
    }

    /** Direction of edge impact number {@code n} (radians): golden-angle steps from a start chosen by the seed. */
    public static double edgeAngle(float seed, int n) {
        double a = seed * 2.0 * Math.PI + n * GOLDEN_ANGLE;
        return a - 2.0 * Math.PI * Math.floor(a / (2.0 * Math.PI));
    }

    private static int floor(double v) {
        int i = (int) v;
        return v < i ? i - 1 : i;
    }
}
