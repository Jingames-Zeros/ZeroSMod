package org.darkoro.zerosmod.dbcvfx;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import org.darkoro.zerosmod.ZeroSMod;

/**
 * Server to client: the DBC visuals mapping ({@code dbc_vfx.json}), gzip-compressed. Sent on login and after
 * {@code /zsmod reload}. Carries only visual settings; clients never send anything back.
 */
public class SyncDbcVfxConfigPacket implements IMessage {

    /** Upper bound of the uncompressed JSON (a normal mapping is a few KB). */
    static final int MAX_JSON_BYTES = 1 << 20;

    private String json;

    public SyncDbcVfxConfigPacket() {}

    public SyncDbcVfxConfigPacket(String json) {
        this.json = json;
    }

    public String getJson() {
        return json;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        int len = buf.readInt();
        if (len < 0 || len > buf.readableBytes() || len > MAX_JSON_BYTES) {
            json = null;
            buf.skipBytes(buf.readableBytes());
            return;
        }
        byte[] packed = new byte[len];
        buf.readBytes(packed);
        try {
            json = new String(gunzip(packed), StandardCharsets.UTF_8);
        } catch (IOException e) {
            json = null;
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        byte[] packed;
        try {
            packed = gzip((json == null ? "" : json).getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            packed = new byte[0];
        }
        buf.writeInt(packed.length);
        buf.writeBytes(packed);
    }

    static byte[] gzip(byte[] data) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(Math.max(64, data.length / 4));
        try (GZIPOutputStream gz = new GZIPOutputStream(out)) {
            gz.write(data);
        }
        return out.toByteArray();
    }

    static byte[] gunzip(byte[] data) throws IOException {
        if (data.length == 0) return data;
        try (GZIPInputStream gz = new GZIPInputStream(new ByteArrayInputStream(data))) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = gz.read(buf)) > 0) {
                out.write(buf, 0, n);
                if (out.size() > MAX_JSON_BYTES) throw new IOException("mapping too large");
            }
            return out.toByteArray();
        }
    }

    /** Runs on the client through the proxy, so this class stays loadable on a dedicated server. */
    public static class Handler implements IMessageHandler<SyncDbcVfxConfigPacket, IMessage> {
        @Override
        public IMessage onMessage(SyncDbcVfxConfigPacket message, MessageContext ctx) {
            if (message.getJson() != null) {
                ZeroSMod.proxy.handleDbcVfxConfig(message.getJson());
            }
            return null;
        }
    }
}
