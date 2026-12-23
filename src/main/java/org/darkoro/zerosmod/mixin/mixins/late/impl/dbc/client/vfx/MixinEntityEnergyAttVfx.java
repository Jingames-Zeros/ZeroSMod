package org.darkoro.zerosmod.mixin.mixins.late.impl.dbc.client.vfx;

import JinRyuu.JRMCore.entity.EntityEnergyAtt;
import net.minecraft.entity.Entity;
import org.darkoro.zerosmod.dbcvfx.client.DbcVfxBridge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Replace mode with particle suppression: skips the client particle trail of a ki attack (purely visual
 * {@code EntityCusPar} entities spawned only on the client), a large CPU cost DBC pays every tick.
 */
@Mixin(value = EntityEnergyAtt.class, remap = false)
public abstract class MixinEntityEnergyAttVfx {

  @Inject(method = "generateParticles(LJinRyuu/JRMCore/entity/EntityEnergyAtt;Lnet/minecraft/entity/Entity;IIZ)V",
      at = @At("HEAD"), cancellable = true, remap = false)
  private void zerosmod$vfxSkipParticles(EntityEnergyAtt attack, Entity source, int color, int color2,
      boolean startSpawn, CallbackInfo ci) {
    if (DbcVfxBridge.skipKiParticles((EntityEnergyAtt) (Object) this)) {
      ci.cancel();
    }
  }
}
