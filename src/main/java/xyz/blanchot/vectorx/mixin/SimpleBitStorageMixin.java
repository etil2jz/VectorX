package xyz.blanchot.vectorx.mixin;

import net.minecraft.util.SimpleBitStorage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import xyz.blanchot.vectorx.VectorX;
import xyz.blanchot.vectorx.kernel.PackedBitsKernels;

import java.util.function.IntConsumer;

@Mixin(SimpleBitStorage.class)
public abstract class SimpleBitStorageMixin {

    @Shadow
    @Final
    private long[] data;

    @Shadow
    @Final
    private int bits;

    @Shadow
    @Final
    private int size;

    @Inject(method = "unpack", at = @At("HEAD"), cancellable = true)
    private void vectorx$unpack(int[] output, CallbackInfo ci) {
        PackedBitsKernels kernels = VectorX.PACKED_BITS.active();
        if (kernels == null) {
            return;
        }
        try {
            kernels.unpack(this.data, this.bits, this.size, output);
        } catch (Throwable t) {
            VectorX.PACKED_BITS.disable(t);
            return;
        }
        ci.cancel();
    }

    @Inject(method = "getAll", at = @At("HEAD"), cancellable = true)
    private void vectorx$getAll(IntConsumer output, CallbackInfo ci) {
        PackedBitsKernels kernels = VectorX.PACKED_BITS.active();
        if (kernels == null) {
            return;
        }
        int[] scratch;
        try {
            if (!kernels.speedsUpGetAll(this.bits)) {
                return;
            }
            scratch = new int[this.size];
            kernels.unpack(this.data, this.bits, this.size, scratch);
        } catch (Throwable t) {
            VectorX.PACKED_BITS.disable(t);
            return;
        }
        // Outside the try: falling back to vanilla once the consumer has run would feed it the same values twice.
        for (int value : scratch) {
            output.accept(value);
        }
        ci.cancel();
    }
}
