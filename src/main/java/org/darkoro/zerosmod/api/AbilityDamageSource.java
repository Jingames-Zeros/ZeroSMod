package org.darkoro.zerosmod.api;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EntityDamageSource;
import net.minecraft.util.IChatComponent;

/**
 * Damage dealt by a CNPC+ ability. Its damage type is always {@link #TYPE}; the ability is described by
 * {@link #getAbilityType()}, {@link #getAbilityName()} and {@link #getAbilityId()}. The attacker and the damage
 * flags are those of the source CNPC+ created.
 */
public class AbilityDamageSource extends EntityDamageSource {

  /** Damage type of every CNPC+ ability. */
  public static final String TYPE = "cnpcAbility";

  private final DamageSource original;
  private final String abilityType;
  private final String abilityName;
  private final String abilityId;

  /**
   * @param original source CNPC+ would have used
   * @param abilityType kind of ability, for example {@code slam}, or null when unknown
   * @param abilityName ability name, or null when no ability is known
   * @param abilityId ability id, or null when no ability is known
   */
  public AbilityDamageSource(DamageSource original, String abilityType, String abilityName, String abilityId) {
    super(TYPE, original.getEntity());
    this.original = original;
    this.abilityType = emptyToNull(abilityType);
    this.abilityName = emptyToNull(abilityName);
    this.abilityId = emptyToNull(abilityId);

    if (original.isUnblockable()) setDamageBypassesArmor();
    if (original.isDamageAbsolute()) setDamageIsAbsolute();
    if (original.canHarmInCreative()) setDamageAllowedInCreativeMode();
    if (original.isProjectile()) setProjectile();
    if (original.isFireDamage()) setFireDamage();
    if (original.isMagicDamage()) setMagicDamage();
    if (original.isExplosion()) setExplosion();
  }

  /**
   * @param source damage source to read, may be null
   * @return the ability damage, or null when the damage does not come from a CNPC+ ability
   */
  public static AbilityDamageSource from(DamageSource source) {
    return source instanceof AbilityDamageSource ? (AbilityDamageSource)source : null;
  }

  /**
   * @return kind of ability, for example {@code slam}, {@code beam} or {@code laser_shot}, or null when unknown
   */
  public String getAbilityType() {
    return this.abilityType;
  }

  /**
   * @return ability name, or null for energy attacks created by scripts without an ability
   */
  public String getAbilityName() {
    return this.abilityName;
  }

  /**
   * @return ability id, or null for energy attacks created by scripts without an ability
   */
  public String getAbilityId() {
    return this.abilityId;
  }

  /**
   * @return the source CNPC+ would have used, for example of type {@code player} or {@code mob}
   */
  public DamageSource getOriginal() {
    return this.original;
  }

  @Override public Entity getSourceOfDamage() {
    return this.original.getSourceOfDamage();
  }

  @Override public boolean isDifficultyScaled() {
    return this.original.isDifficultyScaled();
  }

  @Override public IChatComponent func_151519_b(EntityLivingBase victim) {
    // Vanilla's message for entity damage crashes without an attacker
    if (getEntity() == null) {
      return new ChatComponentTranslation("death.attack.generic", victim.func_145748_c_());
    }
    return this.original.func_151519_b(victim);
  }

  private static String emptyToNull(String text) {
    return text == null || text.isEmpty() ? null : text;
  }
}
