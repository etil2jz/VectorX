package xyz.blanchot.vectorx.mixin;

import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import xyz.blanchot.vectorx.VectorX;
import xyz.blanchot.vectorx.kernel.ClampKernels;

/**
 * Overrides the {@code fillArray} that {@code Clamp} inherits from {@code PureTransformer}. Implementing
 * {@link DensityFunction} is what lets Loom remap the added method to its intermediary name on Fabric.
 */
@Mixin(DensityFunctions.Clamp.class)
public abstract class DensityFunctionsClampMixin implements DensityFunction {

    @Shadow
    @Final
    private DensityFunction input;

    @Shadow
    @Final
    private double minValue;

    @Shadow
    @Final
    private double maxValue;

    @Shadow
    public abstract double transform(double value);

    @Override
    public void fillArray(double[] values, ContextProvider contextProvider) {
        this.input.fillArray(values, contextProvider);
        ClampKernels kernels = VectorX.CLAMP.active();
        if (kernels != null) {
            try {
                kernels.clampInPlace(values, this.minValue, this.maxValue);
                return;
            } catch (Throwable t) {
                VectorX.CLAMP.disable(t);
                // The kernel works in place and may have stopped halfway: start again from the input.
                this.input.fillArray(values, contextProvider);
            }
        }
        for (int i = 0; i < values.length; i++) {
            values[i] = this.transform(values[i]);
        }
    }
}
