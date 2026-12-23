package org.darkoro.zerosmod.mixin.mixins.late.impl.dbc.client.vfx;

import JinRyuu.JRMCore.entity.EntityEng;
import JinRyuu.JRMCore.entity.RenderEnergyAttackKiCharge;
import org.darkoro.zerosmod.dbcvfx.client.DbcVfxBridge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The ki charge ball on the VFX engine (client only; head and returns of the draw methods only). */
@Mixin(value = RenderEnergyAttackKiCharge.class, remap = false)
public abstract class MixinRenderKiChargeVfx {

  @Inject(method = "render_2d(LJinRyuu/JRMCore/entity/EntityEng;DDDFFFDDDIIF)V",
      at = @At("HEAD"), cancellable = true, remap = false)
  private void zerosmod$vfxDraw2d(EntityEng entity, double x, double y, double z, float par8, float partialTicks,
      float scale, double sx, double sy, double sz, int color, int color2, float rotation, CallbackInfo ci) {
    if (DbcVfxBridge.onChargeDraw(entity, false, x, y, z, partialTicks, scale) == DbcVfxBridge.DRAW_REPLACED) {
      ci.cancel();
    }
  }

  @Inject(method = "render_3d(LJinRyuu/JRMCore/entity/EntityEng;DDDFFFDDDIIF)V",
      at = @At("HEAD"), cancellable = true, remap = false)
  private void zerosmod$vfxDraw3d(EntityEng entity, double x, double y, double z, float par8, float partialTicks,
      float scale, double sx, double sy, double sz, int color, int color2, float rotation, CallbackInfo ci) {
    if (DbcVfxBridge.onChargeDraw(entity, true, x, y, z, partialTicks, scale) == DbcVfxBridge.DRAW_REPLACED) {
      ci.cancel();
    }
  }

  @Inject(method = {
      "render_2d(LJinRyuu/JRMCore/entity/EntityEng;DDDFFFDDDIIF)V",
      "render_3d(LJinRyuu/JRMCore/entity/EntityEng;DDDFFFDDDIIF)V"},
      at = @At("RETURN"), remap = false)
  private void zerosmod$vfxDrawEnd(CallbackInfo ci) {
    DbcVfxBridge.endDraw();
  }
}
