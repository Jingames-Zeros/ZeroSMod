package org.darkoro.zerosmod.mixin.mixins.late.impl.npc;

import net.minecraft.util.DamageSource;
import noppes.npcs.scripted.ScriptDamageSource;
import org.darkoro.zerosmod.api.AbilityDamageSource;
import org.darkoro.zerosmod.api.ScriptDamageSourceMethods;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** Lets scripts read which ability dealt the damage. */
@Mixin(value = ScriptDamageSource.class, remap = false)
public abstract class MixinScriptDamageSourceAbility implements ScriptDamageSourceMethods {

  @Shadow @Final private DamageSource source;

  @Override public String getAbilityType() {
    AbilityDamageSource ability = AbilityDamageSource.from(this.source);
    return ability == null ? null : ability.getAbilityType();
  }

  @Override public String getAbilityName() {
    AbilityDamageSource ability = AbilityDamageSource.from(this.source);
    return ability == null ? null : ability.getAbilityName();
  }

  @Override public String getAbilityId() {
    AbilityDamageSource ability = AbilityDamageSource.from(this.source);
    return ability == null ? null : ability.getAbilityId();
  }
}
