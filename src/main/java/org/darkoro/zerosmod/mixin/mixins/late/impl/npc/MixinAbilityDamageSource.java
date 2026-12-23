package org.darkoro.zerosmod.mixin.mixins.late.impl.npc;

import kamkeel.npcs.controllers.data.ability.Ability;
import net.minecraft.util.DamageSource;
import org.darkoro.zerosmod.ability.AbilityDamageTagger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Marks the damage of abilities that hit directly, such as slams and charges. */
@Mixin(value = Ability.class, remap = false)
public abstract class MixinAbilityDamageSource {

  @ModifyArg(
      method = "applyAbilityDamageInternal(Lnet/minecraft/entity/EntityLivingBase;Lnet/minecraft/entity/EntityLivingBase;FFFDD)Z",
      at = @At(
          value = "INVOKE",
          target = "Lnet/minecraft/entity/EntityLivingBase;attackEntityFrom(Lnet/minecraft/util/DamageSource;F)Z",
          remap = true),
      index = 0,
      require = 1,
      remap = false)
  private DamageSource zerosmod$tagAbilityDamage(DamageSource source) {
    return AbilityDamageTagger.tag(source, (Ability)(Object)this);
  }
}
