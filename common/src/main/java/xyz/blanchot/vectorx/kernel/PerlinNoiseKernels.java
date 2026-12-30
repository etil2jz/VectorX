package xyz.blanchot.vectorx.kernel;

public interface PerlinNoiseKernels {

    // Adds amplitude * noise * factor to each of the column.paddedSize() values. Those past column.size() are garbage.
    // Two multipliers, because vanilla rounds between them.
    void addNoise(double[] values, PerlinHashes hashes, PerlinColumn column, double amplitude, double factor);

    // Number of samples that cost about the same as one.
    default int batchSize() {
        return 1;
    }

    // false if scalar is as fast on this CPU
    default boolean isWorthwhile() {
        return true;
    }
}
