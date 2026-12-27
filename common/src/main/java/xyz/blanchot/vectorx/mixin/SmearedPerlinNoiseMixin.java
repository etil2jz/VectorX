package xyz.blanchot.vectorx.mixin;

import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.synth.GradientNoise;
import net.minecraft.world.level.levelgen.synth.SmearedPerlinNoise;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import xyz.blanchot.vectorx.noise.PerlinNoiseVolume;

@SuppressWarnings("deprecation")
@Mixin(SmearedPerlinNoise.class)
public abstract class SmearedPerlinNoiseMixin {

    @Shadow
    @Final
    private double fudgeYScale;

    @Inject(method = "addToVolume", at = @At("HEAD"), cancellable = true)
    private void vectorx$addToVolume(DensityBuffer buffer, DensityVolume volume, double xzScale, double yScale, float amplitude, CallbackInfo ci) {
        if (PerlinNoiseVolume.tryAdd((GradientNoise) (Object) this, buffer, volume, xzScale, yScale, this.fudgeYScale, amplitude)) {
            ci.cancel();
        }
    }
}
