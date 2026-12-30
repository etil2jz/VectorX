package xyz.blanchot.vectorx.kernel.scalar;

import xyz.blanchot.vectorx.kernel.AquiferKernels;
import xyz.blanchot.vectorx.kernel.SelfDescribing;

import java.util.Objects;

public final class ScalarAquiferKernels implements AquiferKernels, SelfDescribing {

    public static final ScalarAquiferKernels INSTANCE = new ScalarAquiferKernels();

    private ScalarAquiferKernels() {
    }

    @Override
    public void nearestCenters(int[] horizontalSqr, int[] centerY, int minBlockY, int[] output) {
        Objects.checkFromIndexSize(0, CENTERS, horizontalSqr.length);
        Objects.checkFromIndexSize(0, CENTERS, centerY.length);
        Objects.checkFromIndexSize(0, OUTPUT_LENGTH, output.length);

        for (int i = 0; i < BLOCKS; i++) {
            int blockY = minBlockY + i;
            int nearest1 = Integer.MAX_VALUE;
            int nearest2 = Integer.MAX_VALUE;
            int nearest3 = Integer.MAX_VALUE;
            // branchless insertion, the order is too random for branch prediction
            for (int center = 0; center < CENTERS; center++) {
                int dy = centerY[center] - blockY;
                int key = AquiferKernels.key(horizontalSqr[center] + dy * dy, center);
                int pushed = Math.max(nearest1, key);
                nearest1 = Math.min(nearest1, key);
                nearest3 = Math.min(nearest3, Math.max(nearest2, pushed));
                nearest2 = Math.min(nearest2, pushed);
            }
            output[i] = nearest1;
            output[STRIDE + i] = nearest2;
            output[2 * STRIDE + i] = nearest3;
        }
    }

    @Override
    public String describe() {
        return "scalar reference backend for the closest aquifer centers";
    }
}
