package xyz.blanchot.vectorx.childjvm;

import xyz.blanchot.vectorx.VectorXConfig;
import xyz.blanchot.vectorx.diag.VectorXLog;
import xyz.blanchot.vectorx.dispatch.BiomeZoomDispatcher;
import xyz.blanchot.vectorx.kernel.BiomeZoomKernels;

public final class ChildJvmProbeMain {

    private ChildJvmProbeMain() {
    }

    public static void main(String[] args) {
        BiomeZoomDispatcher dispatcher = new BiomeZoomDispatcher(VectorXConfig.defaults(), VectorXLog.console());
        System.out.println("backend=" + (dispatcher.isVector() ? "vector" : "scalar"));

        // without offsets, the closest corner is the one a block is next to
        long[] closestCorners = new long[BiomeZoomKernels.OUTPUT_LENGTH];
        dispatcher.backend().closestCorners(new double[BiomeZoomKernels.OFFSETS_LENGTH], closestCorners);
        boolean correct = closestCorners[BiomeZoomKernels.index(0, 1, 0)] == 0
                && closestCorners[BiomeZoomKernels.index(3, 0, 0)] == 4
                && closestCorners[BiomeZoomKernels.index(1, 3, 3)] == 3;
        System.out.println("correct=" + correct);
    }
}
