package org.darkoro.zerosmod.vfx.network;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;
import org.darkoro.zerosmod.ZeroSMod;

import java.nio.charset.StandardCharsets;

/**
 * Network packet syncing VFX effect definitions from the server to clients.
 * Lets players render effects defined only on the server without having
 * to download any configuration file manually.
 * <p>
 * A full sync starts with a {@link #reset()} packet, which makes the client forget the effects of a
 * previous sync and fall back to the ones bundled in its jars; every other packet adds or replaces one effect.
 */
public class PacketVFXSchematicSync implements IMessage {
    private static final int MAX_JSON_BYTES = 10_000_000;

    private String schematicId;
    private String jsonSource;
    private boolean reset;

    public PacketVFXSchematicSync() {}

    public PacketVFXSchematicSync(String schematicId, String jsonSource) {
        this(schematicId, jsonSource, false);
    }

    public PacketVFXSchematicSync(String schematicId, String jsonSource, boolean reset) {
        this.schematicId = schematicId;
        this.jsonSource = jsonSource;
        this.reset = reset;
    }

    /** First packet of a full sync: drops the server effects received earlier, carries no effect. */
    public static PacketVFXSchematicSync reset() {
        return new PacketVFXSchematicSync("", "", true);
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        this.reset = buf.readBoolean();
        this.schematicId = ByteBufUtils.readUTF8String(buf);
        int len = buf.readInt();
        if (len < 0 || len > buf.readableBytes() || len > MAX_JSON_BYTES) {
            this.jsonSource = "{}";
            return;
        }
        byte[] bytes = new byte[len];
        buf.readBytes(bytes);
        this.jsonSource = new String(bytes, StandardCharsets.UTF_8);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeBoolean(reset);
        ByteBufUtils.writeUTF8String(buf, schematicId != null ? schematicId : "");
        byte[] bytes = (jsonSource != null ? jsonSource : "").getBytes(StandardCharsets.UTF_8);
        buf.writeInt(bytes.length);
        buf.writeBytes(bytes);
    }

    public String getSchematicId() {
        return schematicId;
    }

    public String getJsonSource() {
        return jsonSource;
    }

    public boolean isReset() {
        return reset;
    }

    /** Runs on the client through the proxy, so this class stays loadable on a dedicated server. */
    public static class Handler implements IMessageHandler<PacketVFXSchematicSync, IMessage> {
        @Override
        public IMessage onMessage(PacketVFXSchematicSync message, MessageContext ctx) {
            ZeroSMod.proxy.handleVfxSchematicSync(message);
            return null;
        }
    }
}
