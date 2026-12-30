package xyz.blanchot.vectorx.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.datafixers.util.Pair;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.feature.GeodeFeature;
import net.minecraft.world.level.levelgen.synth.Noise;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import xyz.blanchot.vectorx.VectorX;
import xyz.blanchot.vectorx.geode.GeodeScan;

import java.util.List;

@Mixin(GeodeFeature.class)
public abstract class GeodeFeatureMixin {

    @Shadow
    @Final
    private double noiseMultiplier;

    /**
     * @param centers    {@code points}, the first list of the method
     * @param outerCrust the fifth {@code double} of the method
     */
    @WrapOperation(
            method = "place",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/core/BlockPos;betweenClosed(Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;)Ljava/lang/Iterable;"
            )
    )
    private Iterable<BlockPos> vectorx$betweenClosed(
            BlockPos from, BlockPos to, Operation<Iterable<BlockPos>> original,
            @Local(ordinal = 0) List<Pair<BlockPos, Integer>> centers, @Local Noise noise, @Local(ordinal = 4) double outerCrust
    ) {
        GeodeScan scan = VectorX.GEODES.active();
        if (scan != null) {
            try {
                Iterable<BlockPos> blocks = scan.find(from, to, centers, noise, this.noiseMultiplier, outerCrust);
                if (blocks != null) {
                    return blocks;
                }
            } catch (Throwable t) {
                VectorX.GEODES.disable(t);
            }
        }
        return original.call(from, to);
    }
}
