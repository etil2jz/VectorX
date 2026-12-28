package xyz.blanchot.vectorx.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.level.biome.Climate;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import xyz.blanchot.vectorx.biome.BiomeTreeIndex;

@Mixin(Climate.ParameterList.class)
public abstract class BiomeParameterListMixin {

    /** Only takes note of the metric, for {@link BiomeTreeMixin} to recognize it. */
    @WrapOperation(
            method = "findValueIndex(Lnet/minecraft/world/level/biome/Climate$TargetPoint;)Ljava/lang/Object;",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/level/biome/Climate$ParameterList;findValueIndex(Lnet/minecraft/world/level/biome/Climate$TargetPoint;Lnet/minecraft/world/level/biome/Climate$DistanceMetric;)Ljava/lang/Object;"
            )
    )
    private Object vectorx$findValueIndex(Climate.ParameterList<?> list, Climate.TargetPoint target, @Coerce Object metric, Operation<Object> original) {
        if (BiomeTreeIndex.vanillaMetric != metric) {
            BiomeTreeIndex.vanillaMetric = metric;
        }
        return original.call(list, target, metric);
    }
}
