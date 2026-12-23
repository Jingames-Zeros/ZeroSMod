package org.darkoro.zerosmod.mixin.mixins.late.impl.npc;

import com.llamalad7.mixinextras.sugar.Local;
import kamkeel.npcdbc.data.energy.DBCEnergyExtender;
import net.minecraft.entity.Entity;
import net.minecraft.util.DamageSource;
import org.darkoro.zerosmod.ability.AbilityDamageTagger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Marks the energy damage DBC Addon applies for script-created attacks. */
@Mixin(value = DBCEnergyExtender.class, remap = false)
public abstract class MixinDBCEnergyExtenderDamageSource {

  // One store per caster type: NPC, player, other
  @ModifyVariable(method = "onEnergyDamage", at = @At("STORE"), ordinal = 0, require = 3, remap = false)
  private DamageSource zerosmod$tagAbilityDamage(DamageSource source, @Local(argsOnly = true) Entity energyEntity) {
    return AbilityDamageTagger.tag(source, energyEntity);
  }
}
