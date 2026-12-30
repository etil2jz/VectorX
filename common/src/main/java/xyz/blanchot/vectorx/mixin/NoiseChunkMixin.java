package xyz.blanchot.vectorx.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.NoiseChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import xyz.blanchot.vectorx.VectorX;
import xyz.blanchot.vectorx.kernel.PerlinNoiseKernels;
import xyz.blanchot.vectorx.noise.ColumnNoise;
import xyz.blanchot.vectorx.noise.NoiseSlice;

@Mixin(NoiseChunk.class)
public abstract class NoiseChunkMixin implements NoiseSlice {

    @Shadow
    @Final
    private int cellCountY;

    @Shadow
    @Final
    int cellHeight;

    @Shadow
    long arrayInterpolationCounter;

    @Shadow
    int arrayIndex;

    @Unique
    private boolean vectorx$fillingSlice;

    @ModifyReturnValue(method = "wrapNew", at = @At("RETURN"))
    private DensityFunction vectorx$wrapNew(DensityFunction wrapped) {
        PerlinNoiseKernels kernels = VectorX.PERLIN_NOISE.active();
        // the scalar backend has nothing to gain from computing samples in advance
        return kernels == null || kernels.batchSize() == 1 ? wrapped : ColumnNoise.wrap(wrapped, this);
    }

    @Inject(method = "fillSlice", at = @At("HEAD"))
    private void vectorx$beforeFillSlice(CallbackInfo ci) {
        this.vectorx$fillingSlice = true;
    }

    @Inject(method = "fillSlice", at = @At("RETURN"))
    private void vectorx$afterFillSlice(CallbackInfo ci) {
        this.vectorx$fillingSlice = false;
    }

    // vanilla increments this counter for each column
    @Override
    public long vectorx$column() {
        return this.vectorx$fillingSlice ? this.arrayInterpolationCounter : NO_COLUMN;
    }

    @Override
    public int vectorx$sample() {
        return this.arrayIndex;
    }

    @Override
    public int vectorx$samplesPerColumn() {
        return this.cellCountY + 1;
    }

    @Override
    public int vectorx$sampleHeight() {
        return this.cellHeight;
    }
}
