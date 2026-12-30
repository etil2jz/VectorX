package xyz.blanchot.vectorx.kernel;

public interface DensitySelectKernels {

    void lerp(float[] values, float[] first, float[] second, int length);

    void rangeChoiceConst(float[] values, int length, float minInclusive, float maxExclusive, float whenInRange, float whenOutOfRange);

    // First index on the other side of the range from input[0], or length if there is none.
    int firstRangeChange(float[] input, int length, float minInclusive, float maxExclusive);

    void rangeChoice(float[] values, float[] input, float[] whenOutOfRange, int length, float minInclusive, float maxExclusive);
}
