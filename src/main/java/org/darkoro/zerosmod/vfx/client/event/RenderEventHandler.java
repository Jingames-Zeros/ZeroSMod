package org.darkoro.zerosmod.vfx.client.event;

import org.darkoro.zerosmod.vfx.client.camera.CameraManager;
import org.darkoro.zerosmod.vfx.client.render.AnimeSketchManager;
import org.darkoro.zerosmod.vfx.client.render.DepthCaptureHelper;
import org.darkoro.zerosmod.vfx.client.render.GhostTrailRenderer;
import org.darkoro.zerosmod.vfx.client.render.ImpactFrameManager;
import org.darkoro.zerosmod.vfx.client.render.SceneColorHelper;
import org.darkoro.zerosmod.vfx.client.render.SpeedLinesRenderer;
import org.darkoro.zerosmod.vfx.client.render.pipeline.VFXRenderContext;
import org.darkoro.zerosmod.vfx.client.vfx.VFXManager;
import org.darkoro.zerosmod.vfx.client.vfx.VFXRegistry;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.network.FMLNetworkEvent;
import net.minecraft.client.Minecraft;
import net.minecraftforge.client.event.FOVUpdateEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;

/**
 * Forge event handler hooking the VFX engine, camera, impact frames, speed lines and ghost trails into Minecraft's loop.
 * With no effect active every hook returns after a few field reads: no GL work, no allocation.
 */
public class RenderEventHandler {

    @SubscribeEvent
    public void onRenderWorldLast(RenderWorldLastEvent event) {
        if (Minecraft.getMinecraft().theWorld == null) return;
        // New frame: impact frames and the sketch filter may capture the scene even without live effects
        SceneColorHelper.resetFrame();
        boolean effects = VFXManager.getInstance().hasActiveInstances();
        boolean ghosts = GhostTrailRenderer.getInstance().isActive();
        boolean sketch = AnimeSketchManager.getInstance().isVisible();
        if (!effects && !ghosts && !sketch) {
            return;
        }

        if (effects) {
            // Captures the scene depth itself before drawing
            VFXManager.getInstance().render(event.partialTicks);
        } else if (sketch) {
            // The sketch filter (drawn at the end of the frame) reads the depth of this frame
            DepthCaptureHelper.capture();
        }
        if (ghosts) {
            GhostTrailRenderer.getInstance().render(event.partialTicks);
        }
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            if (Minecraft.getMinecraft().theWorld != null && !Minecraft.getMinecraft().isGamePaused()) {
                VFXManager.getInstance().tick();
                CameraManager.getInstance().tick();
                ImpactFrameManager.getInstance().tick();
                SpeedLinesRenderer.getInstance().tick();
                GhostTrailRenderer.getInstance().tick();
                AnimeSketchManager.getInstance().tick();
            }
        }
    }

    @SubscribeEvent
    public void onRenderTick(TickEvent.RenderTickEvent event) {
        if (Minecraft.getMinecraft().theWorld == null) return;

        if (event.phase == TickEvent.Phase.START) {
            VFXRenderContext.nextFrame();
            CameraManager.getInstance().onRenderTickStart();
        } else if (event.phase == TickEvent.Phase.END) {
            CameraManager.getInstance().onRenderTickEnd();

            // Post-processing render of speed lines, the anime sketch filter and impact frames
            SpeedLinesRenderer.getInstance().render();
            AnimeSketchManager.getInstance().render();
            ImpactFrameManager.getInstance().render();
        }
    }

    @SubscribeEvent
    public void onFOVUpdate(FOVUpdateEvent event) {
        float fovOffset = CameraManager.getInstance().getFovOffset();
        if (fovOffset > 0.01f) {
            event.newfov += fovOffset * 0.015f;
        }
    }

    @SubscribeEvent
    public void onWorldUnload(net.minecraftforge.event.world.WorldEvent.Unload event) {
        if (Minecraft.getMinecraft().theWorld != null && event.world == Minecraft.getMinecraft().theWorld) {
            VFXManager.getInstance().clearAll();
            GhostTrailRenderer.getInstance().clear();
        }
    }

    /** Leaving a server: forget its effect definitions and fall back to the ones bundled in the jars. */
    @SubscribeEvent
    public void onDisconnect(FMLNetworkEvent.ClientDisconnectionFromServerEvent event) {
        VFXRegistry.clearServerEffects();
        VFXManager.getInstance().clearAll();
    }
}
