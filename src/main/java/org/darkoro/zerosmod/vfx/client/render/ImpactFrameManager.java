package org.darkoro.zerosmod.vfx.client.render;

import org.darkoro.zerosmod.vfx.client.vfx.VFXManager;
import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;

/**
 * Advanced manager of anime impact frames (DBS style: Broly, Arcane, Sparking! ZERO):
 * - Very high contrast frames (manga B&W, negative invert, Hakai neon, focus lines, flash star + cross, white flash)
 * - Support for rhythmic beat sequences (e.g. Star -> Invert -> Focus Lines -> Flash White)
 * - Impact focus coordinates and high-frequency shake (Sakurai hitstop jitter)
 */
public class ImpactFrameManager {
    private static final ImpactFrameManager INSTANCE = new ImpactFrameManager();

    public enum Type {
        MANGA_BW(0),
        NEGATIVE_INVERT(1),
        HAKAI_PURPLE(2),
        FOCUS_LINES(3),
        HATCHED_STAR(4),
        FLASH_WHITE(5);

        public final int modeId;
        Type(int id) { this.modeId = id; }
    }

    public static class Beat {
        public final Type type;
        public final int durationTicks;

        public Beat(Type type, int durationTicks) {
            this.type = type != null ? type : Type.MANGA_BW;
            this.durationTicks = Math.max(1, durationTicks);
        }
    }

    private Type currentType = Type.MANGA_BW;
    private int ticksRemaining = 0;
    private float focusX = 0.5f;
    private float focusY = 0.5f;
    private float jitter = 3.0f;
    private int seed = 1;

    private final Queue<Beat> sequenceQueue = new ArrayDeque<Beat>();

    private static int captureTexId = -1;
    private static int lastW = -1, lastH = -1;

    public static ImpactFrameManager getInstance() {
        return INSTANCE;
    }

    private ImpactFrameManager() {}

    /**
     * Triggers a single impact frame for the given duration.
     */
    public void trigger(Type type, int durationTicks) {
        trigger(type, durationTicks, 0.5f, 0.5f);
    }

    public void trigger(Type type, int durationTicks, float focusX, float focusY) {
        this.sequenceQueue.clear();
        this.currentType = (type != null) ? type : Type.MANGA_BW;
        this.ticksRemaining = Math.max(1, durationTicks);
        this.focusX = focusX;
        this.focusY = focusY;
        this.seed = (int) (System.nanoTime() & 0xFFFF);
    }

    /**
     * Triggers a sequence of rhythmic beats in sakuga anime style.
     */
    public void triggerSequence(List<Beat> beats, float focusX, float focusY) {
        this.sequenceQueue.clear();
        if (beats == null || beats.isEmpty()) return;

        this.focusX = focusX;
        this.focusY = focusY;
        this.sequenceQueue.addAll(beats);
        advanceSequence();
    }

    /**
     * Standard anime explosion sequence preset:
     * 1. Flash star & cross (2 ticks)
     * 2. Negative invert (1 tick)
     * 3. Manga focus lines (2 ticks)
     * 4. Flash white (1 tick) before the blast dome expands
     */
    public void triggerExplosionSequence(float focusX, float focusY) {
        List<Beat> beats = new ArrayList<Beat>();
        beats.add(new Beat(Type.HATCHED_STAR, 2));
        beats.add(new Beat(Type.NEGATIVE_INVERT, 1));
        beats.add(new Beat(Type.FOCUS_LINES, 2));
        beats.add(new Beat(Type.FLASH_WHITE, 1));
        triggerSequence(beats, focusX, focusY);
    }

    private void advanceSequence() {
        if (!sequenceQueue.isEmpty()) {
            Beat next = sequenceQueue.poll();
            this.currentType = next.type;
            this.ticksRemaining = next.durationTicks;
            this.seed++;
        } else {
            this.ticksRemaining = 0;
        }
    }

    public void tick() {
        if (ticksRemaining > 0) {
            ticksRemaining--;
            seed++;
            if (ticksRemaining <= 0 && !sequenceQueue.isEmpty()) {
                advanceSequence();
            }
        }
    }

    public boolean isActive() {
        return ticksRemaining > 0;
    }

    public Type getCurrentType() {
        return currentType;
    }

    public int getTicksRemaining() {
        return ticksRemaining;
    }

    public float getFocusX() {
        return focusX;
    }

    public float getFocusY() {
        return focusY;
    }

    public void setFocus(float x, float y) {
        this.focusX = x;
        this.focusY = y;
    }

    public void render() {
        if (!isActive()) return;

        Minecraft mc = Minecraft.getMinecraft();
        int width = mc.displayWidth;
        int height = mc.displayHeight;
        if (width <= 0 || height <= 0) return;

        SceneColorHelper.capture();

        ShaderProgram shader = VFXManager.getInstance().getShader("impact_frame");
        if (shader == null) return;

        RenderState.begin(RenderState.BlendMode.NORMAL, false, false);
        try {
            GL11.glDisable(GL11.GL_DEPTH_TEST);

            SceneColorHelper.bindToUnit(0);

            shader.use();
            shader.setInt("u_texture", 0);
            shader.setInt("u_mode", currentType.modeId);
            shader.setVec2("u_resolution", width, height);
            shader.setVec2("u_focus", focusX, focusY);
            shader.setFloat("u_seed", seed);
            shader.setFloat("u_jitter", jitter);
            float time = (mc.theWorld != null) ? mc.theWorld.getTotalWorldTime() * 0.05f : 0.0f;
            shader.setFloat("u_time", time);

            renderScreenQuad(width, height);
        } finally {
            ShaderProgram.release();
            RenderState.end();
        }
    }

    private void renderScreenQuad(int width, int height) {
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glPushMatrix();
        try {
            GL11.glLoadIdentity();
            GL11.glOrtho(0.0D, width, height, 0.0D, 1000.0D, 3000.0D);

            GL11.glMatrixMode(GL11.GL_MODELVIEW);
            GL11.glPushMatrix();
            try {
                GL11.glLoadIdentity();
                GL11.glTranslatef(0.0F, 0.0F, -2000.0F);

                GL11.glBegin(GL11.GL_QUADS);
                GL11.glTexCoord2f(0.0F, 0.0F); GL11.glVertex3f(0.0F, height, 0.0F);
                GL11.glTexCoord2f(1.0F, 0.0F); GL11.glVertex3f(width, height, 0.0F);
                GL11.glTexCoord2f(1.0F, 1.0F); GL11.glVertex3f(width, 0.0F, 0.0F);
                GL11.glTexCoord2f(0.0F, 1.0F); GL11.glVertex3f(0.0F, 0.0F, 0.0F);
                GL11.glEnd();
            } finally {
                GL11.glPopMatrix();
            }
        } finally {
            GL11.glMatrixMode(GL11.GL_PROJECTION);
            GL11.glPopMatrix();
            GL11.glMatrixMode(GL11.GL_MODELVIEW);
        }
    }
}
