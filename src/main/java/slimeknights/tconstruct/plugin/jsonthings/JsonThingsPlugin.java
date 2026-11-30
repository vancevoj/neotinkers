package slimeknights.tconstruct.plugin.jsonthings;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.loading.FMLEnvironment;

/** This plugin is referenced in the main class, so it may not directly access JSON Things classes. It may access classes that access them however */
public class JsonThingsPlugin {
  /** Called by mod constructor to register JsonThings things */
  public static void onConstruct(IEventBus modBus) {
    FlexBlockTypes.init();
    FlexItemTypes.init();
    FlexTiers.init();

    if (FMLEnvironment.dist == Dist.CLIENT) {
      PluginClient.init(modBus);
    }
  }
}
