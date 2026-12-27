package xyz.blanchot.vectorx;

import me.fzzyhmstrs.fzzy_config.api.ConfigApiJava;
import me.fzzyhmstrs.fzzy_config.api.RegisterType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import xyz.blanchot.vectorx.compat.CompatibilityRegistry;
import xyz.blanchot.vectorx.config.VectorXFzzyConfig;
import xyz.blanchot.vectorx.diag.Diagnostics;
import xyz.blanchot.vectorx.diag.VectorXLog;
import xyz.blanchot.vectorx.dispatch.CarverSkipDispatcher;
import xyz.blanchot.vectorx.dispatch.ClampDispatcher;
import xyz.blanchot.vectorx.dispatch.DensityMapDispatcher;
import xyz.blanchot.vectorx.dispatch.KernelDispatcher;
import xyz.blanchot.vectorx.dispatch.KernelHook;
import xyz.blanchot.vectorx.dispatch.MinMaxDispatcher;
import xyz.blanchot.vectorx.dispatch.PackedBitsDispatcher;
import xyz.blanchot.vectorx.dispatch.SelectDispatcher;
import xyz.blanchot.vectorx.kernel.CarverSkipKernels;
import xyz.blanchot.vectorx.kernel.ClampKernels;
import xyz.blanchot.vectorx.kernel.DensityBinaryKernels;
import xyz.blanchot.vectorx.kernel.DensityMapKernels;
import xyz.blanchot.vectorx.kernel.DensitySelectKernels;
import xyz.blanchot.vectorx.kernel.PackedBitsKernels;

import java.util.ArrayList;
import java.util.List;

public class VectorX implements ModInitializer {

    public static final String MOD_ID = "vectorx";

    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private static final VectorXLog LOG = new Slf4jLog(LOGGER);

    public static final KernelHook<DensityMapKernels> DENSITY_MAP = new KernelHook<>(DensityMapDispatcher.CONFIG_KEY, LOG);
    public static final KernelHook<ClampKernels> CLAMP = new KernelHook<>(ClampDispatcher.CONFIG_KEY, LOG);
    public static final KernelHook<DensityBinaryKernels> MIN_MAX = new KernelHook<>(MinMaxDispatcher.CONFIG_KEY, LOG);
    public static final KernelHook<DensitySelectKernels> SELECT = new KernelHook<>(SelectDispatcher.CONFIG_KEY, LOG);
    public static final KernelHook<PackedBitsKernels> PACKED_BITS = new KernelHook<>(PackedBitsDispatcher.CONFIG_KEY, LOG);
    public static final KernelHook<CarverSkipKernels> CARVER_SKIP = new KernelHook<>(CarverSkipDispatcher.CONFIG_KEY, LOG);

    @Override
    public void onInitialize() {
        VectorXFzzyConfig fzzyConfig = ConfigApiJava.registerAndLoadConfig(VectorXFzzyConfig::new, RegisterType.CLIENT);
        VectorXConfig config = fzzyConfig.toSnapshot();

        DensityMapDispatcher densityMapDispatcher = new DensityMapDispatcher(config, LOG);
        DENSITY_MAP.activate(densityMapDispatcher.backend());

        ClampDispatcher clampDispatcher = new ClampDispatcher(config, LOG);
        CLAMP.activate(clampDispatcher.backend());

        PackedBitsDispatcher packedBitsDispatcher = new PackedBitsDispatcher(config, LOG);
        PACKED_BITS.activate(packedBitsDispatcher.backend());

        CarverSkipDispatcher carverSkipDispatcher = new CarverSkipDispatcher(config, LOG);
        CARVER_SKIP.activate(carverSkipDispatcher.backend());

        MinMaxDispatcher minMaxDispatcher = new MinMaxDispatcher(config, LOG);
        MIN_MAX.activate(minMaxDispatcher.backend());

        SelectDispatcher selectDispatcher = new SelectDispatcher(config, LOG);
        SELECT.activate(selectDispatcher.backend());

        List<KernelDispatcher> dispatchers = List.of(densityMapDispatcher, clampDispatcher, minMaxDispatcher, selectDispatcher, packedBitsDispatcher, carverSkipDispatcher);

        LOGGER.info(Diagnostics.oneLineSummary(dispatchers));

        if (config.diagnosticsEnabled()) {
            List<String> loadedModIds = new ArrayList<>();
            for (ModContainer mod : FabricLoader.getInstance().getAllMods()) {
                loadedModIds.add(mod.getMetadata().getId());
            }
            LOGGER.info(Diagnostics.fullReport(config, dispatchers, VectorX.class.getClassLoader(), new CompatibilityRegistry(), loadedModIds));
        }
    }
}
