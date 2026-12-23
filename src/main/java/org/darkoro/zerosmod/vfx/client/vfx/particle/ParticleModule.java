package org.darkoro.zerosmod.vfx.client.vfx.particle;

/**
 * A particle behaviour, applied in order at every simulation step.
 * "Force" modules change the velocity before integration; those with {@link #afterIntegrate()}
 * (collisions, kill volumes) see where the particle ended up.
 * Other mods can register their own with {@link ModuleRegistry#register}.
 */
public interface ParticleModule {

    void apply(ParticlePool pool, SimContext ctx);

    default boolean afterIntegrate() {
        return false;
    }
}
