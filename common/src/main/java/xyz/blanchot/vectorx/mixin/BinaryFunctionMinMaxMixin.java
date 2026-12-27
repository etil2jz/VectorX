package xyz.blanchot.vectorx.mixin;

import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.densityfunction.ScopedDensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.op.BinaryFunction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import xyz.blanchot.vectorx.VectorX;
import xyz.blanchot.vectorx.kernel.DensityBinaryKernels;
import xyz.blanchot.vectorx.kernel.DensityBinaryOp;

@Mixin(targets = {
        "net.minecraft.world.level.levelgen.densityfunction.op.BinaryFunction$MinSampler",
        "net.minecraft.world.level.levelgen.densityfunction.op.BinaryFunction$MaxSampler",
        "net.minecraft.world.level.levelgen.densityfunction.op.BinaryFunction$ConstMinSampler",
        "net.minecraft.world.level.levelgen.densityfunction.op.BinaryFunction$ConstMaxSampler"
})
public abstract class BinaryFunctionMinMaxMixin {

    @Unique
    private static boolean vectorx$twoBuffer(DensityBinaryKernels kernels, SamplerContext context, DensityBuffer outputBuffer, DensityVolume volume, DensitySampler left, DensitySampler right, DensityBinaryOp op) {
        left.sampleVolume(context, outputBuffer, volume);
        try (ScopedDensityBuffer rightBuffer = context.acquireBuffer(volume)) {
            right.sampleVolume(context, rightBuffer, volume);
            try {
                kernels.applyBuffer(vectorx$values(outputBuffer), vectorx$values(rightBuffer), outputBuffer.size(), op);
                return true;
            } catch (Throwable t) {
                VectorX.MIN_MAX.disable(t);
                return false;
            }
        }
    }

    @Unique
    private static boolean vectorx$constant(DensityBinaryKernels kernels, SamplerContext context, DensityBuffer outputBuffer, DensityVolume volume, DensitySampler left, float right, DensityBinaryOp op) {
        left.sampleVolume(context, outputBuffer, volume);
        try {
            kernels.applyConst(vectorx$values(outputBuffer), outputBuffer.size(), op, right);
            return true;
        } catch (Throwable t) {
            VectorX.MIN_MAX.disable(t);
            return false;
        }
    }

    @Unique
    private static float[] vectorx$values(DensityBuffer buffer) {
        return ((DensityBufferAccessor) buffer).vectorx$values();
    }

    @Inject(method = "sampleVolume", at = @At("HEAD"), cancellable = true)
    private void vectorx$sampleVolume(SamplerContext context, DensityBuffer outputBuffer, DensityVolume volume, CallbackInfo ci) {
        DensityBinaryKernels kernels = VectorX.MIN_MAX.active();
        if (kernels == null) {
            return;
        }
        Object self = this;
        boolean applied;
        if (self instanceof BinaryFunction.MinSampler min) {
            applied = vectorx$twoBuffer(kernels, context, outputBuffer, volume, min.left(), min.right(), DensityBinaryOp.MIN);
        } else if (self instanceof BinaryFunction.MaxSampler max) {
            applied = vectorx$twoBuffer(kernels, context, outputBuffer, volume, max.left(), max.right(), DensityBinaryOp.MAX);
        } else if (self instanceof BinaryFunction.ConstMinSampler min) {
            applied = vectorx$constant(kernels, context, outputBuffer, volume, min.left(), min.right(), DensityBinaryOp.MIN);
        } else if (self instanceof BinaryFunction.ConstMaxSampler max) {
            applied = vectorx$constant(kernels, context, outputBuffer, volume, max.left(), max.right(), DensityBinaryOp.MAX);
        } else {
            return;
        }
        if (applied) {
            ci.cancel();
        }
    }
}
