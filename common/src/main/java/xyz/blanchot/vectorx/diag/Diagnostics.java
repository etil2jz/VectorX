package xyz.blanchot.vectorx.diag;

import xyz.blanchot.vectorx.VectorXConfig;
import xyz.blanchot.vectorx.compat.CompatibilityRegistry;
import xyz.blanchot.vectorx.dispatch.KernelDispatcher;
import xyz.blanchot.vectorx.dispatch.VectorModuleProbe;
import xyz.blanchot.vectorx.kernel.SelfDescribing;

import java.util.List;

public final class Diagnostics {

    private Diagnostics() {
    }

    public static String oneLineSummary(List<KernelDispatcher> dispatchers) {
        int vectorCount = 0;
        for (KernelDispatcher dispatcher : dispatchers) {
            if (dispatcher.isVector()) {
                vectorCount++;
            }
        }
        return "VectorX ready: " + vectorCount + "/" + dispatchers.size() + " kernels on the vector backend";
    }

    public static String fullReport(VectorXConfig config, List<KernelDispatcher> dispatchers, ClassLoader loader, CompatibilityRegistry registry, List<String> loadedModIds) {
        StringBuilder sb = new StringBuilder();
        sb.append("VectorX diagnostics:\n");
        sb.append("  module in boot layer: ").append(VectorModuleProbe.isModuleInBootLayer()).append('\n');
        sb.append("  probe class resolvable via ").append(loader).append(": ").append(VectorModuleProbe.canResolveProbeClass(loader)).append('\n');
        sb.append("  architecture: ").append(System.getProperty("os.arch")).append('\n');
        sb.append("  selfTest enabled: ").append(config.selfTestEnabled()).append('\n');

        for (KernelDispatcher dispatcher : dispatchers) {
            appendKernelLine(sb, dispatcher.configKey(), dispatcher.isVector(), dispatcher.disableReason(), dispatcher.backend());
        }

        sb.append("  material rules: ").append(config.materialRulesEnabled() ? "optimized" : "vanilla").append('\n');
        sb.append("  geodes: ").append(config.geodesEnabled() ? "optimized" : "vanilla").append('\n');

        sb.append("  known compatibility entries: ").append(registry.knownConflicts().size()).append('\n');
        for (String modId : loadedModIds) {
            registry.conflictingKernels(modId).ifPresent(kernels -> sb.append("  potential conflict: mod ").append(modId).append(" is known to transform the ").append(String.join(", ", kernels)).append(kernels.size() == 1 ? " hook\n" : " hooks\n"));
        }

        return sb.toString();
    }

    private static void appendKernelLine(StringBuilder sb, String configKey, boolean vector, String disableReason, Object backend) {
        sb.append("  kernel ").append(configKey).append(": ").append(vector ? "vector" : backend == null ? "off" : "scalar");
        if (!vector) {
            sb.append(" (reason: ").append(disableReason).append(')');
        } else if (backend instanceof SelfDescribing sd) {
            sb.append(" [").append(sd.describe()).append(']');
        }
        sb.append('\n');
    }
}
