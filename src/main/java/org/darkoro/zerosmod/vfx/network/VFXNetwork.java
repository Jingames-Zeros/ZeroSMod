package org.darkoro.zerosmod.vfx.network;

import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.relauncher.Side;

/**
 * Dedicated channel of the VFX engine, so its discriminators never collide with ZeroSMod's main channel.
 * Every packet is server to client; the client side is handled through {@code ZeroSMod.proxy}.
 */
public final class VFXNetwork {

    /** Channel name (Forge allows at most 20 characters). */
    public static final String CHANNEL_NAME = "zerosmod_vfx";

    public static final SimpleNetworkWrapper CHANNEL = NetworkRegistry.INSTANCE.newSimpleChannel(CHANNEL_NAME);

    private static boolean initialized;

    private VFXNetwork() {}

    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        CHANNEL.registerMessage(PacketVFX.Handler.class, PacketVFX.class, 0, Side.CLIENT);
        CHANNEL.registerMessage(PacketVFXVirtualEntity.Handler.class, PacketVFXVirtualEntity.class, 1, Side.CLIENT);
        CHANNEL.registerMessage(PacketVFXSchematicSync.Handler.class, PacketVFXSchematicSync.class, 2, Side.CLIENT);
    }
}
