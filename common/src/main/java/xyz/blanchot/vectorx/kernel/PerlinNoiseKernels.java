package xyz.blanchot.vectorx.kernel;

public interface PerlinNoiseKernels {

    /**
     * Adds one octave of gradient noise to the first {@link PerlinGrid#size()} values, in vanilla's x, z, y order.
     * <p>
     * All or nothing: {@code values} is untouched if this throws, so that vanilla can still add the octave itself.
     *
     * @param perms the 256 entries of the permutation table
     */
    void addNoise(float[] values, byte[] perms, PerlinGrid grid, float amplitude);
}
