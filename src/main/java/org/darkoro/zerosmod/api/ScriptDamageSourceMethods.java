package org.darkoro.zerosmod.api;

/**
 * Methods on script damage sources, for example from {@code event.getDamageSource()}. CNPC+ abilities have the
 * damage type {@code cnpcAbility}; for any other damage these methods return null.
 */
public interface ScriptDamageSourceMethods {

  /**
   * @return kind of ability, for example {@code slam}, {@code beam} or {@code laser_shot}, or null
   */
  String getAbilityType();

  /**
   * @return ability name, or null when the damage has no ability
   */
  String getAbilityName();

  /**
   * @return ability id, or null when the damage has no ability
   */
  String getAbilityId();
}
