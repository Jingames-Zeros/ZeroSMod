package org.darkoro.zerosmod.dbcvfx.client;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.world.World;
import org.darkoro.zerosmod.dbcvfx.DbcTerrainContact;
import org.darkoro.zerosmod.dbcvfx.DbcVfxConfig.ContactPoint;
import org.darkoro.zerosmod.dbcvfx.DbcVfxConfig.TerrainRef;
import org.darkoro.zerosmod.vfx.client.vfx.VFXBlueprint;
import org.darkoro.zerosmod.vfx.client.vfx.VFXInstance;
import org.darkoro.zerosmod.vfx.client.vfx.VFXManager;
import org.darkoro.zerosmod.vfx.client.vfx.VFXParams;

/**
 * Impacts on the terrain under a sphere DBC keeps around its caster (the explosion technique): on every client tick
 * the sphere reaches the ground, the binding's {@code terrain} entries start one-shot effects where it touches it
 * (straight below the centre, or where its edge meets the terrain, a new direction each time), within the counts
 * and strengths of {@link DbcTerrainContact}, counted from the first contact or on the attack's own age. Client only and purely visual: it only reads blocks.
 */
@SideOnly(Side.CLIENT)
final class TerrainImpacts {

    private final AttackBinding binding;
    private final List<TerrainRef> refs;
    private final int[] spawned;
    private final List<List<VFXInstance>> alive;
    /** Ticks since the sphere first touched the terrain (-1 before). */
    private int contactTick = -1;
    /** Attack age of the last tick handled (the client ticks while the world does not, e.g. paused). */
    private int lastAge = Integer.MIN_VALUE;

    private static final double[] GROUND = new double[5];
    private static final double[] EDGE = new double[3];

    TerrainImpacts(AttackBinding binding, List<TerrainRef> refs) {
        this.binding = binding;
        this.refs = refs;
        this.spawned = new int[refs.size()];
        this.alive = new ArrayList<>(refs.size());
        for (int i = 0; i < refs.size(); i++) alive.add(new ArrayList<VFXInstance>());
    }

    /** One client tick: finds the contact and starts the impacts that are due. */
    void tick(World world, DbcEffectCache cache, float maxDistance) {
        Entity e = binding.entity;
        if (world == null || e.worldObj != world) return;
        int age = e.ticksExisted;
        if (age == lastAge) return;
        lastAge = age;
        for (List<VFXInstance> list : alive) prune(list);

        float radius = binding.domeRadius();
        final World w = world;
        DbcTerrainContact.Terrain terrain = (x, y, z) -> lands(w, x, y, z);
        if (!DbcTerrainContact.ground(terrain, e.posX, e.posY, e.posZ, radius, GROUND)) {
            return; // not touching: the count goes on from where it was when it touches again
        }
        contactTick++;
        Entity view = Minecraft.getMinecraft().renderViewEntity;
        if (view != null && maxDistance > 0f && view.getDistanceSqToEntity(e) > (double) maxDistance * maxDistance) return;

        binding.refreshColours();
        for (int i = 0; i < refs.size(); i++) {
            TerrainRef ref = refs.get(i);
            List<VFXInstance> list = alive.get(i);
            int clock = DbcTerrainContact.clockTick(ref.phase, age, contactTick);
            int n = DbcTerrainContact.due(clock, ref.every, ref.perTick, list.size(), ref.maxAlive);
            if (n <= 0) continue;
            VFXBlueprint bp = cache.get(ref.effect);
            if (bp == null) continue;
            for (int k = 0; k < n; k++) {
                double x, y, z;
                float scale;
                if (ref.at == ContactPoint.EDGE) {
                    double angle = DbcTerrainContact.edgeAngle(binding.seed, spawned[i]);
                    if (!DbcTerrainContact.edge(terrain, e.posX, e.posY, e.posZ, radius, angle, GROUND[3], EDGE)) {
                        spawned[i]++; // that direction is out of reach: the next impact tries the next one
                        continue;
                    }
                    x = EDGE[0];
                    y = EDGE[1];
                    z = EDGE[2];
                    scale = edgeScale(radius);
                } else {
                    x = GROUND[0];
                    y = GROUND[1];
                    z = GROUND[2];
                    scale = (float) Math.max(0.5, GROUND[3]);
                }
                float power = DbcTerrainContact.power(spawned[i], ref.firstPower, ref.power, list.size(), ref.maxAlive);
                spawned[i]++;
                VFXInstance inst = new VFXInstance(bp, world, x, y, z);
                inst.setScaleModifier(scale);
                binding.applyColours(inst, ref.tint);
                inst.setParam(VFXParams.SIZE, scale);
                inst.setParam(VFXParams.POWER, power);
                inst.setParam(VFXParams.SEED, (binding.seed + spawned[i] * 0.618034f) % 1f);
                inst.setParam(VFXParams.VIS, binding.visibility());
                inst.setParam(VFXParams.DESTROYER, binding.destroyer() ? 1f : 0f);
                VFXManager.getInstance().addInstanceNow(inst);
                list.add(inst);
            }
        }
    }

    /** Size (blocks) of an impact at the edge: grows with the sphere, within the size of a ki ball's explosion. */
    static float edgeScale(float radius) {
        return Math.max(0.6f, Math.min(2.0f, radius * 0.15f));
    }

    private static void prune(List<VFXInstance> list) {
        Iterator<VFXInstance> it = list.iterator();
        while (it.hasNext()) {
            if (it.next().isDead()) it.remove();
        }
    }

    /** Ground an impact can land on: anything solid, and liquid surfaces. */
    private static boolean lands(World world, int x, int y, int z) {
        if (y < 0 || y > 255) return false;
        Block block = world.getBlock(x, y, z);
        Material m = block.getMaterial();
        return m != Material.air && (m.isSolid() || m.isLiquid());
    }
}
