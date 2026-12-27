package xyz.blanchot.vectorx.kernel;

public interface PackedBitsKernels {

    void unpack(long[] data, int bits, int size, int[] output);

    void pack(int[] values, int bits, int size, long[] output);

    /** Whether unpacking into a scratch array and then iterating beats vanilla's allocation-free {@code getAll} loop. */
    default boolean speedsUpGetAll(int bits) {
        return false;
    }
}
