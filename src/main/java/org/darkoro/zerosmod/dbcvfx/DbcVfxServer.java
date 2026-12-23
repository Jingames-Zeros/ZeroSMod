package org.darkoro.zerosmod.dbcvfx;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent;
import cpw.mods.fml.relauncher.Side;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import net.minecraft.entity.player.EntityPlayerMP;
import org.darkoro.zerosmod.vfx.VFXEngine;
import org.darkoro.zerosmod.vfx.network.VFXNetwork;

/**
 * Server side of the DBC visuals: reads {@code config/zerosmod/dbc_vfx.json} (written from the bundled default when
 * missing, and replaced by it when it is the unedited default of an earlier version) and sends it to every player on login and after {@code /zsmod reload}. Clients apply it to their own
 * rendering only; nothing here touches gameplay.
 */
public final class DbcVfxServer {

    public static final String FILE_NAME = "dbc_vfx.json";
    /** Discriminator on the VFX channel ({@link VFXNetwork}); 0-2 belong to the engine. */
    public static final int PACKET_ID = 3;

    private static final DbcVfxServer INSTANCE = new DbcVfxServer();
    private static File file;
    private static String json;
    private static boolean registered;

    private DbcVfxServer() {}

    /** Registers the packet and the login hook; call once in pre-init on both sides. */
    public static synchronized void preInit(File configDir) {
        if (registered) return;
        registered = true;
        file = new File(configDir, FILE_NAME);
        VFXNetwork.CHANNEL.registerMessage(SyncDbcVfxConfigPacket.Handler.class, SyncDbcVfxConfigPacket.class,
            PACKET_ID, Side.CLIENT);
        FMLCommonHandler.instance().bus().register(INSTANCE);
    }

    /** (Re)reads the mapping file; a missing file is created from the bundled default. */
    public static synchronized void load() {
        String text = null;
        if (file != null) {
            try {
                if (!file.exists()) {
                    String def = DbcVfxConfig.readDefaultText();
                    if (def != null) {
                        Files.write(file.toPath(), def.getBytes(StandardCharsets.UTF_8));
                    }
                }
                if (file.exists()) {
                    text = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
                    String def = DbcVfxConfig.readDefaultText();
                    if (def != null && DbcVfxConfig.isUnmodifiedPreviousDefault(text)) {
                        // Written by an earlier build and never edited: take the new default (new effects, fixes)
                        Files.write(file.toPath(), def.getBytes(StandardCharsets.UTF_8));
                        text = def;
                        VFXEngine.LOGGER.info("[VFX] [DBC] " + FILE_NAME + " was the unedited default of an earlier version: updated");
                    }
                }
            } catch (IOException e) {
                VFXEngine.LOGGER.warn("[VFX] [DBC] Could not read " + file.getAbsolutePath() + ": " + e.getMessage());
            }
        }
        if (text == null) text = DbcVfxConfig.readDefaultText();
        DbcVfxConfig parsed = DbcVfxConfig.parse(text);
        for (String problem : parsed.problems()) {
            VFXEngine.LOGGER.warn("[VFX] [DBC] " + FILE_NAME + ": " + problem);
        }
        json = text;
    }

    /** The mapping text sent to clients (the bundled default before {@link #load()}). */
    public static synchronized String json() {
        if (json == null) json = DbcVfxConfig.readDefaultText();
        return json;
    }

    /** Re-reads the file and sends it to every connected player. */
    public static void reload() {
        load();
        broadcast();
    }

    public static void broadcast() {
        String text = json();
        if (text != null) VFXNetwork.CHANNEL.sendToAll(new SyncDbcVfxConfigPacket(text));
    }

    public static void sendTo(EntityPlayerMP player) {
        String text = json();
        if (text != null && player != null) VFXNetwork.CHANNEL.sendTo(new SyncDbcVfxConfigPacket(text), player);
    }

    /**
     * Development helper (dev scripts only): sets the mode of one kind key, or of every key with {@code "*"}, in the
     * mapping held in memory and syncs it, exactly like an edited file followed by a reload.
     */
    public static synchronized void devSetMode(String kindKey, String mode) {
        JsonObject root = new JsonParser().parse(json()).getAsJsonObject();
        JsonObject kinds = root.has("kinds") ? root.getAsJsonObject("kinds") : new JsonObject();
        for (java.util.Map.Entry<String, JsonElement> e : kinds.entrySet()) {
            if (("*".equals(kindKey) || e.getKey().equals(kindKey)) && e.getValue().isJsonObject()) {
                e.getValue().getAsJsonObject().addProperty("mode", mode);
            }
        }
        json = root.toString();
        broadcast();
    }

    /** Dev scripts only: sets the charge anchor of every charge.* key (point name or JSON object) and syncs it. */
    public static synchronized void devSetChargeAnchor(String anchorJson) {
        JsonObject root = new JsonParser().parse(json()).getAsJsonObject();
        JsonObject kinds = root.has("kinds") ? root.getAsJsonObject("kinds") : new JsonObject();
        JsonElement anchor = new JsonParser().parse(anchorJson);
        for (java.util.Map.Entry<String, JsonElement> e : kinds.entrySet()) {
            if (e.getKey().startsWith("charge.") && e.getValue().isJsonObject()) {
                e.getValue().getAsJsonObject().add("chargeAnchor", anchor);
            }
        }
        json = root.toString();
        broadcast();
    }

    @SubscribeEvent
    public void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.player instanceof EntityPlayerMP) {
            sendTo((EntityPlayerMP) event.player);
        }
    }
}
