package org.darkoro.zerosmod.vfx.client.vfx.particle;

import net.minecraft.world.World;

/**
 * What a module sees during a simulation step. Particle positions are floats relative
 * to a double-precision anchor ({@link #anchorX}...), so they stay precise far from the world origin.
 */
public final class SimContext {
    /** Step duration in seconds. */
    public float dt;
    /** Time since the emitter was born, in seconds. */
    public float time;
    /** Effect centre in particle space (moves if the effect moves). */
    public float originX, originY, originZ;
    /** Anchor of the particle coordinates in the world. */
    public double anchorX, anchorY, anchorZ;
    /** True if particles follow the effect (local space): no world collisions. */
    public boolean local;
    /** Client world (may be null in tests). */
    public World world;
    /** Instance scale: modules with distances (radii, centres) apply it. */
    public float scale = 1f;

    /** Particles hit during this step (indices), for "collision" events. */
    int[] hits = new int[64];
    int hitCount;

    /** Records a hit of particle i (increments the counter, feeds the events). */
    public void hit(ParticlePool pool, int i) {
        pool.collisions[i]++;
        if (hitCount == hits.length) {
            int[] grown = new int[hits.length * 2];
            System.arraycopy(hits, 0, grown, 0, hits.length);
            hits = grown;
        }
        hits[hitCount++] = i;
    }

    /** Kills particle i at the end of the step (triggering "death" events). */
    public static void kill(ParticlePool pool, int i) {
        pool.life[i] = Math.min(pool.life[i], pool.age[i]);
    }
}
