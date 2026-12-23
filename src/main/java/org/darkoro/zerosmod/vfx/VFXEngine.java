package org.darkoro.zerosmod.vfx;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.event.FMLServerStartingEvent;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.darkoro.zerosmod.ZeroSMod;
import org.darkoro.zerosmod.config.ConfigHandler;
import org.darkoro.zerosmod.vfx.network.VFXNetwork;
import org.darkoro.zerosmod.vfx.schematic.VFXSchematicRegistry;
import org.darkoro.zerosmod.vfx.server.ServerVFXEventHandler;
import org.darkoro.zerosmod.vfx.server.ServerVFXManager;

/**
 * Common (server-safe) lifecycle of the visual effects engine, called from the ZeroSMod proxies.
 * The client half lives in {@code org.darkoro.zerosmod.vfx.client.VFXClientEngine}.
 */
public final class VFXEngine {

  /** Shared with ZeroSMod's own log ("zerosmod"); VFX messages are tagged with {@code [VFX]}. */
  public static final Logger LOGGER = LogManager.getLogger(ZeroSMod.MODID);

  /** Server effects folder, relative to {@code config/zerosmod}. */
  public static final String EFFECTS_FOLDER = "vfx/effects";

  private static File serverEffectsDirectory;

  private VFXEngine() {}

  public static void preInit(FMLPreInitializationEvent event) {
    serverEffectsDirectory = new File(ConfigHandler.getConfigDir(event), EFFECTS_FOLDER);
    if (!serverEffectsDirectory.exists()) {
      //noinspection ResultOfMethodCallIgnored
      serverEffectsDirectory.mkdirs();
    }
    writeFolderReadme(serverEffectsDirectory);
    VFXNetwork.init();
    FMLCommonHandler.instance().bus().register(new ServerVFXEventHandler());
  }

  /** Loads the effective effect set for the (integrated or dedicated) server that is starting. */
  public static void serverStarting(FMLServerStartingEvent event) {
    ServerVFXManager.getInstance().reset();
    VFXSchematicRegistry.getInstance().loadServer(serverEffectsDirectory);
  }

  /**
   * Re-reads every effect source and syncs the result to all connected players.
   *
   * @return number of loaded effects
   */
  public static int reload() {
    return VFXSchematicRegistry.getInstance().reload();
  }

  /** {@code config/zerosmod/vfx/effects}, or null before pre-initialisation. */
  public static File getServerEffectsDirectory() {
    return serverEffectsDirectory;
  }

  private static void writeFolderReadme(File dir) {
    File readme = new File(dir, "README.txt");
    if (readme.exists()) {
      return;
    }
    try (PrintWriter writer = new PrintWriter(new FileWriter(readme))) {
      writer.println("ZeroSMod visual effects (server side)");
      writer.println();
      writer.println("Every *.json file in this folder is an effect. An effect with the same \"id\" as a built-in");
      writer.println("one (shipped in the ZeroSMod jar or in another mod) replaces it; new ids are added.");
      writer.println("The server sends the effective set to players when they join and after /zsmod reload,");
      writer.println("so clients do not need these files.");
    } catch (IOException e) {
      LOGGER.warn("[VFX] Could not write " + readme.getAbsolutePath(), e);
    }
  }
}
