package org.darkoro.zerosmod.mixin.mixins.late.impl.dbc.client.vfx;

import JinRyuu.JRMCore.entity.EntityJRMCexpl;
import net.minecraft.entity.Entity;
import org.darkoro.zerosmod.dbcvfx.client.DbcVfxBridge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Replace mode with particle suppression: skips the particles of the explosion visual (a client-only entity)
 * while keeping its 40-tick life exactly as JRMCore runs it.
 */
@Mixin(value = EntityJRMCexpl.class, remap = false)
public abstract class MixinEntityJRMCexplVfx {

  @Shadow(remap = false) int Age;
  @Shadow(remap = false) int MaxAge;

  @Inject(method = "onUpdate()V", at = @At("HEAD"), cancellable = true, remap = true)
  private void zerosmod$vfxSkipParticles(CallbackInfo ci) {
    EntityJRMCexpl self = (EntityJRMCexpl) (Object) this;
    if (!DbcVfxBridge.skipExplosionParticles(self)) {
      return;
    }
    Entity entity = self;
    entity.prevPosX = entity.posX;
    entity.prevPosY = entity.posY;
    entity.prevPosZ = entity.posZ;
    if (this.Age++ >= this.MaxAge) {
      entity.setDead();
    }
    ci.cancel();
  }
}
