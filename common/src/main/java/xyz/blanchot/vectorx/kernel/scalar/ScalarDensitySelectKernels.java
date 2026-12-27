package xyz.blanchot.vectorx.kernel.scalar;

import xyz.blanchot.vectorx.kernel.DensitySelectKernels;
import xyz.blanchot.vectorx.kernel.SelfDescribing;

import java.util.Objects;

public final class ScalarDensitySelectKernels implements DensitySelectKernels, SelfDescribing {

    public static final ScalarDensitySelectKernels INSTANCE = new ScalarDensitySelectKernels();

    private ScalarDensitySelectKernels() {
    }

    public static float mthLerp(float delta, float start, float end) {
        return start + delta * (end - start);
    }

    public static float lerpElement(float alpha, float first, float second) {
        if (alpha == 0.0F) {
            return first;
        } else if (alpha == 1.0F) {
            return second;
        } else {
            return mthLerp(alpha, first, second);
        }
    }

    public static float chooseConst(float input, float minInclusive, float maxExclusive, float whenInRange, float whenOutOfRange) {
        return input >= minInclusive && input < maxExclusive ? whenInRange : whenOutOfRange;
    }

    @Override
    public void lerp(float[] values, float[] first, float[] second, int length) {
        Objects.requireNonNull(values, "values");
        Objects.requireNonNull(first, "first");
        Objects.requireNonNull(second, "second");
        Objects.checkFromIndexSize(0, length, values.length);
        Objects.checkFromIndexSize(0, length, first.length);
        Objects.checkFromIndexSize(0, length, second.length);
        for (int i = 0; i < length; i++) {
            values[i] = lerpElement(values[i], first[i], second[i]);
        }
    }

    @Override
    public void rangeChoiceConst(float[] values, int length, float minInclusive, float maxExclusive, float whenInRange, float whenOutOfRange) {
        Objects.requireNonNull(values, "values");
        Objects.checkFromIndexSize(0, length, values.length);
        for (int i = 0; i < length; i++) {
            values[i] = chooseConst(values[i], minInclusive, maxExclusive, whenInRange, whenOutOfRange);
        }
    }

    public static boolean isInRange(float value, float minInclusive, float maxExclusive) {
        return value >= minInclusive && value < maxExclusive;
    }

    @Override
    public int firstRangeChange(float[] input, int length, float minInclusive, float maxExclusive) {
        Objects.requireNonNull(input, "input");
        Objects.checkFromIndexSize(0, length, input.length);
        if (length == 0) {
            return 0;
        }
        boolean first = isInRange(input[0], minInclusive, maxExclusive);
        int i = 1;
        while (i < length && isInRange(input[i], minInclusive, maxExclusive) == first) {
            i++;
        }
        return i;
    }

    @Override
    public void rangeChoice(float[] values, float[] input, float[] whenOutOfRange, int length, float minInclusive, float maxExclusive) {
        Objects.requireNonNull(values, "values");
        Objects.requireNonNull(input, "input");
        Objects.requireNonNull(whenOutOfRange, "whenOutOfRange");
        Objects.checkFromIndexSize(0, length, values.length);
        Objects.checkFromIndexSize(0, length, input.length);
        Objects.checkFromIndexSize(0, length, whenOutOfRange.length);
        for (int i = 0; i < length; i++) {
            float in = input[i];
            if (!(in >= minInclusive) || !(in < maxExclusive)) {
                values[i] = whenOutOfRange[i];
            }
        }
    }

    @Override
    public String describe() {
        return "scalar reference backend for density-function data-dependent selection";
    }
}
