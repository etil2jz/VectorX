package xyz.blanchot.vectorx;

import me.fzzyhmstrs.fzzy_config.api.ConfigApiJava;
import me.fzzyhmstrs.fzzy_config.api.RegisterType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import xyz.blanchot.vectorx.compat.CompatibilityRegistry;
import xyz.blanchot.vectorx.config.VectorXFzzyConfig;
import xyz.blanchot.vectorx.diag.Diagnostics;
import xyz.blanchot.vectorx.diag.VectorXLog;
import xyz.blanchot.vectorx.dispatch.AquiferDispatcher;
import xyz.blanchot.vectorx.dispatch.BiomeSearchDispatcher;
import xyz.blanchot.vectorx.dispatch.BiomeZoomDispatcher;
import xyz.blanchot.vectorx.dispatch.CarverSkipDispatcher;
import xyz.blanchot.vectorx.dispatch.ClampDispatcher;
import xyz.blanchot.vectorx.dispatch.DensityMapDispatcher;
import xyz.blanchot.vectorx.dispatch.KernelDispatcher;
import xyz.blanchot.vectorx.dispatch.KernelHook;
import xyz.blanchot.vectorx.dispatch.MinMaxDispatcher;
import xyz.blanchot.vectorx.dispatch.PackedBitsDispatcher;
import xyz.blanchot.vectorx.dispatch.PerlinNoiseDispatcher;
import xyz.blanchot.vectorx.dispatch.SelectDispatcher;
import xyz.blanchot.vectorx.kernel.AquiferKernels;
import xyz.blanchot.vectorx.kernel.BiomeSearchKernels;
import xyz.blanchot.vectorx.kernel.BiomeZoomKernels;
import xyz.blanchot.vectorx.kernel.CarverSkipKernels;
import xyz.blanchot.vectorx.kernel.ClampKernels;
import xyz.blanchot.vectorx.kernel.DensityBinaryKernels;
import xyz.blanchot.vectorx.kernel.DensityMapKernels;
import xyz.blanchot.vectorx.kernel.DensitySelectKernels;
import xyz.blanchot.vectorx.kernel.PackedBitsKernels;
import xyz.blanchot.vectorx.kernel.PerlinNoiseKernels;

import java.util.List;
import java.util.function.Supplier;

public final class VectorX {

    public static final String MOD_ID = "vectorx";

    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private static final VectorXLog LOG = new Slf4jLog(LOGGER);

    public static final KernelHook<DensityMapKernels> DENSITY_MAP = new KernelHook<>(DensityMapDispatcher.CONFIG_KEY, LOG);
    public static final KernelHook<ClampKernels> CLAMP = new KernelHook<>(ClampDispatcher.CONFIG_KEY, LOG);
    public static final KernelHook<DensityBinaryKernels> MIN_MAX = new KernelHook<>(MinMaxDispatcher.CONFIG_KEY, LOG);
    public static final KernelHook<DensitySelectKernels> SELECT = new KernelHook<>(SelectDispatcher.CONFIG_KEY, LOG);
    public static final KernelHook<PackedBitsKernels> PACKED_BITS = new KernelHook<>(PackedBitsDispatcher.CONFIG_KEY, LOG);
    public static final KernelHook<CarverSkipKernels> CARVER_SKIP = new KernelHook<>(CarverSkipDispatcher.CONFIG_KEY, LOG);
    public static final KernelHook<PerlinNoiseKernels> PERLIN_NOISE = new KernelHook<>(PerlinNoiseDispatcher.CONFIG_KEY, LOG);
    public static final KernelHook<AquiferKernels> AQUIFER = new KernelHook<>(AquiferDispatcher.CONFIG_KEY, LOG);
    public static final KernelHook<BiomeZoomKernels> BIOME_ZOOM = new KernelHook<>(BiomeZoomDispatcher.CONFIG_KEY, LOG);
    public static final KernelHook<BiomeSearchKernels> BIOME_SEARCH = new KernelHook<>(BiomeSearchDispatcher.CONFIG_KEY, LOG);

    private VectorX() {
    }

    /**
     * Called once by the entry point of each loader.
     *
     * @param loadedModIds only queried when diagnostics are enabled
     */
    public static void init(Supplier<List<String>> loadedModIds) {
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

        PerlinNoiseDispatcher perlinNoiseDispatcher = new PerlinNoiseDispatcher(config, LOG);
        PERLIN_NOISE.activate(perlinNoiseDispatcher.backend());

        AquiferDispatcher aquiferDispatcher = new AquiferDispatcher(config, LOG);
        AQUIFER.activate(aquiferDispatcher.backend());

        BiomeZoomDispatcher biomeZoomDispatcher = new BiomeZoomDispatcher(config, LOG);
        BIOME_ZOOM.activate(biomeZoomDispatcher.backend());

        BiomeSearchDispatcher biomeSearchDispatcher = new BiomeSearchDispatcher(config, LOG);
        BIOME_SEARCH.activate(biomeSearchDispatcher.backend());

        List<KernelDispatcher> dispatchers = List.of(densityMapDispatcher, clampDispatcher, minMaxDispatcher, selectDispatcher, packedBitsDispatcher, carverSkipDispatcher, perlinNoiseDispatcher, aquiferDispatcher, biomeZoomDispatcher, biomeSearchDispatcher);

        LOGGER.info(Diagnostics.oneLineSummary(dispatchers));

        if (config.diagnosticsEnabled()) {
            LOGGER.info(Diagnostics.fullReport(config, dispatchers, VectorX.class.getClassLoader(), new CompatibilityRegistry(), loadedModIds.get()));
        }
    }
}
