package org.darkoro.zerosmod.vfx.server;

import org.darkoro.zerosmod.vfx.schematic.VFXSchematicRegistry;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.entity.player.EntityPlayerMP;

/**
 * Server-side Forge/FML event handler for the tick loop and player join/leave handling.
 */
public class ServerVFXEventHandler {

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            ServerVFXManager.getInstance().tick();
        }
    }

    @SubscribeEvent
    public void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.player instanceof EntityPlayerMP) {
            EntityPlayerMP player = (EntityPlayerMP) event.player;
            // Send the effective effect set to the player who just joined
            VFXSchematicRegistry.getInstance().sendAllTo(player);
        }
    }

    @SubscribeEvent
    public void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.player instanceof EntityPlayerMP) {
            ServerVFXManager.getInstance().onPlayerDisconnect((EntityPlayerMP) event.player);
        }
    }

    @SubscribeEvent
    public void onPlayerDimChange(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.player instanceof EntityPlayerMP) {
            ServerVFXManager.getInstance().onPlayerDisconnect((EntityPlayerMP) event.player);
        }
    }
}
