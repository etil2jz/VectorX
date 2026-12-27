package xyz.blanchot.vectorx.mixin;

import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.densityfunction.ScopedDensityBuffer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import xyz.blanchot.vectorx.VectorX;
import xyz.blanchot.vectorx.kernel.DensitySelectKernels;

@Mixin(targets = "net.minecraft.world.level.levelgen.densityfunction.op.RangeChoiceFunction$Sampler")
public abstract class RangeChoiceFunctionSamplerMixin {

    @Shadow
    @Final
    private DensitySampler input;

    @Shadow
    @Final
    private float minInclusive;

    @Shadow
    @Final
    private float maxExclusive;

    @Shadow
    @Final
    private DensitySampler whenInRange;

    @Shadow
    @Final
    private DensitySampler whenOutOfRange;

    @Unique
    private static float[] vectorx$values(DensityBuffer buffer) {
        return ((DensityBufferAccessor) buffer).vectorx$values();
    }

    @Inject(method = "sampleVolume", at = @At("HEAD"), cancellable = true)
    private void vectorx$sampleVolume(SamplerContext context, DensityBuffer outputBuffer, DensityVolume volume, CallbackInfo ci) {
        DensitySelectKernels kernels = VectorX.SELECT.active();
        if (kernels == null) {
            return;
        }
        try (ScopedDensityBuffer inputBuffer = context.acquireBuffer(volume)) {
            this.input.sampleVolume(context, inputBuffer, volume);

            // Like vanilla, only evaluate the branch that is used when the whole volume is on the same side of the range.
            boolean singleBranch;
            try {
                singleBranch = kernels.firstRangeChange(vectorx$values(inputBuffer), inputBuffer.size(), this.minInclusive, this.maxExclusive) == inputBuffer.size();
            } catch (Throwable t) {
                VectorX.SELECT.disable(t);
                return;
            }
            if (singleBranch) {
                float first = inputBuffer.get(0);
                DensitySampler branch = first >= this.minInclusive && first < this.maxExclusive ? this.whenInRange : this.whenOutOfRange;
                branch.sampleVolume(context, outputBuffer, volume);
                ci.cancel();
                return;
            }

            this.whenInRange.sampleVolume(context, outputBuffer, volume);
            try (ScopedDensityBuffer outOfRangeBuffer = context.acquireBuffer(volume)) {
                this.whenOutOfRange.sampleVolume(context, outOfRangeBuffer, volume);
                try {
                    kernels.rangeChoice(vectorx$values(outputBuffer), vectorx$values(inputBuffer), vectorx$values(outOfRangeBuffer), outputBuffer.size(), this.minInclusive, this.maxExclusive);
                } catch (Throwable t) {
                    VectorX.SELECT.disable(t);
                    return;
                }
            }
        }
        ci.cancel();
    }
}
