package org.darkoro.zerosmod.mixin.mixins.late.impl.npc;

import com.llamalad7.mixinextras.sugar.Local;
import kamkeel.npcdbc.data.ability.DBCAbilityExtender;
import kamkeel.npcs.controllers.data.ability.Ability;
import net.minecraft.util.DamageSource;
import org.darkoro.zerosmod.ability.AbilityDamageTagger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Marks the ability damage DBC Addon applies in place of CNPC+. */
@Mixin(value = DBCAbilityExtender.class, remap = false)
public abstract class MixinDBCAbilityExtenderDamageSource {

  // One store per caster type: NPC, player, other
  @ModifyVariable(method = "onAbilityDamage", at = @At("STORE"), ordinal = 0, require = 3, remap = false)
  private DamageSource zerosmod$tagAbilityDamage(DamageSource source, @Local(argsOnly = true) Ability ability) {
    return AbilityDamageTagger.tag(source, ability);
  }
}
