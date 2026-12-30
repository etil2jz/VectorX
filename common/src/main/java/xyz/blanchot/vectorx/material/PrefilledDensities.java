package xyz.blanchot.vectorx.material;

import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;

/** Added to {@code MaterialRuleContext.PrefillableDensityGetter}. */
public interface PrefilledDensities {

    /** The densities of {@link #vectorx$volume}, or {@code null} if they have not been computed in advance. */
    DensityBuffer vectorx$buffer();

    DensityVolume vectorx$volume();
}
