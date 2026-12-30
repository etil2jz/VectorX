package xyz.blanchot.vectorx.noise;

// Implemented by NoiseChunk, which computes terrain noises one column of cell corners at a time.
public interface NoiseSlice {

    // a different number for each column, or NO_COLUMN outside of them
    long NO_COLUMN = -1;

    long vectorx$column();

    // index of the current sample in its column
    int vectorx$sample();

    int vectorx$samplesPerColumn();

    // distance between two samples
    int vectorx$sampleHeight();
}
