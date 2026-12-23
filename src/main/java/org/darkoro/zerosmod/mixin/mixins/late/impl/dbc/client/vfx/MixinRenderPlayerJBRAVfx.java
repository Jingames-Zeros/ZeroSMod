package org.darkoro.zerosmod.mixin.mixins.late.impl.dbc.client.vfx;

import JinRyuu.JBRA.RenderPlayerJBRA;
import net.minecraft.client.entity.AbstractClientPlayer;
import org.darkoro.zerosmod.dbcvfx.client.DbcCasterPose;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Reads the body scale JBRA renders a player with (client only, read-only): head and returns of
 * {@code preRenderCallback} only, so npcdbc's redirect of the scale call inside it keeps working and is included in
 * what is read. Used to place the DBC charge anchor in front of bigger or smaller bodies.
 */
@Mixin(value = RenderPlayerJBRA.class, remap = false)
public abstract class MixinRenderPlayerJBRAVfx {

  @Inject(method = "preRenderCallback(Lnet/minecraft/client/entity/AbstractClientPlayer;F)V",
      at = @At("HEAD"), remap = true)
  private void zerosmod$vfxBodyScaleStart(AbstractClientPlayer player, float partialTicks, CallbackInfo ci) {
    DbcCasterPose.beginMeasure(player);
  }

  @Inject(method = "preRenderCallback(Lnet/minecraft/client/entity/AbstractClientPlayer;F)V",
      at = @At("RETURN"), remap = true)
  private void zerosmod$vfxBodyScaleEnd(AbstractClientPlayer player, float partialTicks, CallbackInfo ci) {
    DbcCasterPose.endMeasure(player);
  }
}
