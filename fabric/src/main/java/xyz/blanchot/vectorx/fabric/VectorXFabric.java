package xyz.blanchot.vectorx.fabric;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import xyz.blanchot.vectorx.VectorX;

public class VectorXFabric implements ModInitializer {

    @Override
    public void onInitialize() {
        VectorX.init(() -> FabricLoader.getInstance().getAllMods().stream().map(mod -> mod.getMetadata().getId()).toList());
    }
}
