package org.darkoro.zerosmod.mixin.mixins.late.impl.npc;

import net.minecraft.util.DamageSource;
import noppes.npcs.Resistances;
import org.darkoro.zerosmod.api.AbilityDamageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Keeps NPC resistances, which only know the original damage types, working against abilities. */
@Mixin(value = Resistances.class, remap = false)
public abstract class MixinResistancesAbilityDamage {

  @ModifyVariable(method = "applyResistance", at = @At("HEAD"), argsOnly = true, require = 1, remap = false)
  private DamageSource zerosmod$useOriginalType(DamageSource source) {
    AbilityDamageSource ability = AbilityDamageSource.from(source);
    return ability == null ? source : ability.getOriginal();
  }
}
