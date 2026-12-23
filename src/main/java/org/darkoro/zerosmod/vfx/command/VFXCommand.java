package org.darkoro.zerosmod.vfx.command;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import org.darkoro.zerosmod.vfx.VFXEngine;
import org.darkoro.zerosmod.vfx.client.vfx.VFXDiagnostics;
import org.darkoro.zerosmod.vfx.network.PacketVFX;
import org.darkoro.zerosmod.vfx.network.VFXNetwork;
import org.darkoro.zerosmod.vfx.schematic.VFXSchematicRegistry;
import org.darkoro.zerosmod.vfx.server.ServerVFXInstance;
import org.darkoro.zerosmod.vfx.server.ServerVFXManager;

/**
 * The {@code /zsmod vfx ...} sub-commands: spawning and editing server-tracked effects, reloading the
 * effect set and reading the load diagnostics. Server-safe.
 */
public final class VFXCommand {

  public static final String USAGE = "/zsmod vfx <spawn|attach|detach|list|instances|kill|clear|reload|diag|"
      + "move|velocity|rot|rotvel|scale|sketch>";

  private static final String[] SUB_COMMANDS = {
      "spawn", "attach", "detach", "list", "instances", "kill", "clear", "reload", "diag",
      "move", "velocity", "rot", "rotvel", "scale", "sketch"};

  private static final String PREFIX = EnumChatFormatting.GOLD + "[VFX] ";

  private VFXCommand() {}

  public static void process(ICommandSender sender, String[] args) {
    if (args.length == 0) {
      throw new WrongUsageException(USAGE);
    }
    String[] rest = new String[args.length - 1];
    System.arraycopy(args, 1, rest, 0, rest.length);
    switch (args[0].toLowerCase()) {
      case "list":
        list(sender);
        break;
      case "reload":
        reload(sender);
        break;
      case "diag":
      case "diagnostics":
        diag(sender);
        break;
      case "instances":
        instances(sender);
        break;
      case "spawn":
        spawn(sender, rest);
        break;
      case "attach":
        attach(sender, rest);
        break;
      case "detach":
        detach(sender);
        break;
      case "kill":
        kill(sender, rest);
        break;
      case "clear":
        ServerVFXManager.getInstance().clearAll();
        VFXNetwork.CHANNEL.sendToAll(PacketVFX.clearAll());
        say(sender, EnumChatFormatting.GREEN + "All virtual and visual effects have been removed.");
        break;
      case "move":
        edit(sender, rest, 4, "/zsmod vfx move <id> <x> <y> <z>", "Position", (inst, v) ->
            inst.setPosition(v[0], v[1], v[2]));
        break;
      case "velocity":
        edit(sender, rest, 4, "/zsmod vfx velocity <id> <vx> <vy> <vz>", "Velocity", (inst, v) ->
            inst.setVelocity(v[0], v[1], v[2]));
        break;
      case "rot":
        edit(sender, rest, 3, "/zsmod vfx rot <id> <yaw> <pitch> [roll]", "Rotation", (inst, v) ->
            inst.setRotation((float) v[0], (float) v[1], (float) v[2]));
        break;
      case "rotvel":
        edit(sender, rest, 3, "/zsmod vfx rotvel <id> <dyaw> <dpitch> [droll]", "Rotation velocity", (inst, v) ->
            inst.setRotationVelocity((float) v[0], (float) v[1], (float) v[2]));
        break;
      case "scale":
        edit(sender, rest, 2, "/zsmod vfx scale <id> <scale>", "Scale", (inst, v) ->
            inst.setScale((float) v[0]));
        break;
      case "sketch":
        sketch(sender, rest);
        break;
      default:
        throw new WrongUsageException(USAGE);
    }
  }

  public static List<String> tabComplete(String[] args) {
    if (args.length == 1) {
      return CommandBase.getListOfStringsMatchingLastWord(args, SUB_COMMANDS);
    }
    if (args.length == 2) {
      String sub = args[0].toLowerCase();
      if (sub.equals("spawn") || sub.equals("attach")) {
        List<String> ids = VFXSchematicRegistry.getInstance().getIds();
        return CommandBase.getListOfStringsMatchingLastWord(args, ids.toArray(new String[0]));
      }
      if (sub.equals("sketch")) {
        return CommandBase.getListOfStringsMatchingLastWord(args, "on", "off", "toggle", "40", "80", "120");
      }
    }
    return Collections.emptyList();
  }

  private static void list(ICommandSender sender) {
    List<String> ids = VFXSchematicRegistry.getInstance().getIds();
    say(sender, "Effects (" + ids.size() + "): " + EnumChatFormatting.GREEN
        + (ids.isEmpty() ? "(none)" : String.join(", ", ids)));
  }

  private static void reload(ICommandSender sender) {
    VFXDiagnostics.clear();
    int loaded = VFXEngine.reload();
    say(sender, EnumChatFormatting.GREEN + "Reloaded " + EnumChatFormatting.YELLOW + loaded
        + EnumChatFormatting.GREEN + " effects (config/zerosmod/vfx/effects/ + bundled) and synced them to clients.");
    int issues = VFXDiagnostics.getIssues().size();
    if (issues > 0) {
      say(sender, EnumChatFormatting.YELLOW + "Found " + issues
          + " problems while loading. Use '/zsmod vfx diag' to view them.");
    }
  }

  private static void diag(ICommandSender sender) {
    List<String> issues = VFXDiagnostics.getIssues();
    if (issues.isEmpty()) {
      say(sender, EnumChatFormatting.GREEN + "No problems found while loading effects.");
      return;
    }
    say(sender, "Problems found (" + issues.size() + "):");
    int limit = Math.min(issues.size(), 10);
    for (int i = issues.size() - limit; i < issues.size(); i++) {
      String issue = issues.get(i);
      sender.addChatMessage(new ChatComponentText(
          (issue.startsWith("[ERROR]") ? EnumChatFormatting.RED : EnumChatFormatting.YELLOW) + issue));
    }
    if (issues.size() > 10) {
      sender.addChatMessage(new ChatComponentText(
          EnumChatFormatting.GRAY + "... " + (issues.size() - 10) + " more problems in the game log."));
    }
  }

  private static void instances(ICommandSender sender) {
    Collection<ServerVFXInstance> list = ServerVFXManager.getInstance().getAllInstances();
    say(sender, "Active server instances (" + list.size() + "):");
    for (ServerVFXInstance inst : list) {
      sender.addChatMessage(new ChatComponentText(
          EnumChatFormatting.AQUA + " #" + inst.getVirtualId() + " "
              + EnumChatFormatting.WHITE + "['" + inst.getEffectId() + "'] "
              + EnumChatFormatting.GRAY + String.format(Locale.ROOT, "pos: (%.1f, %.1f, %.1f) dim %d ",
              inst.getPosX(), inst.getPosY(), inst.getPosZ(), inst.getDimensionId())
              + EnumChatFormatting.YELLOW + "scale: " + inst.getScale() + " "
              + EnumChatFormatting.LIGHT_PURPLE + "tracked players: " + inst.getTrackedPlayers().size()));
    }
  }

  private static void spawn(ICommandSender sender, String[] args) {
    if (args.length < 1) {
      throw new WrongUsageException("/zsmod vfx spawn <effect> [scale] [vx vy vz] | "
          + "/zsmod vfx spawn <effect> <x> <y> <z> [scale] [vx vy vz]");
    }
    String effectId = args[0];
    double x;
    double y;
    double z;
    float scale = 1.0f;
    double vx = 0.0;
    double vy = 0.0;
    double vz = 0.0;

    boolean explicitCoords = args.length >= 4 && isCoordinate(args[1]) && isCoordinate(args[2])
        && isCoordinate(args[3]);
    if (explicitCoords) {
      double baseX = sender instanceof EntityPlayerMP ? ((EntityPlayerMP) sender).posX : sender.getPlayerCoordinates().posX;
      double baseY = sender instanceof EntityPlayerMP ? ((EntityPlayerMP) sender).posY : sender.getPlayerCoordinates().posY;
      double baseZ = sender instanceof EntityPlayerMP ? ((EntityPlayerMP) sender).posZ : sender.getPlayerCoordinates().posZ;
      try {
        x = parseCoord(baseX, args[1]);
        y = parseCoord(baseY, args[2]);
        z = parseCoord(baseZ, args[3]);
      } catch (NumberFormatException e) {
        throw new WrongUsageException("Invalid coordinates: " + args[1] + " " + args[2] + " " + args[3]);
      }
      if (args.length >= 5) {
        scale = parseFloat(args[4], 1.0f);
      }
      if (args.length >= 8) {
        vx = parseDouble(args[5]);
        vy = parseDouble(args[6]);
        vz = parseDouble(args[7]);
      }
    } else {
      if (args.length >= 2) {
        scale = parseFloat(args[1], 1.0f);
      }
      if (args.length >= 5) {
        vx = parseDouble(args[2]);
        vy = parseDouble(args[3]);
        vz = parseDouble(args[4]);
      }
      if (sender instanceof EntityPlayerMP) {
        EntityPlayerMP player = (EntityPlayerMP) sender;
        Vec3 look = player.getLookVec();
        double distance = Math.max(8.0, 3.5 * scale);
        x = player.posX + look.xCoord * distance;
        y = player.posY + player.getEyeHeight() + look.yCoord * distance;
        z = player.posZ + look.zCoord * distance;
      } else {
        x = sender.getPlayerCoordinates().posX;
        y = sender.getPlayerCoordinates().posY;
        z = sender.getPlayerCoordinates().posZ;
      }
    }

    if (!checkEffect(sender, effectId)) {
      return;
    }
    World world = sender instanceof EntityPlayerMP ? ((EntityPlayerMP) sender).worldObj : sender.getEntityWorld();
    ServerVFXInstance inst = ServerVFXManager.getInstance().spawn(world, x, y, z, effectId, scale);
    if (vx != 0.0 || vy != 0.0 || vz != 0.0) {
      inst.setMotion(vx, vy, vz);
    }
    say(sender, EnumChatFormatting.AQUA + "Spawned instance " + EnumChatFormatting.YELLOW + "#" + inst.getVirtualId()
        + EnumChatFormatting.AQUA + String.format(Locale.ROOT, " ('%s', pos: %.1f, %.1f, %.1f, scale: %s)", effectId, x, y, z, scale));
  }

  private static void attach(ICommandSender sender, String[] args) {
    if (args.length < 1) {
      throw new WrongUsageException("/zsmod vfx attach <effect> [scale]");
    }
    if (!(sender instanceof EntityPlayerMP)) {
      say(sender, EnumChatFormatting.RED + "This command can only be run by a player.");
      return;
    }
    String effectId = args[0];
    float scale = args.length >= 2 ? parseFloat(args[1], 1.0f) : 1.0f;
    if (!checkEffect(sender, effectId)) {
      return;
    }
    ServerVFXInstance inst = ServerVFXManager.getInstance().attach((EntityPlayerMP) sender, effectId, scale);
    say(sender, "Effect '" + effectId + "' attached (instance #" + inst.getVirtualId() + ")");
  }

  private static void detach(ICommandSender sender) {
    if (!(sender instanceof EntityPlayerMP)) {
      return;
    }
    EntityPlayerMP player = (EntityPlayerMP) sender;
    for (ServerVFXInstance inst : ServerVFXManager.getInstance().getAllInstances()) {
      if (inst.getAttachedEntity() == player) {
        inst.kill();
      }
    }
    VFXNetwork.CHANNEL.sendToAll(PacketVFX.detach(player.getEntityId()));
    say(sender, EnumChatFormatting.GREEN + "Effects removed from the player.");
  }

  private static void kill(ICommandSender sender, String[] args) {
    if (args.length < 1) {
      throw new WrongUsageException("/zsmod vfx kill <id>");
    }
    int id = parseId(args[0]);
    if (ServerVFXManager.getInstance().kill(id)) {
      say(sender, EnumChatFormatting.GREEN + "Instance #" + id + " ended.");
    } else {
      say(sender, EnumChatFormatting.RED + "No active instance with id #" + id);
    }
  }

  private interface Edit {
    void apply(ServerVFXInstance instance, double[] values);
  }

  /** Commands of the form {@code <id> <v1> [v2 [v3]]}; missing optional values are 0. */
  private static void edit(ICommandSender sender, String[] args, int required, String usage, String what, Edit edit) {
    if (args.length < required) {
      throw new WrongUsageException(usage);
    }
    int id = parseId(args[0]);
    double[] values = new double[3];
    for (int i = 1; i < args.length && i <= 3; i++) {
      values[i - 1] = parseDouble(args[i]);
    }
    ServerVFXInstance inst = ServerVFXManager.getInstance().getInstance(id);
    if (inst == null) {
      say(sender, EnumChatFormatting.RED + "Instance #" + id + " not found.");
      return;
    }
    edit.apply(inst, values);
    say(sender, EnumChatFormatting.AQUA + what + " of #" + id + " updated.");
  }

  private static void sketch(ICommandSender sender, String[] args) {
    int mode = -1;
    if (args.length >= 1) {
      String arg = args[0].toLowerCase();
      if (arg.equals("on") || arg.equals("true") || arg.equals("enable")) {
        mode = 1;
      } else if (arg.equals("off") || arg.equals("false") || arg.equals("disable")) {
        mode = 0;
      } else if (!arg.equals("toggle")) {
        try {
          mode = Integer.parseInt(arg);
        } catch (NumberFormatException ignored) {
          // keep toggle
        }
      }
    }
    VFXNetwork.CHANNEL.sendToAll(PacketVFX.sketch(mode));
    String status = mode == 1 ? "ENABLED (continuous)"
        : mode == 0 ? "DISABLED"
        : mode == -1 ? "TOGGLED"
        : "BURST (" + mode + " ticks / " + String.format(Locale.ROOT, "%.1f", mode / 20.0f) + "s)";
    say(sender, EnumChatFormatting.WHITE + "Anime sketch filter: " + EnumChatFormatting.YELLOW + status);
  }

  private static boolean checkEffect(ICommandSender sender, String effectId) {
    if (VFXSchematicRegistry.getInstance().has(effectId)) {
      return true;
    }
    say(sender, EnumChatFormatting.RED + "Effect '" + effectId + "' not found. Check "
        + "config/zerosmod/vfx/effects/ and run '/zsmod vfx reload', or see '/zsmod vfx list'.");
    return false;
  }

  private static void say(ICommandSender sender, String message) {
    sender.addChatMessage(new ChatComponentText(PREFIX + message));
  }

  private static int parseId(String arg) {
    try {
      return Integer.parseInt(arg);
    } catch (NumberFormatException e) {
      throw new WrongUsageException("Invalid instance id: " + arg);
    }
  }

  private static double parseDouble(String arg) {
    try {
      return Double.parseDouble(arg);
    } catch (NumberFormatException e) {
      throw new WrongUsageException("Invalid number: " + arg);
    }
  }

  private static float parseFloat(String arg, float def) {
    try {
      return Float.parseFloat(arg);
    } catch (NumberFormatException e) {
      return def;
    }
  }

  private static boolean isCoordinate(String s) {
    if (s == null || s.isEmpty()) {
      return false;
    }
    if (s.startsWith("~")) {
      return true;
    }
    try {
      Double.parseDouble(s);
      return true;
    } catch (NumberFormatException e) {
      return false;
    }
  }

  private static double parseCoord(double base, String arg) {
    if (arg.startsWith("~")) {
      return arg.length() == 1 ? base : base + Double.parseDouble(arg.substring(1));
    }
    return Double.parseDouble(arg);
  }
}
