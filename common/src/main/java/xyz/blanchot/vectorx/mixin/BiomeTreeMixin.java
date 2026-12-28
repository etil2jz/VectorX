package xyz.blanchot.vectorx.mixin;

import net.minecraft.world.level.biome.Climate;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import xyz.blanchot.vectorx.VectorX;
import xyz.blanchot.vectorx.biome.BiomeTreeIndex;
import xyz.blanchot.vectorx.biome.BiomeTreeLeaf;
import xyz.blanchot.vectorx.kernel.BiomeSearchKernels;

@Mixin(targets = "net.minecraft.world.level.biome.Climate$RTree")
public abstract class BiomeTreeMixin {

    /** Vanilla starts from the previous result, which decides between leaves at the same distance: both share it. */
    @Shadow
    @Final
    private ThreadLocal<Object> lastResult;

    /** The {@code root} field, whose type is not accessible from here. */
    @Unique
    private Object vectorx$root;

    @Unique
    private BiomeTreeIndex vectorx$index;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void vectorx$init(@Coerce Object root, CallbackInfo ci) {
        this.vectorx$root = root;
    }

    @Inject(method = "search", at = @At("HEAD"), cancellable = true)
    private void vectorx$search(Climate.TargetPoint target, @Coerce Object distanceMetric, CallbackInfoReturnable<Object> cir) {
        BiomeSearchKernels kernels = VectorX.BIOME_SEARCH.active();
        if (kernels == null || distanceMetric != BiomeTreeIndex.vanillaMetric) {
            return;
        }
        BiomeTreeLeaf closest;
        try {
            BiomeTreeIndex index = this.vectorx$index;
            if (index == null) {
                index = this.vectorx$index = BiomeTreeIndex.of(this.vectorx$root);
            }
            if (!index.isUsable()) {
                return;
            }
            Object previous = this.lastResult.get();
            closest = index.closestLeaf(kernels, previous, target);
            if (closest == null) {
                return;
            }
            if (closest != previous) {
                this.lastResult.set(closest);
            }
        } catch (Throwable t) {
            // The previous result has not changed: the vanilla code finds the same biome as if it had always run.
            VectorX.BIOME_SEARCH.disable(t);
            return;
        }
        cir.setReturnValue(closest.vectorx$value());
    }
}
