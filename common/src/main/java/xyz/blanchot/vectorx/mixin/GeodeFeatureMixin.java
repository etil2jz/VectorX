package xyz.blanchot.vectorx.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.datafixers.util.Pair;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.feature.GeodeFeature;
import net.minecraft.world.level.levelgen.feature.configurations.GeodeConfiguration;
import net.minecraft.world.level.levelgen.synth.NormalNoise;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import xyz.blanchot.vectorx.VectorX;
import xyz.blanchot.vectorx.geode.GeodeScan;

import java.util.List;

@Mixin(GeodeFeature.class)
public abstract class GeodeFeatureMixin {

    // centers is the method's first list, outerLayer its fifth double
    @WrapOperation(
            method = "place",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/core/BlockPos;betweenClosed(Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;)Ljava/lang/Iterable;"
            )
    )
    private Iterable<BlockPos> vectorx$betweenClosed(
            BlockPos from, BlockPos to, Operation<Iterable<BlockPos>> original,
            @Local(ordinal = 0) List<Pair<BlockPos, Integer>> centers, @Local GeodeConfiguration config, @Local NormalNoise noise, @Local(ordinal = 4) double outerLayer
    ) {
        GeodeScan scan = VectorX.GEODES.active();
        if (scan != null) {
            try {
                Iterable<BlockPos> blocks = scan.find(from, to, centers, noise, config.noiseMultiplier, outerLayer);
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
