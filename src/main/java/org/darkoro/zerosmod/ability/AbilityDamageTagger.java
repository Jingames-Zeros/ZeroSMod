package org.darkoro.zerosmod.ability;

import kamkeel.npcs.controllers.data.ability.Ability;
import kamkeel.npcs.entity.EntityAbilityBeam;
import kamkeel.npcs.entity.EntityAbilityDisc;
import kamkeel.npcs.entity.EntityAbilityLaser;
import kamkeel.npcs.entity.EntityAbilityOrb;
import kamkeel.npcs.entity.EntityAbilityZone;
import kamkeel.npcs.entity.EntityEnergyAbility;
import kamkeel.npcs.entity.EntityEnergyDome;
import kamkeel.npcs.entity.EntityEnergyExplosion;
import kamkeel.npcs.entity.EntityEnergyPanel;
import kamkeel.npcs.entity.EntityEnergySlicer;
import kamkeel.npcs.entity.EntityEnergySweeper;
import net.minecraft.entity.Entity;
import net.minecraft.util.DamageSource;
import org.darkoro.zerosmod.api.AbilityDamageSource;

/** Turns the generic damage sources of CNPC+ abilities into {@link AbilityDamageSource}. */
public final class AbilityDamageTagger {

  private static final String ABILITY_PREFIX = "ability.";
  private static final String CNPC_PREFIX = "cnpc.";

  private AbilityDamageTagger() {}

  public static DamageSource tag(DamageSource source, Ability ability) {
    if (source == null || ability == null || source instanceof AbilityDamageSource) {
      return source;
    }
    return new AbilityDamageSource(source, typeOf(ability.getTypeId()), ability.getName(), ability.getId());
  }

  /** Tags damage dealt by a zone or energy entity, which has no ability when a script created it. */
  public static DamageSource tag(DamageSource source, Entity abilityEntity) {
    Ability ability = null;
    if (abilityEntity instanceof EntityEnergyAbility) {
      ability = ((EntityEnergyAbility)abilityEntity).getSourceAbility();
    } else if (abilityEntity instanceof EntityAbilityZone) {
      ability = ((EntityAbilityZone)abilityEntity).getSourceAbility();
    }
    if (ability != null) {
      return tag(source, ability);
    }
    if (source == null || source instanceof AbilityDamageSource) {
      return source;
    }
    return new AbilityDamageSource(source, typeOf(abilityEntity), null, null);
  }

  /** {@code ability.cnpc.slam} becomes {@code slam}; abilities of other mods keep their namespace. */
  private static String typeOf(String typeId) {
    if (typeId == null) {
      return null;
    }
    String type = typeId.startsWith(ABILITY_PREFIX) ? typeId.substring(ABILITY_PREFIX.length()) : typeId;
    return type.startsWith(CNPC_PREFIX) ? type.substring(CNPC_PREFIX.length()) : type;
  }

  private static String typeOf(Entity entity) {
    if (entity instanceof EntityAbilityBeam) return "beam";
    if (entity instanceof EntityAbilityDisc) return "disc";
    if (entity instanceof EntityAbilityLaser) return "laser_shot";
    if (entity instanceof EntityAbilityOrb) return "orb";
    if (entity instanceof EntityEnergySlicer) return "slicer";
    if (entity instanceof EntityEnergySweeper) return "sweeper";
    if (entity instanceof EntityEnergyDome) return "dome";
    if (entity instanceof EntityEnergyPanel) return "wall";
    if (entity instanceof EntityEnergyExplosion) return "explosion";
    if (entity instanceof EntityAbilityZone) {
      return ((EntityAbilityZone)entity).getZoneType() == EntityAbilityZone.ZoneType.TRAP ? "trap" : "hazard";
    }
    return null;
  }
}
