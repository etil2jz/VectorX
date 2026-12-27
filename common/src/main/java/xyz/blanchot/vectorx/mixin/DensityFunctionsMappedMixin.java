package xyz.blanchot.vectorx.mixin;

import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import xyz.blanchot.vectorx.VectorX;
import xyz.blanchot.vectorx.kernel.DensityMapKernels;
import xyz.blanchot.vectorx.kernel.DensityMapOp;

/**
 * Overrides the {@code fillArray} that {@code Mapped} inherits from {@code PureTransformer}. Implementing
 * {@link DensityFunction} is what lets Loom remap the added method to its intermediary name on Fabric.
 */
@Mixin(DensityFunctions.Mapped.class)
public abstract class DensityFunctionsMappedMixin implements DensityFunction {

    @Shadow
    @Final
    private DensityFunctions.Mapped.Type type;

    @Shadow
    @Final
    private DensityFunction input;

    @Shadow
    public abstract double transform(double value);

    /**
     * @return the op to vectorize, or {@code null} for the branch-free ones, which C2 already handles well
     */
    @Unique
    private DensityMapOp vectorx$op() {
        if (this.type == DensityFunctions.Mapped.Type.SQUEEZE) {
            return DensityMapOp.SQUEEZE;
        }
        if (this.type == DensityFunctions.Mapped.Type.HALF_NEGATIVE) {
            return DensityMapOp.HALF_NEGATIVE;
        }
        if (this.type == DensityFunctions.Mapped.Type.QUARTER_NEGATIVE) {
            return DensityMapOp.QUARTER_NEGATIVE;
        }
        return null;
    }

    @Override
    public void fillArray(double[] values, ContextProvider contextProvider) {
        this.input.fillArray(values, contextProvider);
        DensityMapKernels kernels = VectorX.DENSITY_MAP.active();
        DensityMapOp op = vectorx$op();
        if (kernels != null && op != null) {
            try {
                kernels.apply(values, op);
                return;
            } catch (Throwable t) {
                VectorX.DENSITY_MAP.disable(t);
                // The kernel works in place and may have stopped halfway: start again from the input.
                this.input.fillArray(values, contextProvider);
            }
        }
        for (int i = 0; i < values.length; i++) {
            values[i] = this.transform(values[i]);
        }
    }
}
