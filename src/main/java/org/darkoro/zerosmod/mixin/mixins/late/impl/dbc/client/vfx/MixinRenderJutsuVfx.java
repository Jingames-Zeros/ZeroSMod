package org.darkoro.zerosmod.mixin.mixins.late.impl.dbc.client.vfx;

import JinRyuu.JRMCore.entity.EntityEnergyAttJ;
import JinRyuu.JRMCore.entity.RenderEnergyAttackJutsu;
import org.darkoro.zerosmod.dbcvfx.client.DbcVfxBridge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Naruto C jutsu attacks on the VFX engine (client only, loaded only with Naruto C). Full descriptors: the class
 * also has synthetic bridge methods with the same names taking an {@code Entity}.
 */
@Mixin(value = RenderEnergyAttackJutsu.class, remap = false)
public abstract class MixinRenderJutsuVfx {

  @Inject(method = "render_2d(LJinRyuu/JRMCore/entity/EntityEnergyAttJ;DDDFFFDDDIF)V",
      at = @At("HEAD"), cancellable = true, remap = false)
  private void zerosmod$vfxDraw2d(EntityEnergyAttJ entity, double x, double y, double z, float par8, float partialTicks,
      float scale, double sx, double sy, double sz, int color, float rotation, CallbackInfo ci) {
    if (DbcVfxBridge.onJutsuDraw(entity, false, x, y, z, partialTicks, scale, sx, sy, sz) == DbcVfxBridge.DRAW_REPLACED) {
      ci.cancel();
    }
  }

  @Inject(method = "render_3d(LJinRyuu/JRMCore/entity/EntityEnergyAttJ;DDDFFFDDDIF)V",
      at = @At("HEAD"), cancellable = true, remap = false)
  private void zerosmod$vfxDraw3d(EntityEnergyAttJ entity, double x, double y, double z, float par8, float partialTicks,
      float scale, double sx, double sy, double sz, int color, float rotation, CallbackInfo ci) {
    if (DbcVfxBridge.onJutsuDraw(entity, true, x, y, z, partialTicks, scale, sx, sy, sz) == DbcVfxBridge.DRAW_REPLACED) {
      ci.cancel();
    }
  }

  @Inject(method = {
      "render_2d(LJinRyuu/JRMCore/entity/EntityEnergyAttJ;DDDFFFDDDIF)V",
      "render_3d(LJinRyuu/JRMCore/entity/EntityEnergyAttJ;DDDFFFDDDIF)V"},
      at = @At("RETURN"), remap = false)
  private void zerosmod$vfxDrawEnd(CallbackInfo ci) {
    DbcVfxBridge.endDraw();
  }
}
