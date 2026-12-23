package org.darkoro.zerosmod.vfx.client.vfx.particle;

/**
 * State of an emitter's live particles as a "struct of arrays": no allocation per particle,
 * linear iteration in memory, O(1) removal by swapping with the last one.
 */
public final class ParticlePool {

    public final int capacity;
    public int count;

    public final float[] x, y, z;
    /** Position at the previous tick, to interpolate the drawing between ticks. */
    public final float[] px, py, pz;
    public final float[] vx, vy, vz;
    /** Age and life in seconds. */
    public final float[] age, life;
    public final float[] size;
    public final float[] rot, spin;
    public final float[] r, g, b;
    /** Stable random number per particle (0..1): varies shape, noise phase, flipbook frame. */
    public final float[] seed;
    public final int[] collisions;

    /** Trail: latest positions (ring buffer) if the renderer is "trail", otherwise null. */
    public final int trailLength;
    public final float[] trail;
    public final int[] trailCount;
    public final int[] trailHead;

    public ParticlePool(int capacity, int trailLength) {
        this.capacity = Math.max(1, capacity);
        int n = this.capacity;
        x = new float[n]; y = new float[n]; z = new float[n];
        px = new float[n]; py = new float[n]; pz = new float[n];
        vx = new float[n]; vy = new float[n]; vz = new float[n];
        age = new float[n]; life = new float[n];
        size = new float[n];
        rot = new float[n]; spin = new float[n];
        r = new float[n]; g = new float[n]; b = new float[n];
        seed = new float[n];
        collisions = new int[n];
        this.trailLength = Math.max(0, trailLength);
        if (this.trailLength > 0) {
            trail = new float[n * this.trailLength * 3];
            trailCount = new int[n];
            trailHead = new int[n];
        } else {
            trail = null;
            trailCount = null;
            trailHead = null;
        }
    }

    public boolean isFull() {
        return count >= capacity;
    }

    /** Reserves a particle and returns its index, or -1 if the pool is full. */
    public int add(float x0, float y0, float z0) {
        if (count >= capacity) return -1;
        int i = count++;
        x[i] = px[i] = x0;
        y[i] = py[i] = y0;
        z[i] = pz[i] = z0;
        vx[i] = vy[i] = vz[i] = 0f;
        age[i] = 0f;
        life[i] = 1f;
        size[i] = 0.1f;
        rot[i] = spin[i] = 0f;
        r[i] = g[i] = b[i] = 1f;
        seed[i] = 0f;
        collisions[i] = 0;
        if (trailCount != null) {
            trailCount[i] = 0;
            trailHead[i] = 0;
        }
        return i;
    }

    /** Removes particle i by moving the last one into its place (order is not preserved). */
    public void remove(int i) {
        int last = --count;
        if (i == last) return;
        x[i] = x[last]; y[i] = y[last]; z[i] = z[last];
        px[i] = px[last]; py[i] = py[last]; pz[i] = pz[last];
        vx[i] = vx[last]; vy[i] = vy[last]; vz[i] = vz[last];
        age[i] = age[last]; life[i] = life[last];
        size[i] = size[last];
        rot[i] = rot[last]; spin[i] = spin[last];
        r[i] = r[last]; g[i] = g[last]; b[i] = b[last];
        seed[i] = seed[last];
        collisions[i] = collisions[last];
        if (trailCount != null) {
            trailCount[i] = trailCount[last];
            trailHead[i] = trailHead[last];
            System.arraycopy(trail, last * trailLength * 3, trail, i * trailLength * 3, trailLength * 3);
        }
    }

    /** Records the current position in the trail of particle i. */
    public void pushTrail(int i) {
        if (trail == null) return;
        int head = (trailHead[i] + 1) % trailLength;
        int base = (i * trailLength + head) * 3;
        trail[base] = x[i];
        trail[base + 1] = y[i];
        trail[base + 2] = z[i];
        trailHead[i] = head;
        if (trailCount[i] < trailLength) trailCount[i]++;
    }

    /** k-th trail point (0 = the most recent) into out[0..2]. */
    public void trailPoint(int i, int k, float[] out) {
        int idx = ((trailHead[i] - k) % trailLength + trailLength) % trailLength;
        int base = (i * trailLength + idx) * 3;
        out[0] = trail[base];
        out[1] = trail[base + 1];
        out[2] = trail[base + 2];
    }

    public void clear() {
        count = 0;
    }
}
