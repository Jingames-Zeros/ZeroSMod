package org.darkoro.zerosmod.mixin.mixins.late.impl.dbc.client.vfx;

import JinRyuu.JRMCore.entity.EntityEnergyAtt;
import JinRyuu.JRMCore.entity.RenderEnergyAttackKi;
import org.darkoro.zerosmod.dbcvfx.client.DbcVfxBridge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * DBC ki attacks on the VFX engine (client only). Hooks only the head and the returns of {@code render_2d} and
 * {@code render_3d} (full descriptors), so they work on stock JRMCore and on jars whose method bodies were patched
 * or moved: at the head DBC has already updated the beam length and shrink state and the arguments hold exactly
 * what is about to be drawn.
 */
@Mixin(value = RenderEnergyAttackKi.class, remap = false)
public abstract class MixinRenderKiVfx {

  @Inject(method = "render_2d(LJinRyuu/JRMCore/entity/EntityEnergyAtt;DDDFFFDDDIIF)V",
      at = @At("HEAD"), cancellable = true, remap = false)
  private void zerosmod$vfxDraw2d(EntityEnergyAtt entity, double x, double y, double z, float par8, float partialTicks,
      float scale, double sx, double sy, double sz, int color, int color2, float rotation, CallbackInfo ci) {
    if (DbcVfxBridge.onKiDraw(entity, false, x, y, z, partialTicks, scale, sx, sy, sz) == DbcVfxBridge.DRAW_REPLACED) {
      ci.cancel();
    }
  }

  @Inject(method = "render_3d(LJinRyuu/JRMCore/entity/EntityEnergyAtt;DDDFFFDDDIIF)V",
      at = @At("HEAD"), cancellable = true, remap = false)
  private void zerosmod$vfxDraw3d(EntityEnergyAtt entity, double x, double y, double z, float par8, float partialTicks,
      float scale, double sx, double sy, double sz, int color, int color2, float rotation, CallbackInfo ci) {
    if (DbcVfxBridge.onKiDraw(entity, true, x, y, z, partialTicks, scale, sx, sy, sz) == DbcVfxBridge.DRAW_REPLACED) {
      ci.cancel();
    }
  }

  @Inject(method = {
      "render_2d(LJinRyuu/JRMCore/entity/EntityEnergyAtt;DDDFFFDDDIIF)V",
      "render_3d(LJinRyuu/JRMCore/entity/EntityEnergyAtt;DDDFFFDDDIIF)V"},
      at = @At("RETURN"), remap = false)
  private void zerosmod$vfxDrawEnd(CallbackInfo ci) {
    DbcVfxBridge.endDraw();
  }
}
