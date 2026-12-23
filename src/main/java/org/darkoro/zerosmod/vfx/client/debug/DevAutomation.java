package org.darkoro.zerosmod.vfx.client.debug;

import org.darkoro.zerosmod.vfx.VFXEngine;
import org.darkoro.zerosmod.vfx.client.vfx.VFXManager;
import org.darkoro.zerosmod.vfx.client.vfx.VFXRegistry;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/**
 * Development automation: runs a command script in the client (joins the world, spawns effects,
 * takes screenshots, quits). Used to visually check engine changes without interaction.
 * Active only with <code>-Dzerosmod.vfx.dev.script=path/script.txt</code>; otherwise it is not registered.
 *
 * <pre>
 *   join New World          joins the world (folder in saves/; created as a flat creative world with commands if missing)
 *   wait 40                 waits N ticks
 *   time 18000              sets the world time (integrated server) and freezes the day/night cycle
 *   look 0 5                player yaw pitch
 *   hidegui                 hides the HUD and keeps GUI screens (e.g. other mods' pop-ups) closed
 *   spawn beam_cannon 1.0 8 0   id scale forwardDistance height  (client-only instance)
 *   cmd /zsmod reload       sends a chat command as the player
 *   clear                   removes every effect
 *   shot name               saves screenshots/name.png
 *   quit                    closes the client
 * </pre>
 * Other parts of the mod can add commands with {@link #registerCommand} (for example DBC attack spawning).
 */
@SideOnly(Side.CLIENT)
public final class DevAutomation {

    public static final String PROPERTY = "zerosmod.vfx.dev.script";

    /** Extra script command: receives the split line (index 0 = command name) and the raw line. */
    public interface Command {
        void run(String[] args, String line) throws Exception;
    }

    private static final java.util.Map<String, Command> EXTRA = new java.util.HashMap<>();

    /** Adds a script command (lower-case name); only used when a dev script runs. */
    public static void registerCommand(String name, Command command) {
        EXTRA.put(name.toLowerCase(), command);
    }

    /** True when a dev script was requested for this run. */
    public static boolean isRequested() {
        String path = System.getProperty(PROPERTY);
        return path != null && !path.isEmpty();
    }

    private final List<String> lines = new ArrayList<>();
    private int cursor = 0;
    private int waitTicks = 0;
    private boolean joinRequested = false;
    /** After "hidegui": screens opened by other mods (news pop-ups, menus) are closed so they do not cover shots. */
    private boolean closeScreens = false;

    private DevAutomation(List<String> lines) {
        this.lines.addAll(lines);
    }

    public static void installIfRequested() {
        String path = System.getProperty(PROPERTY);
        if (path == null || path.isEmpty()) return;
        try {
            List<String> raw = Files.readAllLines(new File(path).toPath(), StandardCharsets.UTF_8);
            List<String> cleaned = new ArrayList<>();
            for (String l : raw) {
                String t = l.trim();
                if (!t.isEmpty() && !t.startsWith("#")) cleaned.add(t);
            }
            DevAutomation auto = new DevAutomation(cleaned);
            FMLCommonHandler.instance().bus().register(auto);
            VFXEngine.LOGGER.info("[VFX] [DevAutomation] script loaded: " + path + " (" + cleaned.size() + " commands)");
        } catch (Exception e) {
            VFXEngine.LOGGER.error("[VFX] [DevAutomation] could not read the script " + path, e);
        }
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        mc.gameSettings.pauseOnLostFocus = false;
        if (closeScreens && mc.theWorld != null && mc.currentScreen != null) {
            mc.displayGuiScreen(null);
        }

        if (waitTicks > 0) {
            waitTicks--;
            return;
        }
        while (cursor < lines.size()) {
            String line = lines.get(cursor);
            String[] a = line.split("\\s+");
            String cmd = a[0].toLowerCase();

            // Commands that need the world wait until it is loaded
            if (!cmd.equals("join") && !cmd.equals("quit") && (mc.theWorld == null || mc.thePlayer == null)) return;

            try {
                if (cmd.equals("join")) {
                    if (mc.theWorld != null) {
                        cursor++;
                        continue;
                    }
                    if (!joinRequested && mc.currentScreen instanceof GuiMainMenu) {
                        joinRequested = true;
                        String folder = line.substring(4).trim();
                        VFXEngine.LOGGER.info("[VFX] [DevAutomation] join " + folder);
                        // A missing save is created as a flat creative world, so scripts work in a fresh run/ folder
                        boolean exists = new File(new File(mc.mcDataDir, "saves"), folder).isDirectory();
                        WorldSettings settings = exists ? null
                            : new WorldSettings(0L, WorldSettings.GameType.CREATIVE, false, false, WorldType.FLAT)
                                .enableCommands();
                        mc.launchIntegratedServer(folder, folder, settings);
                    }
                    return;
                } else if (cmd.equals("wait")) {
                    waitTicks = Integer.parseInt(a[1]);
                    cursor++;
                    return;
                } else if (cmd.equals("time")) {
                    MinecraftServer server = MinecraftServer.getServer();
                    if (server != null) {
                        for (WorldServer ws : server.worldServers) {
                            ws.setWorldTime(Long.parseLong(a[1]));
                            ws.getGameRules().setOrCreateGameRule("doDaylightCycle", "false");
                        }
                    }
                } else if (cmd.equals("look")) {
                    mc.thePlayer.rotationYaw = mc.thePlayer.prevRotationYaw = Float.parseFloat(a[1]);
                    mc.thePlayer.rotationPitch = mc.thePlayer.prevRotationPitch = Float.parseFloat(a[2]);
                } else if (cmd.equals("hidegui")) {
                    mc.gameSettings.hideGUI = true;
                    closeScreens = true;
                    if (mc.currentScreen != null) mc.displayGuiScreen(null);
                } else if (cmd.equals("spawn")) {
                    String id = a[1];
                    float scale = a.length > 2 ? Float.parseFloat(a[2]) : 1.0f;
                    double forward = a.length > 3 ? Double.parseDouble(a[3]) : 8.0;
                    double up = a.length > 4 ? Double.parseDouble(a[4]) : 0.0;
                    float yawRad = mc.thePlayer.rotationYaw * (float) Math.PI / 180.0f;
                    double x = mc.thePlayer.posX - MathHelper.sin(yawRad) * forward;
                    double z = mc.thePlayer.posZ + MathHelper.cos(yawRad) * forward;
                    double y = mc.thePlayer.boundingBox.minY + up;
                    if (VFXRegistry.spawn(id, mc.theWorld, x, y, z, scale) == null) {
                        VFXEngine.LOGGER.warn("[VFX] [DevAutomation] unknown effect: " + id);
                    }
                } else if (cmd.equals("cmd")) {
                    // Runs a chat command as the player, e.g. "cmd /zsmod reload"
                    mc.thePlayer.sendChatMessage(line.substring(3).trim());
                } else if (cmd.equals("view")) {
                    org.darkoro.zerosmod.vfx.client.VFXSettings.debugView = Integer.parseInt(a[1]);
                } else if (cmd.equals("clear")) {
                    VFXManager.getInstance().clearAll();
                } else if (cmd.equals("shot")) {
                    String name = a[1].endsWith(".png") ? a[1] : a[1] + ".png";
                    ScreenShotHelper.saveScreenshot(mc.mcDataDir, name, mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
                    VFXEngine.LOGGER.info("[VFX] [DevAutomation] screenshot " + name);
                } else if (cmd.equals("quit")) {
                    VFXEngine.LOGGER.info("[VFX] [DevAutomation] quit");
                    mc.shutdown();
                    cursor++;
                    return;
                } else if (EXTRA.containsKey(cmd)) {
                    EXTRA.get(cmd).run(a, line);
                } else {
                    VFXEngine.LOGGER.warn("[VFX] [DevAutomation] unknown command: " + line);
                }
            } catch (Exception e) {
                VFXEngine.LOGGER.error("[VFX] [DevAutomation] error in '" + line + "'", e);
            }
            cursor++;
        }
    }
}
