package xyz.blanchot.vectorx.kernel.simd;

import jdk.incubator.vector.FloatVector;
import jdk.incubator.vector.VectorOperators;
import jdk.incubator.vector.VectorSpecies;
import xyz.blanchot.vectorx.kernel.ClampKernels;
import xyz.blanchot.vectorx.kernel.SelfDescribing;
import xyz.blanchot.vectorx.kernel.scalar.ScalarClampKernels;

import java.util.Objects;

public final class SimdClampKernels implements ClampKernels, SelfDescribing {

    public static final SimdClampKernels INSTANCE = new SimdClampKernels();

    private static final VectorSpecies<Float> SPECIES = FloatVector.SPECIES_PREFERRED;

    private SimdClampKernels() {
    }

    @Override
    public void clampInPlace(float[] values, int length, float min, float max) {
        Objects.requireNonNull(values, "values");
        Objects.checkFromIndexSize(0, length, values.length);

        int bound = SPECIES.loopBound(length);
        int i = 0;
        if (min != 0.0F && max != 0.0F) {
            // Comparisons leave NaN alone, as Math.clamp does, but cannot tell signed zeros apart, which only matters when
            // a bound is zero. Measured about 3 times faster than the lane-wise min and max, which handle both cases.
            for (; i < bound; i += SPECIES.length()) {
                FloatVector v = FloatVector.fromArray(SPECIES, values, i);
                v.blend(min, v.compare(VectorOperators.LT, min)).blend(max, v.compare(VectorOperators.GT, max)).intoArray(values, i);
            }
        } else {
            for (; i < bound; i += SPECIES.length()) {
                FloatVector.fromArray(SPECIES, values, i).max(min).min(max).intoArray(values, i);
            }
        }
        for (; i < length; i++) {
            values[i] = ScalarClampKernels.transform(values[i], min, max);
        }
    }

    @Override
    public String describe() {
        return "species=" + SPECIES;
    }
}
