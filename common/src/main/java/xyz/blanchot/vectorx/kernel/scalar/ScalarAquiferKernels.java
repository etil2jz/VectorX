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
            int nearest4 = Integer.MAX_VALUE;
            // Insertion without a branch: which center is closest is close to random, so the CPU would mispredict it.
            for (int center = 0; center < CENTERS; center++) {
                int dy = centerY[center] - blockY;
                int key = AquiferKernels.key(horizontalSqr[center] + dy * dy, center);
                int pushed = Math.max(nearest1, key);
                nearest1 = Math.min(nearest1, key);
                key = Math.max(nearest2, pushed);
                nearest2 = Math.min(nearest2, pushed);
                pushed = Math.max(nearest3, key);
                nearest3 = Math.min(nearest3, key);
                nearest4 = Math.min(nearest4, pushed);
            }
            output[i] = nearest1;
            output[STRIDE + i] = nearest2;
            output[2 * STRIDE + i] = nearest3;
            output[3 * STRIDE + i] = nearest4;
        }
    }

    @Override
    public String describe() {
        return "scalar reference backend for the closest aquifer centers";
    }
}
