package org.darkoro.zerosmod.dbcvfx.client;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.world.World;

/**
 * Remembers where ki attacks ended (ring buffer of the last 32) so an explosion can take the colour, size and
 * destroyer flag of the attack that caused it: JRMCore's explosion packet carries none of them. Live attacks are
 * searched by the caller, because the explosion packet and the entity removal can arrive in either order.
 */
@SideOnly(Side.CLIENT)
final class ExplosionCorrelator {

    static final int CAPACITY = 32;
    /** Ticks a dead attack stays a candidate. */
    static final int MAX_AGE = 4;

    static final class Record {
        World world;
        double x, y, z;
        int primary, secondary, accent;
        float size;
        boolean destroyer;
        int tick = Integer.MIN_VALUE;
        /** Set when an explosion used this record (suppresses the attack's own death effect). */
        boolean exploded;
        AttackBinding binding;
    }

    private final Record[] ring = new Record[CAPACITY];
    private int next;

    ExplosionCorrelator() {
        for (int i = 0; i < CAPACITY; i++) ring[i] = new Record();
    }

    /** Records the end of an attack at its last head position. */
    Record recordDeath(AttackBinding b, int tick) {
        Record r = ring[next];
        next = (next + 1) % CAPACITY;
        r.world = b.entity.worldObj;
        r.x = b.headX;
        r.y = b.headY;
        r.z = b.headZ;
        r.primary = b.primary;
        r.secondary = b.secondary;
        r.accent = b.accent;
        r.size = b.lastSize;
        r.destroyer = b.destroyer();
        r.tick = tick;
        r.exploded = b.exploded;
        r.binding = b;
        return r;
    }

    /** The nearest recently dead attack within {@code radius} of a point, or null. */
    Record nearestDead(World world, double x, double y, double z, double radius, int tick) {
        Record best = null;
        double bestD = radius * radius;
        for (Record r : ring) {
            if (r.world != world || tick - r.tick > MAX_AGE || r.tick == Integer.MIN_VALUE) continue;
            double dx = r.x - x, dy = r.y - y, dz = r.z - z;
            double d = dx * dx + dy * dy + dz * dz;
            if (d <= bestD) {
                bestD = d;
                best = r;
            }
        }
        return best;
    }

    void clear() {
        for (Record r : ring) {
            r.world = null;
            r.binding = null;
            r.tick = Integer.MIN_VALUE;
        }
    }
}
