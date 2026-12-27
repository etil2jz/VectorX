package xyz.blanchot.vectorx.mixin;

import net.minecraft.util.SimpleBitStorage;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import xyz.blanchot.vectorx.VectorX;
import xyz.blanchot.vectorx.kernel.PackedBitsKernels;

/**
 * The priority is above the default because Mixin rejects the whole class, {@code unpack} included, when it injects into
 * a method overwritten at the same priority, and Lithium overwrites {@code pack}.
 */
@Mixin(value = PalettedContainer.class, priority = 1100)
public abstract class PalettedContainerMixin {

    @Redirect(method = "unpack", at = @At(value = "NEW", target = "(II[I)Lnet/minecraft/util/SimpleBitStorage;"))
    private static SimpleBitStorage vectorx$redirectUnpack(int bits, int size, int[] values) {
        return vectorx$vectorizedConstruct(bits, size, values);
    }

    @Unique
    private static SimpleBitStorage vectorx$vectorizedConstruct(int bits, int size, int[] values) {
        PackedBitsKernels kernels = VectorX.PACKED_BITS.active();
        if (kernels == null) {
            return new SimpleBitStorage(bits, size, values);
        }
        try {
            int valuesPerLong = 64 / bits;
            int requiredLongs = (size + valuesPerLong - 1) / valuesPerLong;
            long[] packed = new long[requiredLongs];
            kernels.pack(values, bits, size, packed);
            return new SimpleBitStorage(bits, size, packed);
        } catch (Throwable t) {
            VectorX.PACKED_BITS.disable(t);
            return new SimpleBitStorage(bits, size, values);
        }
    }

    @Redirect(method = "pack", at = @At(value = "NEW", target = "(II[I)Lnet/minecraft/util/SimpleBitStorage;"))
    private SimpleBitStorage vectorx$redirectPack(int bits, int size, int[] values) {
        return vectorx$vectorizedConstruct(bits, size, values);
    }
}
