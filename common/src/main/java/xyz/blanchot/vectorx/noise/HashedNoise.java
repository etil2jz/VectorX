package xyz.blanchot.vectorx.noise;

import net.minecraft.world.level.levelgen.synth.ImprovedNoise;
import xyz.blanchot.vectorx.kernel.PerlinHashes;

// Implemented by ImprovedNoise, to compute its hashes only once.
public interface HashedNoise {

    PerlinHashes vectorx$hashes();

    static PerlinHashes hashes(ImprovedNoise noise) {
        return (Object) noise instanceof HashedNoise hashed ? hashed.vectorx$hashes() : new PerlinHashes(noise.p);
    }
}
