package xyz.blanchot.vectorx.mixin;

import net.minecraft.world.level.levelgen.synth.GradientNoise;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(GradientNoise.class)
public interface GradientNoiseAccessor {

    @Invoker("wrap")
    static double vectorx$wrap(double x) {
        throw new AssertionError("replaced by Mixin");
    }

    @Accessor("perms")
    byte[] vectorx$perms();

    @Accessor("offsetX")
    double vectorx$offsetX();

    @Accessor("offsetY")
    double vectorx$offsetY();

    @Accessor("offsetZ")
    double vectorx$offsetZ();
}
