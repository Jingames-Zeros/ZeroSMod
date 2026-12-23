package org.darkoro.zerosmod.dbcvfx.client;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiVideoSettings;
import net.minecraft.client.resources.I18n;
import net.minecraftforge.client.event.GuiScreenEvent;
import org.darkoro.zerosmod.config.ClientVFXConfig;

/**
 * Adds a "Ki Attacks: VFX Replace / DBC" toggle button to Minecraft's Video Settings screen.
 * <p>
 * Uses Forge's {@link GuiScreenEvent} hooks rather than a mixin so it works identically on both vanilla
 * {@link GuiVideoSettings} and OptiFine's replaced Video Settings screen without overlapping any control.
 */
@SideOnly(Side.CLIENT)
public final class DbcVfxVideoSettingsGui {

    /** High button ID chosen to stay clear of vanilla and OptiFine Video Settings IDs. */
    public static final int BUTTON_ID = 74210;
    private static final int DONE_BUTTON_ID = 200;
    private static final int BUTTON_WIDTH = 150;
    private static final int BUTTON_HEIGHT = 20;

    @SubscribeEvent
    @SuppressWarnings("unchecked")
    public void onInitGui(GuiScreenEvent.InitGuiEvent.Post event) {
        if (!(event.gui instanceof GuiVideoSettings) || event.buttonList == null) {
            return;
        }
        List<GuiButton> buttons = (List<GuiButton>) event.buttonList;
        GuiButton done = null;
        for (GuiButton button : buttons) {
            if (button.id == BUTTON_ID) {
                button.displayString = buttonLabel();
                return;
            }
            if (button.id == DONE_BUTTON_ID) {
                done = button;
            }
        }

        int centerX = event.gui.width / 2;
        int y = done != null ? done.yPosition : event.gui.height - 27;
        if (done != null) {
            done.xPosition = centerX + 5;
            done.width = BUTTON_WIDTH;
        }
        buttons.add(new GuiButton(BUTTON_ID, centerX - 155, y, BUTTON_WIDTH, BUTTON_HEIGHT, buttonLabel()));
    }

    @SubscribeEvent
    public void onActionPerformed(GuiScreenEvent.ActionPerformedEvent.Pre event) {
        if (!(event.gui instanceof GuiVideoSettings) || event.button == null
            || event.button.id != BUTTON_ID || !event.button.enabled) {
            return;
        }
        event.button.func_146113_a(Minecraft.getMinecraft().getSoundHandler());
        ClientVFXConfig.toggleDbcVfxReplace();
        event.button.displayString = buttonLabel();
        event.setCanceled(true);
    }

    static String buttonLabel() {
        boolean vfx = ClientVFXConfig.isDbcVfxReplaceEnabled();
        String title = translate("options.zerosmod.ki_attacks", "Ki Attacks");
        String value = vfx
            ? translate("options.zerosmod.ki_attacks.vfx", "VFX Replace")
            : translate("options.zerosmod.ki_attacks.dbc", "DBC");
        return title + ": " + value;
    }

    private static String translate(String key, String fallback) {
        String text = I18n.format(key);
        return text == null || text.isEmpty() || text.equals(key) ? fallback : text;
    }
}
