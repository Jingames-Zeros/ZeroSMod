package org.darkoro.zerosmod.mixin.mixins.late.impl.npc;

import kamkeel.npcs.entity.EntityEnergySweeper;
import net.minecraft.entity.Entity;
import net.minecraft.util.DamageSource;
import org.darkoro.zerosmod.ability.AbilityDamageTagger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Marks the damage of energy sweepers. */
@Mixin(value = EntityEnergySweeper.class, remap = false)
public abstract class MixinEnergySweeperDamageSource {

  @ModifyArg(
      method = "applyDamage(Lnet/minecraft/entity/EntityLivingBase;Lnet/minecraft/entity/Entity;)V",
      at = @At(
          value = "INVOKE",
          target = "Lnet/minecraft/entity/EntityLivingBase;attackEntityFrom(Lnet/minecraft/util/DamageSource;F)Z",
          remap = true),
      index = 0,
      require = 1,
      remap = false)
  private DamageSource zerosmod$tagAbilityDamage(DamageSource source) {
    return AbilityDamageTagger.tag(source, (Entity)(Object)this);
  }
}
