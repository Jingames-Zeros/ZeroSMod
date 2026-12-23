package org.darkoro.zerosmod.dbcvfx.client;

import JinRyuu.JRMCore.entity.EntityEnergyAtt;
import JinRyuu.JRMCore.entity.EntityJRMCexpl;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.MathHelper;
import net.minecraft.world.WorldServer;
import org.darkoro.zerosmod.dbcvfx.DbcVfxServer;
import org.darkoro.zerosmod.ki.KiAttackSafety;
import org.darkoro.zerosmod.network.ServerTaskScheduler;
import org.darkoro.zerosmod.vfx.VFXEngine;
import org.darkoro.zerosmod.vfx.client.debug.DevAutomation;

/**
 * Dev-script commands for checking the DBC visuals in a development client (only registered with
 * {@code -Dzerosmod.vfx.dev.script}; never in normal play):
 * <pre>
 *   dbcatt &lt;type 0-8&gt; &lt;color&gt; [size] [speed] [self|side|high] [destroyer rgb hex|-1]
 *                                               fires a real ki attack (integrated server); "side" fires it from a
 *                                               temporary mob across the view, "high" from 25 blocks up
 *                                               onto the ground ahead
 *   dbcmode &lt;kind key|*&gt; &lt;off|replace&gt;  edits the server mapping in memory and syncs it
 *   dbcexpl &lt;type&gt; &lt;size&gt; [forward]           spawns a JRMCore explosion visual like the explosion packet does
 *   dbckill                                     removes every ki attack (integrated server)
 *   dbccharge &lt;type&gt; [color] [size] [dummy] / dbcchargestop [dummy]   charge ball as JRMCore spawns it on
 *                                               the client (for the player or the dummy)
 *   dbcdummy &lt;forward&gt; [side] [yawOffset] [pitch] | remove   client-only remote player for side views
 *   dbcanchor &lt;point | JSON object&gt;            charge anchor of every charge.* kind (server mapping, in memory)
 *   dbc3d &lt;true|false&gt;                         DBC's 3D models or 2D style for every attack and charge type
 *   dbcstatus                                   logs the DBC VFX state and the mode of every kind
 *   thirdperson &lt;0|1|2&gt;                         camera mode
 *   fov &lt;degrees&gt;                              field of view (zoom for close-up screenshots)
 *   dbctrace &lt;ticks&gt;                           logs every ki attack (server and client) once per tick
 * </pre>
 */
@SideOnly(Side.CLIENT)
final class DbcVfxDev {

    private DbcVfxDev() {}

    static void register() {
        DevAutomation.registerCommand("dbcatt", (a, line) -> {
            final byte type = Byte.parseByte(a[1]);
            final byte color = a.length > 2 ? Byte.parseByte(a[2]) : 1;
            final float size = a.length > 3 ? Float.parseFloat(a[3]) : 1.5f;
            final byte speed = a.length > 4 ? Byte.parseByte(a[4]) : 0;
            final String where = a.length > 5 ? a[5].toLowerCase(java.util.Locale.ROOT) : "self";
            final int destroyerRgb = a.length > 6 ? Integer.parseInt(a[6], 16) : -2;
            final String name = Minecraft.getMinecraft().thePlayer.getCommandSenderName();
            ServerTaskScheduler.schedule(() -> fire(name, type, color, size, speed, where, destroyerRgb));
        });
        DevAutomation.registerCommand("dbcmode", (a, line) -> {
            final String key = a[1];
            final String mode = a[2];
            ServerTaskScheduler.schedule(() -> DbcVfxServer.devSetMode(key, mode));
        });
        DevAutomation.registerCommand("dbcexpl", (a, line) -> {
            Minecraft mc = Minecraft.getMinecraft();
            byte type = Byte.parseByte(a[1]);
            float size = a.length > 2 ? Float.parseFloat(a[2]) : 3f;
            double forward = a.length > 3 ? Double.parseDouble(a[3]) : 10.0;
            float yawRad = mc.thePlayer.rotationYaw * (float) Math.PI / 180.0f;
            double x = mc.thePlayer.posX - MathHelper.sin(yawRad) * forward;
            double z = mc.thePlayer.posZ + MathHelper.cos(yawRad) * forward;
            double y = mc.thePlayer.boundingBox.minY + 1.0;
            EntityJRMCexpl expl = new EntityJRMCexpl(mc.theWorld, type);
            expl.setLocationAndAngles(x, y, z, 0f, 0f);
            expl.explsiz = size;
            mc.theWorld.spawnEntityInWorld(expl);
        });
        DevAutomation.registerCommand("dbccharge", (a, line) -> {
            // Charge ball as JRMCore's ExtendedPlayer spawns it on the client (dev only: sets the charge animation state)
            Minecraft mc = Minecraft.getMinecraft();
            int type = Integer.parseInt(a[1]);
            int color = a.length > 2 ? Integer.parseInt(a[2]) : 2;
            float size = a.length > 3 ? Float.parseFloat(a[3]) : 2f;
            net.minecraft.entity.player.EntityPlayer who = a.length > 4 && "dummy".equalsIgnoreCase(a[4]) && dummy != null
                ? dummy : mc.thePlayer;
            JinRyuu.JRMCore.i.ExtendedPlayer props = JinRyuu.JRMCore.i.ExtendedPlayer.get(who);
            props.setAnimKiShoot(type + 1);
            props.setAnimKiShootOn(1);
            JinRyuu.JRMCore.entity.EntityEng charge = new JinRyuu.JRMCore.entity.EntityEng(mc.theWorld, who.posX,
                who.posY, who.posZ, who.getCommandSenderName(), type + 1, color, size, 0);
            mc.theWorld.spawnEntityInWorld(charge);
        });
        DevAutomation.registerCommand("dbcchargestop", (a, line) -> {
            net.minecraft.entity.player.EntityPlayer who = a.length > 1 && "dummy".equalsIgnoreCase(a[1]) && dummy != null
                ? dummy : Minecraft.getMinecraft().thePlayer;
            JinRyuu.JRMCore.i.ExtendedPlayer props = JinRyuu.JRMCore.i.ExtendedPlayer.get(who);
            props.setAnimKiShoot(0);
            props.setAnimKiShootOn(0);
        });
        DevAutomation.registerCommand("dbcanchor", (a, line) -> {
            // Charge anchor of every charge.* kind in the server mapping (in memory): a point name or a JSON object
            final String anchor = line.substring(line.indexOf(' ') + 1).trim();
            final String json = anchor.startsWith("{") ? anchor : "\"" + anchor + "\"";
            ServerTaskScheduler.schedule(() -> DbcVfxServer.devSetChargeAnchor(json));
        });
        DevAutomation.registerCommand("dbc3d", (a, line) -> {
            // DBC's client setting: 3D models (true) or the 2D style (false) for every attack and charge type
            boolean on = Boolean.parseBoolean(a[1]);
            java.util.Arrays.fill(JinRyuu.JRMCore.client.config.jrmc.JGConfigClientSettings.CLIENT_Ki_3d, on);
            java.util.Arrays.fill(JinRyuu.JRMCore.client.config.jrmc.JGConfigClientSettings.CLIENT_Ki_Charge_3d, on);
        });
        DevAutomation.registerCommand("dbcdummy", (a, line) -> {
            // Client-only remote player (EntityOtherPlayerMP, feet at posY like a real one) at forward/side blocks
            // from the player, turned by yawOffset degrees from the player's yaw; "remove" deletes it
            Minecraft mc = Minecraft.getMinecraft();
            if (dummy != null) {
                mc.theWorld.removeEntityFromWorld(dummy.getEntityId());
                dummy = null;
            }
            if (a.length > 1 && "remove".equalsIgnoreCase(a[1])) return;
            double forward = a.length > 1 ? Double.parseDouble(a[1]) : 4.0;
            double side = a.length > 2 ? Double.parseDouble(a[2]) : 0.0;
            float yawOffset = a.length > 3 ? Float.parseFloat(a[3]) : 180f;
            float pitch = a.length > 4 ? Float.parseFloat(a[4]) : 0f;
            double yaw = Math.toRadians(mc.thePlayer.rotationYaw);
            double fx = -Math.sin(yaw), fz = Math.cos(yaw);
            double rx = -Math.cos(yaw), rz = -Math.sin(yaw);
            net.minecraft.client.entity.EntityOtherPlayerMP p = new net.minecraft.client.entity.EntityOtherPlayerMP(
                mc.theWorld, new com.mojang.authlib.GameProfile(java.util.UUID.nameUUIDFromBytes(
                    "zerosmod-dummy".getBytes(java.nio.charset.StandardCharsets.UTF_8)), "ZsDummy"));
            float dyaw = mc.thePlayer.rotationYaw + yawOffset;
            p.setPositionAndRotation(mc.thePlayer.posX + fx * forward + rx * side, mc.thePlayer.boundingBox.minY,
                mc.thePlayer.posZ + fz * forward + rz * side, dyaw, pitch);
            p.rotationYawHead = p.prevRotationYawHead = dyaw;
            p.renderYawOffset = p.prevRenderYawOffset = dyaw;
            mc.theWorld.addEntityToWorld(-4242, p);
            dummy = p;
        });
        DevAutomation.registerCommand("dbcmove", (a, line) -> {
            // Moves the caster of the last dbcatt (its mob, else the player) by blocks right/forward/up of the player's view
            final double side = Double.parseDouble(a[1]);
            final double forward = a.length > 2 ? Double.parseDouble(a[2]) : 0.0;
            final double up = a.length > 3 ? Double.parseDouble(a[3]) : 0.0;
            final String name = Minecraft.getMinecraft().thePlayer.getCommandSenderName();
            ServerTaskScheduler.schedule(() -> move(name, side, forward, up));
        });
        DevAutomation.registerCommand("dbckill", (a, line) -> ServerTaskScheduler.schedule(() -> {
            MinecraftServer server = MinecraftServer.getServer();
            if (server == null) return;
            for (WorldServer ws : server.worldServers) {
                for (Object o : ws.loadedEntityList) {
                    if (o instanceof EntityEnergyAtt) ((Entity) o).setDead();
                }
            }
            for (Entity shooter : SHOOTERS) shooter.setDead();
            SHOOTERS.clear();
        }));
        DevAutomation.registerCommand("dbcstatus", (a, line) -> {
            int client = 0;
            for (Object o : Minecraft.getMinecraft().theWorld.loadedEntityList) {
                if (o instanceof EntityEnergyAtt) client++;
            }
            final int clientCount = client;
            ServerTaskScheduler.schedule(() -> {
                int server = 0;
                MinecraftServer srv = MinecraftServer.getServer();
                if (srv != null) {
                    for (WorldServer ws : srv.worldServers) {
                        for (Object o : ws.loadedEntityList) if (o instanceof EntityEnergyAtt) server++;
                    }
                }
                VFXEngine.LOGGER.info("[VFX] [DBC] [dev] ki attacks: client " + clientCount + ", server " + server);
            });
            VFXEngine.LOGGER.info("[VFX] [DBC] [dev] " + DbcVfxClient.status());
            VFXEngine.LOGGER.info("[VFX] [DBC] [dev] modes: " + DbcVfxClient.modes());
        });
        DevAutomation.registerCommand("thirdperson", (a, line) ->
            Minecraft.getMinecraft().gameSettings.thirdPersonView = Integer.parseInt(a[1]));
        DevAutomation.registerCommand("fov", (a, line) ->
            Minecraft.getMinecraft().gameSettings.fovSetting = Float.parseFloat(a[1]));
        DevAutomation.registerCommand("videosettings", (a, line) -> {
            Minecraft mc = Minecraft.getMinecraft();
            String sub = a.length > 1 ? a[1].toLowerCase(java.util.Locale.ROOT) : "open";
            if ("open".equals(sub)) {
                mc.displayGuiScreen(new net.minecraft.client.gui.GuiVideoSettings(null, mc.gameSettings));
            } else if ("toggle".equals(sub)) {
                if (mc.currentScreen instanceof net.minecraft.client.gui.GuiVideoSettings) {
                    net.minecraft.client.gui.GuiButton target = new net.minecraft.client.gui.GuiButton(
                        DbcVfxVideoSettingsGui.BUTTON_ID, 0, 0, 150, 20, "");
                    net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(
                        new net.minecraftforge.client.event.GuiScreenEvent.ActionPerformedEvent.Pre(
                            mc.currentScreen, target, java.util.Collections.singletonList(target)));
                    mc.displayGuiScreen(new net.minecraft.client.gui.GuiVideoSettings(null, mc.gameSettings));
                } else {
                    org.darkoro.zerosmod.config.ClientVFXConfig.toggleDbcVfxReplace();
                }
            } else if ("close".equals(sub)) {
                mc.displayGuiScreen(null);
            }
        });
        DevAutomation.registerCommand("dbctrace", (a, line) -> traceTicks = Integer.parseInt(a[1]));
        cpw.mods.fml.common.FMLCommonHandler.instance().bus().register(new Tracer());
    }

    /** Client-only stand-in for a remote player ({@code dbcdummy}). */
    private static net.minecraft.client.entity.EntityOtherPlayerMP dummy;

    /** Ticks left for {@code dbctrace}: logs every ki attack (server and client side) once per tick. */
    private static volatile int traceTicks;

    /** Per-tick log of ki attack state for {@code dbctrace} (dev only). */
    public static final class Tracer {
        @cpw.mods.fml.common.eventhandler.SubscribeEvent
        public void onServerTick(cpw.mods.fml.common.gameevent.TickEvent.ServerTickEvent event) {
            if (event.phase != cpw.mods.fml.common.gameevent.TickEvent.Phase.END || traceTicks <= 0) return;
            MinecraftServer srv = MinecraftServer.getServer();
            if (srv == null) return;
            for (WorldServer ws : srv.worldServers) {
                for (Object o : ws.loadedEntityList) {
                    if (o instanceof EntityEnergyAtt) VFXEngine.LOGGER.info("[VFX] [DBC] [trace] S " + describe((EntityEnergyAtt) o));
                }
            }
        }

        @cpw.mods.fml.common.eventhandler.SubscribeEvent
        public void onClientTick(cpw.mods.fml.common.gameevent.TickEvent.ClientTickEvent event) {
            if (event.phase != cpw.mods.fml.common.gameevent.TickEvent.Phase.END || traceTicks <= 0) return;
            Minecraft mc = Minecraft.getMinecraft();
            if (mc.theWorld == null) return;
            traceTicks--;
            for (Object o : mc.theWorld.loadedEntityList) {
                if (o instanceof EntityEnergyAtt) VFXEngine.LOGGER.info("[VFX] [DBC] [trace] C " + describe((EntityEnergyAtt) o));
            }
        }
    }

    private static String describe(EntityEnergyAtt e) {
        return String.format(java.util.Locale.ROOT,
            "id=%d type=%d age=%d dead=%b pos=(%.2f %.2f %.2f) mot=(%.3f %.3f %.3f) rot=(%.1f %.1f) strt=(%.2f %.2f %.2f)"
                + " dist=%.2f ws=%.2f shrink=%d inGround=%s air=%s ground=%s",
            e.getEntityId(), e.getType(), e.ticksExisted, e.isDead, e.posX, e.posY, e.posZ, e.motionX, e.motionY,
            e.motionZ, e.rotationYaw, e.rotationPitch, e.strtX(), e.strtY(), e.strtZ(), e.dist, e.waveScale,
            e.getShrink(), field(e, "inGround"), field(e, "ticksInAir"), field(e, "ticksInGround"));
    }

    private static Object field(Object o, String name) {
        try {
            java.lang.reflect.Field f = EntityEnergyAtt.class.getDeclaredField(name);
            f.setAccessible(true);
            return f.get(o);
        } catch (Exception e) {
            return "?";
        }
    }

    /** Temporary side shooters (integrated server thread only). */
    private static final java.util.List<Entity> SHOOTERS = new java.util.ArrayList<>();

    /** Integrated server thread: moves the last temporary shooter (else the player) right/forward/up of the view. */
    private static void move(String playerName, double side, double forward, double up) {
        MinecraftServer server = MinecraftServer.getServer();
        if (server == null) return;
        Entity who = null;
        for (int i = SHOOTERS.size() - 1; i >= 0 && who == null; i--) {
            if (!SHOOTERS.get(i).isDead) who = SHOOTERS.get(i);
        }
        if (who == null) {
            for (Object o : server.getConfigurationManager().playerEntityList) {
                if (o instanceof EntityPlayerMP && ((EntityPlayerMP) o).getCommandSenderName().equals(playerName)) {
                    who = (Entity) o;
                }
            }
        }
        if (who == null) return;
        EntityPlayerMP viewer = null;
        for (Object o : server.getConfigurationManager().playerEntityList) {
            if (o instanceof EntityPlayerMP && ((EntityPlayerMP) o).getCommandSenderName().equals(playerName)) {
                viewer = (EntityPlayerMP) o;
            }
        }
        // Directions of the player's view, so a move reads the same on screen whoever moves
        double yaw = Math.toRadians(viewer != null ? viewer.rotationYaw : who.rotationYaw);
        double fx = -Math.sin(yaw), fz = Math.cos(yaw);
        double rx = -Math.cos(yaw), rz = -Math.sin(yaw);
        double x = who.posX + rx * side + fx * forward, y = who.posY + up, z = who.posZ + rz * side + fz * forward;
        if (who instanceof EntityPlayerMP) {
            ((EntityPlayerMP) who).playerNetServerHandler.setPlayerLocation(x, y, z, who.rotationYaw, who.rotationPitch);
        } else {
            who.setPosition(x, y, z);
            if (who instanceof net.minecraft.entity.EntityLiving) ((net.minecraft.entity.EntityLiving) who).getNavigator().clearPathEntity();
        }
        VFXEngine.LOGGER.info("[VFX] [DBC] [dev] moved " + who.getCommandSenderName() + " to " + x + " " + y + " " + z);
    }

    /**
     * Integrated server thread: a real attack, so the client receives it through the normal spawn packet.
     * With {@code side}, a temporary mob 6 blocks to the left and 12 ahead of the player fires across the view.
     */
    private static void fire(String playerName, byte type, byte color, float size, byte speed, String where,
                             int destroyerRgb) {
        MinecraftServer server = MinecraftServer.getServer();
        if (server == null) return;
        EntityPlayerMP player = null;
        for (Object o : server.getConfigurationManager().playerEntityList) {
            if (o instanceof EntityPlayerMP && ((EntityPlayerMP) o).getCommandSenderName().equals(playerName)) {
                player = (EntityPlayerMP) o;
            }
        }
        if (player == null) return;
        net.minecraft.entity.EntityLivingBase shooter = player;
        if ("high".equals(where)) {
            // 25 blocks up, 4 ahead of the player, looking 55 degrees down: the attack lands about 20 blocks ahead
            net.minecraft.entity.passive.EntityPig pig = new net.minecraft.entity.passive.EntityPig(player.worldObj);
            double yaw = Math.toRadians(player.rotationYaw);
            pig.setLocationAndAngles(player.posX - Math.sin(yaw) * 4, player.posY + 25, player.posZ + Math.cos(yaw) * 4,
                player.rotationYaw, 55f);
            pig.rotationYawHead = pig.prevRotationYawHead = pig.rotationYaw;
            pig.noClip = true;
            player.worldObj.spawnEntityInWorld(pig);
            SHOOTERS.add(pig);
            shooter = pig;
        } else if ("ahead".equals(where)) {
            // 4 blocks ahead of the player, facing the same way: the attack flies away from the camera
            net.minecraft.entity.passive.EntityPig pig = new net.minecraft.entity.passive.EntityPig(player.worldObj);
            double yaw = Math.toRadians(player.rotationYaw);
            pig.setLocationAndAngles(player.posX - Math.sin(yaw) * 4, player.posY, player.posZ + Math.cos(yaw) * 4,
                player.rotationYaw, 0f);
            pig.rotationYawHead = pig.prevRotationYawHead = pig.rotationYaw;
            player.worldObj.spawnEntityInWorld(pig);
            SHOOTERS.add(pig);
            shooter = pig;
        } else if ("side".equals(where)) {
            net.minecraft.entity.passive.EntityPig pig = new net.minecraft.entity.passive.EntityPig(player.worldObj);
            double yaw = Math.toRadians(player.rotationYaw);
            double fx = -Math.sin(yaw), fz = Math.cos(yaw);
            double rx = -Math.cos(yaw), rz = -Math.sin(yaw);
            pig.setLocationAndAngles(player.posX + fx * 12 - rx * 6, player.posY, player.posZ + fz * 12 - rz * 6,
                player.rotationYaw + 90f, 0f);
            pig.rotationYawHead = pig.rotationYaw;
            pig.prevRotationYawHead = pig.rotationYaw;
            player.worldObj.spawnEntityInWorld(pig);
            SHOOTERS.add(pig);
            shooter = pig;
        }
        byte[] sts = new byte[32];
        EntityEnergyAtt att = new EntityEnergyAtt(shooter, type, speed, 100, (byte) 1, color, (byte) 1, (byte) 0,
            (byte) 0, (byte) 0, (byte) 100, 100, 0, sts, (byte) 0, (byte) 100, (byte) 50);
        if (att instanceof KiAttackSafety.KiAttackInternals) {
            ((KiAttackSafety.KiAttackInternals) att).zerosmod$setSize(size);
        }
        att.yOffset = size * 0.5f;
        if (destroyerRgb != -2) {
            // Destroyer attack, optionally with ZeroSMod's custom colour (hex rgb; -1 = DBC default)
            att.destroyer = true;
            if (destroyerRgb >= 0) org.darkoro.zerosmod.ki.DestroyerKiColor.set(att, destroyerRgb);
        }
        player.worldObj.spawnEntityInWorld(att);
        VFXEngine.LOGGER.info("[VFX] [DBC] [dev] fired type " + type + " color " + color + " size " + size);
    }
}
