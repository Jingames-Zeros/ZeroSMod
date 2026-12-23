package org.darkoro.zerosmod.vfx.client.render;

import org.darkoro.zerosmod.vfx.VFXEngine;
import org.darkoro.zerosmod.vfx.client.render.pipeline.VFXRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Advanced GLSL shader manager for LWJGL 2 / Minecraft 1.7.10.
 * Supports loading from assets, compiling, linking and uniform caching.
 */
public class ShaderProgram {
    private final int programId;
    private final int vertexShaderId;
    private final int fragmentShaderId;
    private final Map<String, Integer> uniformLocationCache = new HashMap<>();
    private static int activeProgram = 0;
    private boolean valid = true;

    public ShaderProgram(ResourceLocation vertLocation, ResourceLocation fragLocation) {
        String vertSource = loadResource(vertLocation);
        String fragSource = loadResource(fragLocation);

        this.vertexShaderId = compileShader(vertSource, GL20.GL_VERTEX_SHADER, vertLocation.toString());
        this.fragmentShaderId = compileShader(fragSource, GL20.GL_FRAGMENT_SHADER, fragLocation.toString());

        if (this.vertexShaderId == -1 || this.fragmentShaderId == -1) {
            this.valid = false;
            this.programId = 0;
            return;
        }

        this.programId = GL20.glCreateProgram();
        GL20.glAttachShader(programId, vertexShaderId);
        GL20.glAttachShader(programId, fragmentShaderId);
        GL20.glLinkProgram(programId);

        int linkStatus = GL20.glGetProgrami(programId, GL20.GL_LINK_STATUS);
        if (linkStatus == GL11.GL_FALSE) {
            String log = GL20.glGetProgramInfoLog(programId, 1024);
            VFXEngine.LOGGER.error("[VFX] Error linking the shader program: " + log);
            this.valid = false;
        }
    }

    public static String preprocessFragmentSource(String source) {
        if (source == null || source.contains("#define UVFX_GLOW")) {
            return source;
        }
        int insertPos = 0;
        String[] lines = source.split("\r?\n");
        int byteOffset = 0;
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.startsWith("#version") || trimmed.startsWith("#extension") || trimmed.isEmpty()) {
                byteOffset += line.length() + 1;
                insertPos = byteOffset;
            } else {
                break;
            }
        }
        String header = "\nvec3 uvfx_glowRgb = vec3(0.0);\n#define UVFX_GLOW(rgb) uvfx_glowRgb = (rgb)\n";
        if (insertPos > 0 && insertPos <= source.length()) {
            return source.substring(0, insertPos) + header + source.substring(insertPos);
        } else {
            return header + source;
        }
    }

    private static final Pattern MAIN_SIGNATURE = Pattern.compile("(?m)^\\s*void\\s+main\\s*\\(\\s*(void)?\\s*\\)");
    private static final Pattern FRAG_COLOR = Pattern.compile("\\bgl_FragColor\\b");
    private static final Pattern GLOW_CALL = Pattern.compile("(?m)^(?!\\s*#).*\\bUVFX_GLOW\\s*\\(");

    /**
     * Makes every fragment shader also write the glow, in the same draw as the colour (MRT):
     * gl_FragData[0] = colour, gl_FragData[1] = glow. The glow is the one named with
     * UVFX_GLOW(rgb) if the shader uses it, otherwise the colour itself; in both cases weighted by
     * u_uvfxGlow (0 for non-emissive components, which therefore darken the glow behind them).
     * Shaders already using gl_FragData are left untouched: they handle the targets themselves.
     */
    public static String injectGlowOutput(String source) {
        if (source == null || source.contains("gl_FragData") || !FRAG_COLOR.matcher(source).find()) {
            return source;
        }
        Matcher main = MAIN_SIGNATURE.matcher(source);
        if (!main.find()) return source;

        boolean namedGlow = GLOW_CALL.matcher(source).find();
        String body = FRAG_COLOR.matcher(source).replaceAll("uvfx_FragColor");
        body = MAIN_SIGNATURE.matcher(body).replaceFirst("\nvoid uvfx_userMain()");

        int insertPos = headerEnd(body);
        String header = "\nvec4 uvfx_FragColor = vec4(0.0);\nuniform float u_uvfxGlow;\n";
        body = body.substring(0, insertPos) + header + body.substring(insertPos);

        String glow = namedGlow ? "uvfx_glowRgb" : "uvfx_FragColor.rgb";
        return body + "\nvoid main() {\n"
            + "    uvfx_userMain();\n"
            + "    gl_FragData[0] = uvfx_FragColor;\n"
            + "    gl_FragData[1] = vec4(" + glow + " * u_uvfxGlow, uvfx_FragColor.a);\n"
            + "}\n";
    }

    /** Position right after the leading #version / #extension lines. */
    private static int headerEnd(String source) {
        int pos = 0;
        int lineStart = 0;
        while (lineStart < source.length()) {
            int nl = source.indexOf('\n', lineStart);
            int lineEnd = nl < 0 ? source.length() : nl + 1;
            String t = source.substring(lineStart, lineEnd).trim();
            if (t.startsWith("#version") || t.startsWith("#extension") || t.isEmpty()) {
                pos = lineEnd;
                lineStart = lineEnd;
            } else {
                break;
            }
        }
        return pos;
    }

    private static int compileShader(String source, int type, String path) {
        if (source == null || source.isEmpty()) {
            VFXEngine.LOGGER.error("[VFX] Empty shader source for: " + path);
            return -1;
        }

        if (type == GL20.GL_FRAGMENT_SHADER) {
            source = injectGlowOutput(preprocessFragmentSource(source));
        }

        int shaderId = GL20.glCreateShader(type);
        GL20.glShaderSource(shaderId, source);
        GL20.glCompileShader(shaderId);

        int compileStatus = GL20.glGetShaderi(shaderId, GL20.GL_COMPILE_STATUS);
        if (compileStatus == GL11.GL_FALSE) {
            String log = GL20.glGetShaderInfoLog(shaderId, 1024);
            VFXEngine.LOGGER.error("[VFX] Shader compile error (" + path + "): " + log);
            GL20.glDeleteShader(shaderId);
            return -1;
        }
        return shaderId;
    }

    private static String loadResource(ResourceLocation location) {
        try {
            InputStream in = Minecraft.getMinecraft().getResourceManager().getResource(location).getInputStream();
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append("\n");
            }
            reader.close();

            String res = sb.toString();
            // Pre-emptively strip the UTF-8 Byte Order Mark (BOM) to avoid syntax errors in the GLSL compiler
            if (res.startsWith("\uFEFF")) {
                res = res.substring(1);
            }
            return res.trim();
        } catch (Exception e) {
            VFXEngine.LOGGER.error("[VFX] Could not load the shader resource: " + location, e);
            return "";
        }
    }

    public void use() {
        if (!valid) {
            GL20.glUseProgram(0);
            activeProgram = 0;
            return;
        }
        if (activeProgram != programId) {
            GL20.glUseProgram(programId);
            activeProgram = programId;
        }
        if (glowLocation == -2) glowLocation = GL20.glGetUniformLocation(programId, "u_uvfxGlow");
        if (glowLocation >= 0) GL20.glUniform1f(glowLocation, VFXRenderContext.getGlowWeight());
    }

    private int glowLocation = -2;

    public int getProgramId() {
        return programId;
    }

    public boolean isValid() {
        return valid;
    }

    public static void release() {
        if (activeProgram != 0) {
            GL20.glUseProgram(0);
            activeProgram = 0;
        }
    }

    /**
     * Release at the end of a component: inside a shared run the program stays bound, so the next component with the
     * same shader does not switch it twice. Components that draw without a shader must call {@link #release()} first.
     */
    public static void releaseAfterComponent() {
        if (!RenderState.isShared()) release();
    }

    /** True if the program uses this uniform (skips computing values nobody reads). */
    public boolean hasUniform(String name) {
        return getUniformLocation(name) != -1;
    }

    private int getUniformLocation(String name) {
        Integer cached = uniformLocationCache.get(name);
        if (cached != null) return cached;
        int location = GL20.glGetUniformLocation(programId, name);
        uniformLocationCache.put(name, location);
        return location;
    }

    public void setFloat(String name, float value) {
        int loc = getUniformLocation(name);
        if (loc != -1) GL20.glUniform1f(loc, value);
    }

    public void setVec2(String name, float x, float y) {
        int loc = getUniformLocation(name);
        if (loc != -1) GL20.glUniform2f(loc, x, y);
    }

    public void setVec3(String name, float x, float y, float z) {
        int loc = getUniformLocation(name);
        if (loc != -1) GL20.glUniform3f(loc, x, y, z);
    }

    public void setVec4(String name, float x, float y, float z, float w) {
        int loc = getUniformLocation(name);
        if (loc != -1) GL20.glUniform4f(loc, x, y, z, w);
    }

    public void setInt(String name, int value) {
        int loc = getUniformLocation(name);
        if (loc != -1) GL20.glUniform1i(loc, value);
    }

    public void delete() {
        GL20.glDetachShader(programId, vertexShaderId);
        GL20.glDetachShader(programId, fragmentShaderId);
        GL20.glDeleteShader(vertexShaderId);
        GL20.glDeleteShader(fragmentShaderId);
        GL20.glDeleteProgram(programId);
    }
}
