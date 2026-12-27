package xyz.blanchot.vectorx.kernel;

public interface DensitySelectKernels {

    void lerp(float[] values, float[] first, float[] second, int length);

    void rangeChoiceConst(float[] values, int length, float minInclusive, float maxExclusive, float whenInRange, float whenOutOfRange);

    /**
     * @return the first index whose value is not on the same side of the range as {@code input[0]}, or {@code length} if
     * they all are, in which case a single branch of the choice has to be evaluated
     */
    int firstRangeChange(float[] input, int length, float minInclusive, float maxExclusive);

    void rangeChoice(float[] values, float[] input, float[] whenOutOfRange, int length, float minInclusive, float maxExclusive);
}
