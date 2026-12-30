package xyz.blanchot.vectorx.mixin;

import net.minecraft.world.level.levelgen.synth.ImprovedNoise;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import xyz.blanchot.vectorx.kernel.PerlinHashes;
import xyz.blanchot.vectorx.noise.HashedNoise;

@Mixin(ImprovedNoise.class)
public abstract class ImprovedNoiseMixin implements HashedNoise {

    @Shadow
    @Final
    private byte[] p;

    // Threads can compute it at the same time, they all find the same.
    @Unique
    private PerlinHashes vectorx$hashes;

    @Override
    public PerlinHashes vectorx$hashes() {
        PerlinHashes hashes = this.vectorx$hashes;
        if (hashes == null) {
            hashes = this.vectorx$hashes = new PerlinHashes(this.p);
        }
        return hashes;
    }
}
