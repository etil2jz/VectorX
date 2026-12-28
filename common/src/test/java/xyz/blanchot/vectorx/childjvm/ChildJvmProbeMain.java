package xyz.blanchot.vectorx.childjvm;

import xyz.blanchot.vectorx.VectorXConfig;
import xyz.blanchot.vectorx.diag.VectorXLog;
import xyz.blanchot.vectorx.dispatch.MinMaxDispatcher;
import xyz.blanchot.vectorx.kernel.DensityBinaryKernels;
import xyz.blanchot.vectorx.kernel.DensityBinaryOp;

import java.util.Arrays;

public final class ChildJvmProbeMain {

    private ChildJvmProbeMain() {
    }

    static void main() {
        VectorXConfig config = VectorXConfig.defaults();
        MinMaxDispatcher dispatcher = new MinMaxDispatcher(config, VectorXLog.console());
        System.out.println("backend=" + (dispatcher.isVector() ? "vector" : "scalar"));

        DensityBinaryKernels kernels = dispatcher.backend();
        float[] values = {1.0F, 5.0F, -2.0F, 3.0F};
        kernels.applyConst(values, values.length, DensityBinaryOp.MIN, 3.0F);
        System.out.println("correct=" + Arrays.equals(new float[]{1.0F, 3.0F, -2.0F, 3.0F}, values));
    }
}
