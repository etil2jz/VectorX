package xyz.blanchot.vectorx.material;

import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;

public interface PrefilledDensities {

    // null if not computed in advance
    DensityBuffer vectorx$buffer();

    DensityVolume vectorx$volume();
}
