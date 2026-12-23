package org.darkoro.zerosmod.vfx.schematic;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * Parser deserialising the header of VFX schematic files (.json).
 * 100% server-safe: contains no imports or references to client, OpenGL or LWJGL classes.
 */
public class VFXSchematicParser {

    private static final JsonParser PARSER = new JsonParser();

    /**
     * Lightweight parsing of the schematic header.
     * 100% safe to run on a dedicated server.
     */
    public static VFXSchematic parseHeader(String jsonSource) {
        try {
            JsonObject root = PARSER.parse(jsonSource).getAsJsonObject();
            String id = getString(root, "id", "unnamed_vfx");
            int duration = getInt(root, "duration", 60);
            boolean loop = getBoolean(root, "loop", false);
            double trackingRadius = getFloat(root, "trackingRadius", 96.0f);

            return new VFXSchematic(id, duration, loop, trackingRadius, jsonSource);
        } catch (Exception e) {
            throw new RuntimeException("Error parsing the VFX schematic header", e);
        }
    }

    private static String getString(JsonObject obj, String name, String def) {
        return (obj.has(name) && !obj.get(name).isJsonNull()) ? obj.get(name).getAsString() : def;
    }

    private static int getInt(JsonObject obj, String name, int def) {
        return (obj.has(name) && !obj.get(name).isJsonNull()) ? obj.get(name).getAsInt() : def;
    }

    private static float getFloat(JsonObject obj, String name, float def) {
        return (obj.has(name) && !obj.get(name).isJsonNull()) ? obj.get(name).getAsFloat() : def;
    }

    private static boolean getBoolean(JsonObject obj, String name, boolean def) {
        return (obj.has(name) && !obj.get(name).isJsonNull()) ? obj.get(name).getAsBoolean() : def;
    }
}
