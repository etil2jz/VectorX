package xyz.blanchot.vectorx.kernel;

public interface PerlinNoiseKernels {

    // Must leave values untouched if it throws, since vanilla then adds the octave itself.
    void addNoise(float[] values, byte[] perms, PerlinGrid grid, float amplitude);
}
