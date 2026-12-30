package xyz.blanchot.vectorx.mixin;

import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import xyz.blanchot.vectorx.material.PrefilledDensities;

@Mixin(targets = "net.minecraft.world.level.levelgen.material.MaterialRuleContext$PrefillableDensityGetter")
public abstract class PrefillableDensityGetterMixin implements PrefilledDensities {

    @Shadow
    @Final
    private DensityVolume prefillVolume;

    @Shadow
    private DensityBuffer prefillBuffer;

    @Override
    public DensityBuffer vectorx$buffer() {
        return this.prefillBuffer;
    }

    @Override
    public DensityVolume vectorx$volume() {
        return this.prefillVolume;
    }
}
