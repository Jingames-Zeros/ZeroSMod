package org.darkoro.zerosmod.mixin.mixins.late.impl.dbc.client;

import JinRyuu.JRMCore.entity.EntityEnergyAtt;
import JinRyuu.JRMCore.entity.RenderEnergyAttackKi;
import org.darkoro.zerosmod.ki.DestroyerKiColor;
import org.darkoro.zerosmod.ki.KiAttackSafety;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = RenderEnergyAttackKi.class, remap = false)
public abstract class MixinRenderEnergyAttackKi {

  @Inject(method = "renderEnergy", at = @At("HEAD"), remap = false)
  private void zerosmod$applyRedirectedTrailOrigin(EntityEnergyAtt entity, double par2, double par4, double par6,
      float par8, float par9, CallbackInfo ci) {
    if (entity instanceof KiAttackSafety.KiAttackInternals && (entity.isLaser() || entity.isSpiral())) {
      KiAttackSafety.applyRedirectedOrigin(entity, (KiAttackSafety.KiAttackInternals)entity);
    }
  }

  /*
   * The destroyer colour is applied at the head of the methods that consume it rather than at their call sites in
   * renderEnergy: some JRMCore builds move the body of renderEnergy into another method, where call-site injections
   * silently find nothing.
   * - 2D: render_2d draws with the colours setVisuals stores in the renderer, so the override goes to setVisuals
   *   (locals: this=0, entity=1, type=2, effect=3, color=4, color2=5, scale=6, mode=7). The 3D path ignores them.
   * - 3D: render_3d draws with its own arguments (locals: this=0, entity=1, x=2-3, y=4-5, z=6-7, par8=8,
   *   partialTicks=9, scale=10, sx=11-12, sy=13-14, sz=15-16, color=17, color2=18, rotation=19).
   */

  @ModifyVariable(
      method = "setVisuals(LJinRyuu/JRMCore/entity/EntityEnergyAtt;BSIIFB)V",
      at = @At("HEAD"), argsOnly = true, index = 4, remap = false)
  private int zerosmod$apply2dDestroyerColor(int color, EntityEnergyAtt attack) {
    int rgb = DestroyerKiColor.get(attack);
    // In DBC's 2D renderer the dark destroyer accent is the primary color.
    return attack != null && attack.destroyer && DestroyerKiColor.isValid(rgb) ? rgb : color;
  }

  @ModifyVariable(
      method = "render_3d(LJinRyuu/JRMCore/entity/EntityEnergyAtt;DDDFFFDDDIIF)V",
      at = @At("HEAD"), argsOnly = true, index = 18, remap = false)
  private int zerosmod$apply3dDestroyerColor(int color2, EntityEnergyAtt attack) {
    int rgb = DestroyerKiColor.get(attack);
    // In DBC's 3D renderer the dark destroyer accent is the secondary color.
    return attack != null && attack.destroyer && DestroyerKiColor.isValid(rgb) ? rgb : color2;
  }
}
