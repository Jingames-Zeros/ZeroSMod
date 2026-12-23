package org.darkoro.zerosmod.mixin.loaders;

import cpw.mods.fml.common.FMLCommonHandler;
import com.gtnewhorizon.gtnhmixins.ILateMixinLoader;
import com.gtnewhorizon.gtnhmixins.LateMixin;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.launchwrapper.Launch;

@LateMixin
public final class ZeroSLateMixins implements ILateMixinLoader {

  @Override public String getMixinConfig() {
    return "mixins.zerosmod.late.json";
  }

  @Override public List<String> getMixins(Set<String> loadedMods) {
    List<String> mixins = new ArrayList<String>();
    if (loadedMods.contains("customnpcs")) {
      // Nashorn lives in the JDK extension loader, which LaunchClassLoader must delegate to.
      Launch.classLoader.addClassLoaderExclusion("jdk.nashorn.");
      if (FMLCommonHandler.instance().getSide().isClient()) {
        mixins.add("npc.MixinJSAutocompleteProviderDeduplication");
        mixins.add("npc.MixinJSTypeRegistryServerLibGlobals");
        mixins.add("npc.MixinScriptDocumentHelperTypes");
      }
      mixins.add("npc.MixinAbilityDamageSource");
      mixins.add("npc.MixinAbilityDomeScriptMethods");
      mixins.add("npc.MixinAbilityZoneDamageSource");
      mixins.add("npc.MixinEnergyExplosionDamageSource");
      mixins.add("npc.MixinEnergyPanelDamageSource");
      mixins.add("npc.MixinEnergyProjectileDamageSource");
      mixins.add("npc.MixinEnergySweeperDamageSource");
      mixins.add("npc.MixinEntityEnergyDomeMethods");
      mixins.add("npc.MixinPlayerDataScreenSize");
      mixins.add("npc.MixinResistancesAbilityDamage");
      mixins.add("npc.MixinScriptDamageSourceAbility");
      mixins.add("npc.MixinScriptEnergyDomeMethods");
      mixins.add("npc.MixinScriptPlayerScreenSize");
    }
    if (loadedMods.contains("jinryuujrmcore") && loadedMods.contains("jinryuudragonblockc")) {
      mixins.add("dbc.MixinEntityEnergyAtt");
      mixins.add("dbc.JRMCoreHMixins");
      mixins.add("dbc.JRMCoreMajinHairDataMixin");
      if (FMLCommonHandler.instance().getSide().isClient()) {
        mixins.add("dbc.client.JRMCoreHairEditorMixin");
        mixins.add("dbc.client.JRMCoreMajinHairColorMixin");
        mixins.add("dbc.client.JRMCoreHairEditorAccess");
        mixins.add("dbc.client.JRMCoreHairPreviewStateMixin");
        mixins.add("dbc.client.ModelBipedDBCHairHighlightMixin");
        mixins.add("dbc.client.MixinRenderEnergyAttackKi");
        mixins.add("dbc.client.DBCClientTickHandlerMixins");
        mixins.add("dbc.JRMCoreHCMixins");
      }
      if (loadedMods.contains("customnpcs")) {
        mixins.add("dbc.MixinEntityInstantTransmission");
        mixins.add("npc.AttributeItemUtilMixins");
        mixins.add("npc.AttributeAttackUtilMixins");
        mixins.add("npc.DBCUtilsMixins");
        mixins.add("npc.MixinScriptEntityKi");
        mixins.add("npc.MixinScriptEntityInstantTransmission");
        mixins.add("npc.MixinScriptLivingBaseKi");
        mixins.add("npc.MixinScriptPlayerInstantTransmission");
        if (FMLCommonHandler.instance().getSide().isClient()) {
          mixins.add("npc.MixinJSAutocompleteProviderHookSnippets");
          if (loadedMods.contains("npcdbc")) {
            mixins.add("npc.client.DBCHairStrandColorMixin");
            mixins.add("npc.client.GuiModelDBCHairTrailerMixin");
            mixins.add("npc.client.MixinTransformControllerTransformationEvents");
            mixins.add("npc.client.SubGuiFormHairTrailerMixin");
          }
        }
        if (loadedMods.contains("npcdbc")) {
          mixins.add("npc.MixinDBCAbilityExtenderDamageSource");
          mixins.add("npc.MixinDBCAPIKiAttackDestroyerColor");
          mixins.add("npc.MixinDBCEnergyExtenderDamageSource");
          mixins.add("npc.MixinKiAttackDestroyerColor");
          mixins.add("npc.MixinScriptDBCAddonAbsorption");
          mixins.add("npc.MixinScriptDBCAddonDestroyerColor");
          mixins.add("npc.MixinScriptDBCAddonHeat");
          mixins.add("npc.MixinScriptDBCPlayer");
          mixins.add("npc.MixinScriptPlayerTransformation");
          mixins.add("npc.MixinServerEventHandlerFormDrain");
          mixins.add("npc.MixinDBCDataStatsAbsorption");
        }
      }
    }
    return mixins;
  }
}
