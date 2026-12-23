package org.darkoro.zerosmod.mixin.mixins.late.impl.dbc.client.vfx;

import JinRyuu.JRMCore.entity.EntityJRMCexpl;
import JinRyuu.JRMCore.entity.RenderJRMCexpl;
import org.darkoro.zerosmod.dbcvfx.client.DbcVfxBridge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** JRMCore explosion dome: hidden while its replacement is drawn (client only). */
@Mixin(value = RenderJRMCexpl.class, remap = false)
public abstract class MixinRenderExplVfx {

  @Inject(method = "renderJRMCexpl(LJinRyuu/JRMCore/entity/EntityJRMCexpl;DDDFF)V",
      at = @At("HEAD"), cancellable = true, remap = false)
  private void zerosmod$vfxDraw(EntityJRMCexpl entity, double x, double y, double z, float par8, float partialTicks,
      CallbackInfo ci) {
    if (DbcVfxBridge.onExplosionDraw(entity) == DbcVfxBridge.DRAW_REPLACED) {
      ci.cancel();
    }
  }

  @Inject(method = "renderJRMCexpl(LJinRyuu/JRMCore/entity/EntityJRMCexpl;DDDFF)V",
      at = @At("RETURN"), remap = false)
  private void zerosmod$vfxDrawEnd(CallbackInfo ci) {
    DbcVfxBridge.endDraw();
  }
}
