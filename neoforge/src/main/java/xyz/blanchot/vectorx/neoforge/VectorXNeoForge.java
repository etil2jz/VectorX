package xyz.blanchot.vectorx.neoforge;

import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforgespi.language.IModInfo;
import xyz.blanchot.vectorx.VectorX;

@Mod(VectorX.MOD_ID)
public class VectorXNeoForge {

    public VectorXNeoForge() {
        VectorX.init(() -> ModList.get().getMods().stream().map(IModInfo::getModId).toList());
    }
}
