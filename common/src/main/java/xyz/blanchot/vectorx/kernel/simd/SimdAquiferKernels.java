package xyz.blanchot.vectorx.kernel.simd;

import jdk.incubator.vector.IntVector;
import jdk.incubator.vector.VectorOperators;
import jdk.incubator.vector.VectorSpecies;
import xyz.blanchot.vectorx.kernel.AquiferKernels;
import xyz.blanchot.vectorx.kernel.SelfDescribing;

import java.util.Objects;

/** Handles one block per lane, so that the blocks of a slab go through the same candidates together. */
public final class SimdAquiferKernels implements AquiferKernels, SelfDescribing {

    public static final SimdAquiferKernels INSTANCE = new SimdAquiferKernels();

    /** At most 512 bits: {@link #STRIDE} is the widest vector that the output has room for. */
    private static final VectorSpecies<Integer> SPECIES =
            IntVector.SPECIES_PREFERRED.length() <= STRIDE ? IntVector.SPECIES_PREFERRED : IntVector.SPECIES_512;
    private static final IntVector LANE_OFFSETS = IntVector.zero(SPECIES).addIndex(1);

    private SimdAquiferKernels() {
    }

    @Override
    public void nearestCenters(int[] horizontalSqr, int[] centerY, int minBlockY, int[] output) {
        Objects.checkFromIndexSize(0, CENTERS, horizontalSqr.length);
        Objects.checkFromIndexSize(0, CENTERS, centerY.length);
        Objects.checkFromIndexSize(0, OUTPUT_LENGTH, output.length);

        for (int i = 0; i < BLOCKS; i += SPECIES.length()) {
            IntVector blockY = LANE_OFFSETS.add(minBlockY + i);
            IntVector nearest1 = IntVector.broadcast(SPECIES, Integer.MAX_VALUE);
            IntVector nearest2 = nearest1;
            IntVector nearest3 = nearest1;
            IntVector nearest4 = nearest1;
            for (int center = 0; center < CENTERS; center++) {
                IntVector dy = blockY.sub(centerY[center]);
                IntVector key = dy.mul(dy).lanewise(VectorOperators.LSHL, 4).add(AquiferKernels.key(horizontalSqr[center], center));
                IntVector pushed = nearest1.max(key);
                nearest1 = nearest1.min(key);
                key = nearest2.max(pushed);
                nearest2 = nearest2.min(pushed);
                pushed = nearest3.max(key);
                nearest3 = nearest3.min(key);
                nearest4 = nearest4.min(pushed);
            }
            nearest1.intoArray(output, i);
            nearest2.intoArray(output, STRIDE + i);
            nearest3.intoArray(output, 2 * STRIDE + i);
            nearest4.intoArray(output, 3 * STRIDE + i);
        }
    }

    @Override
    public String describe() {
        return "species=" + SPECIES;
    }
}
