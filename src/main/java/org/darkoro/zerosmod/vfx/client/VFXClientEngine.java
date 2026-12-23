package org.darkoro.zerosmod.vfx.client;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPostInitializationEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraftforge.client.ClientCommandHandler;
import net.minecraftforge.common.MinecraftForge;
import org.darkoro.zerosmod.vfx.VFXEngine;
import org.darkoro.zerosmod.vfx.client.command.VFXClientCommand;
import org.darkoro.zerosmod.vfx.client.debug.DevAutomation;
import org.darkoro.zerosmod.vfx.client.event.RenderEventHandler;
import org.darkoro.zerosmod.vfx.client.render.AnimeSketchManager;
import org.darkoro.zerosmod.vfx.client.render.MeshCache;
import org.darkoro.zerosmod.vfx.client.vfx.VFXBlueprint;
import org.darkoro.zerosmod.vfx.client.vfx.VFXInstance;
import org.darkoro.zerosmod.vfx.client.vfx.VFXManager;
import org.darkoro.zerosmod.vfx.client.vfx.VFXRegistry;
import org.darkoro.zerosmod.vfx.network.PacketVFX;
import org.darkoro.zerosmod.vfx.network.PacketVFXSchematicSync;
import org.darkoro.zerosmod.vfx.network.PacketVFXVirtualEntity;

/**
 * Client lifecycle of the VFX engine and the client side of its packets, called from {@code ClientProxy}.
 */
@SideOnly(Side.CLIENT)
public final class VFXClientEngine {

    private VFXClientEngine() {}

    public static void init(FMLInitializationEvent event) {
        // Java presets and mesh display lists
        VFXManager.getInstance().init();
        MeshCache.init();

        RenderEventHandler renderHandler = new RenderEventHandler();
        MinecraftForge.EVENT_BUS.register(renderHandler);
        FMLCommonHandler.instance().bus().register(renderHandler);

        ClientCommandHandler.instance.registerCommand(new VFXClientCommand());
        DevAutomation.installIfRequested();
    }

    /** All mods have registered their effects by now: compile the bundled set. */
    public static void postInit(FMLPostInitializationEvent event) {
        int count = VFXRegistry.loadBundled();
        VFXEngine.LOGGER.info("[VFX] Compiled " + count + " bundled effects on the client.");
    }

    public static void handleSchematicSync(PacketVFXSchematicSync message) {
        if (message.isReset()) {
            VFXRegistry.clearServerEffects();
            return;
        }
        VFXRegistry.applyServerEffect(message.getSchematicId(), message.getJsonSource());
        VFXEngine.LOGGER.debug("[VFX] Synced effect '" + message.getSchematicId() + "' from the server.");
    }

    public static void handleCommand(PacketVFX message) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.theWorld == null) return;

        switch (message.getAction()) {
            case PacketVFX.ACTION_SPAWN:
                VFXRegistry.spawn(message.getEffectId(), mc.theWorld,
                    message.getX(), message.getY(), message.getZ(), message.getScale());
                break;

            case PacketVFX.ACTION_ATTACH:
                Entity target = mc.theWorld.getEntityByID(message.getEntityId());
                if (target != null) {
                    VFXRegistry.attach(message.getEffectId(), target, message.getScale());
                }
                break;

            case PacketVFX.ACTION_DETACH:
                Entity detachTarget = mc.theWorld.getEntityByID(message.getEntityId());
                if (detachTarget != null) {
                    VFXManager.getInstance().removeAttachedTo(detachTarget);
                }
                break;

            case PacketVFX.ACTION_CLEAR:
                VFXManager.getInstance().clearAll();
                break;

            case PacketVFX.ACTION_SKETCH:
                int mode = (int) message.getScale();
                if (mode == -1) {
                    AnimeSketchManager.getInstance().toggle();
                } else if (mode == 0) {
                    AnimeSketchManager.getInstance().setActive(false);
                } else if (mode == 1) {
                    AnimeSketchManager.getInstance().setActive(true);
                } else {
                    AnimeSketchManager.getInstance().triggerBurst(mode);
                }
                break;

            default:
                break;
        }
    }

    public static void handleVirtualEntity(PacketVFXVirtualEntity message) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.theWorld == null) return;

        switch (message.getAction()) {
            case PacketVFXVirtualEntity.ACTION_SPAWN: {
                VFXBlueprint bp = VFXRegistry.get(message.getEffectId());
                if (bp == null) return;

                VFXInstance inst;
                if (message.getAttachedEntityId() != -1) {
                    Entity target = mc.theWorld.getEntityByID(message.getAttachedEntityId());
                    if (target != null) {
                        inst = new VFXInstance(bp, target);
                    } else {
                        inst = new VFXInstance(bp, mc.theWorld, message.getPosX(), message.getPosY(), message.getPosZ());
                    }
                    inst.setAttachedEntityId(message.getAttachedEntityId());
                    inst.setOffset(message.getOffsetX(), message.getOffsetY(), message.getOffsetZ());
                } else {
                    inst = new VFXInstance(bp, mc.theWorld, message.getPosX(), message.getPosY(), message.getPosZ());
                }

                inst.setVirtualId(message.getVirtualId());
                inst.setMotion(message.getMotionX(), message.getMotionY(), message.getMotionZ());
                inst.initRotation(message.getYaw(), message.getPitch(), message.getRoll());
                inst.setRotationVelocity(message.getRotYawVel(), message.getRotPitchVel(), message.getRotRollVel());
                inst.setScaleModifier(message.getScale());
                inst.setColorOverride(message.getColorOverride());
                inst.setAge(message.getAge());
                inst.setDurationOverride(message.getDuration());
                inst.setLoopOverride(message.isLoop());

                VFXManager.getInstance().registerVirtualInstance(message.getVirtualId(), inst);
                break;
            }

            case PacketVFXVirtualEntity.ACTION_UPDATE: {
                VFXInstance inst = VFXManager.getInstance().getVirtualInstance(message.getVirtualId());
                if (inst == null) return;
                int mask = message.getUpdateMask();
                if ((mask & PacketVFXVirtualEntity.FLAG_POS) != 0) {
                    inst.setPosition(message.getPosX(), message.getPosY(), message.getPosZ());
                }
                if ((mask & PacketVFXVirtualEntity.FLAG_MOTION) != 0) {
                    inst.setMotion(message.getMotionX(), message.getMotionY(), message.getMotionZ());
                }
                if ((mask & PacketVFXVirtualEntity.FLAG_ROT) != 0) {
                    inst.setRotation(message.getYaw(), message.getPitch(), message.getRoll());
                }
                if ((mask & PacketVFXVirtualEntity.FLAG_ROT_VEL) != 0) {
                    inst.setRotationVelocity(message.getRotYawVel(), message.getRotPitchVel(), message.getRotRollVel());
                }
                if ((mask & PacketVFXVirtualEntity.FLAG_SCALE) != 0) {
                    inst.setScaleModifier(message.getScale());
                }
                if ((mask & PacketVFXVirtualEntity.FLAG_COLOR) != 0) {
                    inst.setColorOverride(message.getColorOverride());
                }
                if ((mask & PacketVFXVirtualEntity.FLAG_ATTACH) != 0) {
                    inst.setAttachedEntityId(message.getAttachedEntityId());
                    inst.setOffset(message.getOffsetX(), message.getOffsetY(), message.getOffsetZ());
                    if (message.getAttachedEntityId() != -1) {
                        Entity target = mc.theWorld.getEntityByID(message.getAttachedEntityId());
                        if (target != null) {
                            inst.attachTo(target);
                            inst.setOffset(message.getOffsetX(), message.getOffsetY(), message.getOffsetZ());
                        }
                    } else {
                        inst.detach();
                    }
                }
                break;
            }

            case PacketVFXVirtualEntity.ACTION_DESPAWN:
                VFXManager.getInstance().removeVirtualInstance(message.getVirtualId());
                break;

            default:
                break;
        }
    }
}
