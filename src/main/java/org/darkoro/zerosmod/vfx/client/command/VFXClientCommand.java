package org.darkoro.zerosmod.vfx.client.command;

import org.darkoro.zerosmod.config.ClientVFXConfig;
import org.darkoro.zerosmod.vfx.client.VFXSettings;
import org.darkoro.zerosmod.vfx.client.render.pipeline.VFXPipeline;
import org.darkoro.zerosmod.vfx.client.vfx.VFXComponent;
import org.darkoro.zerosmod.vfx.client.vfx.VFXInstance;
import org.darkoro.zerosmod.vfx.client.vfx.VFXManager;
import org.darkoro.zerosmod.vfx.client.vfx.VFXRegistry;
import org.darkoro.zerosmod.vfx.client.vfx.component.EmitterComponent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.EnumChatFormatting;

import java.util.List;

/**
 * Client-side VFX commands (they run locally, so they also work on servers without permissions):
 * <pre>
 *   /zsvfx view normal|glow|distortion|coverage   composite debug view
 *   /zsvfx stats                                  instances, drawn components, live particles
 *   /zsvfx reload                                 re-reads config/zerosmod/vfx_client.cfg
 *   /zsvfx quality low|medium|high|ultra          level of detail for this session
 * </pre>
 */
@SideOnly(Side.CLIENT)
public class VFXClientCommand extends CommandBase {

    private static final String PREFIX = EnumChatFormatting.AQUA + "[VFX] ";
    private static final String[] VIEWS = {"normal", "glow", "distortion", "coverage"};

    @Override
    public String getCommandName() {
        return "zsvfx";
    }

    @Override
    public String getCommandUsage(ICommandSender sender) {
        return "/zsvfx <view|stats|reload|quality>";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 0;
    }

    @Override
    public boolean canCommandSenderUseCommand(ICommandSender sender) {
        return true;
    }

    @Override
    public void processCommand(ICommandSender sender, String[] args) {
        if (args.length == 0) {
            say(sender, EnumChatFormatting.YELLOW + getCommandUsage(sender));
            return;
        }
        String sub = args[0].toLowerCase();
        if (sub.equals("view")) {
            if (args.length < 2) {
                say(sender, PREFIX + "Views: normal, glow, distortion, coverage");
                return;
            }
            for (int i = 0; i < VIEWS.length; i++) {
                if (VIEWS[i].equalsIgnoreCase(args[1])) {
                    VFXSettings.debugView = i;
                    say(sender, PREFIX + "View: " + VIEWS[i]);
                    return;
                }
            }
            say(sender, EnumChatFormatting.RED + "Unknown view: " + args[1]);
        } else if (sub.equals("stats")) {
            List<VFXInstance> list = VFXManager.getInstance().getActiveInstances();
            int particles = 0, lingering = 0;
            for (VFXInstance inst : list) {
                if (inst.isLingering()) lingering++;
                for (VFXComponent c : inst.getComponents()) {
                    if (c instanceof EmitterComponent) particles += ((EmitterComponent) c).getParticleCount(inst);
                }
            }
            say(sender, PREFIX + "instances " + list.size() + " (lingering " + lingering
                + "), drawn components " + VFXPipeline.get().getDrawnLastFrame() + ", particles " + particles
                + ", quality " + VFXSettings.quality + ", known effects " + VFXRegistry.getRegisteredIds().size());
        } else if (sub.equals("reload")) {
            VFXSettings.Quality before = VFXSettings.quality;
            ClientVFXConfig.reload();
            if (VFXSettings.quality != before) VFXRegistry.recompileAll();
            say(sender, PREFIX + "Graphics settings reloaded from config/zerosmod/vfx_client.cfg.");
        } else if (sub.equals("quality") && args.length > 1) {
            VFXSettings.quality = VFXSettings.Quality.parse(args[1], VFXSettings.quality);
            VFXRegistry.recompileAll();
            say(sender, PREFIX + "Quality: " + VFXSettings.quality
                + " (this session; set it in vfx_client.cfg to keep it)");
        } else {
            say(sender, EnumChatFormatting.YELLOW + getCommandUsage(sender));
        }
    }

    @Override
    @SuppressWarnings("rawtypes")
    public List addTabCompletionOptions(ICommandSender sender, String[] args) {
        if (args.length == 1) return getListOfStringsMatchingLastWord(args, "view", "stats", "reload", "quality");
        if (args.length == 2 && args[0].equalsIgnoreCase("view")) return getListOfStringsMatchingLastWord(args, VIEWS);
        if (args.length == 2 && args[0].equalsIgnoreCase("quality")) {
            return getListOfStringsMatchingLastWord(args, "low", "medium", "high", "ultra");
        }
        return null;
    }

    private static void say(ICommandSender sender, String msg) {
        sender.addChatMessage(new ChatComponentText(msg));
    }
}
