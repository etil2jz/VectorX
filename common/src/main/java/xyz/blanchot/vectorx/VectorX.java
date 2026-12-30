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
import xyz.blanchot.vectorx.dispatch.KernelDispatcher;
import xyz.blanchot.vectorx.dispatch.KernelHook;
import xyz.blanchot.vectorx.dispatch.MinMaxDispatcher;
import xyz.blanchot.vectorx.dispatch.PerlinNoiseDispatcher;
import xyz.blanchot.vectorx.dispatch.SelectDispatcher;
import xyz.blanchot.vectorx.geode.GeodeBlocks;
import xyz.blanchot.vectorx.geode.GeodeScan;
import xyz.blanchot.vectorx.kernel.AquiferKernels;
import xyz.blanchot.vectorx.kernel.BiomeSearchKernels;
import xyz.blanchot.vectorx.kernel.BiomeZoomKernels;
import xyz.blanchot.vectorx.kernel.DensityBinaryKernels;
import xyz.blanchot.vectorx.kernel.DensitySelectKernels;
import xyz.blanchot.vectorx.kernel.PerlinNoiseKernels;
import xyz.blanchot.vectorx.material.RulePlan;
import xyz.blanchot.vectorx.material.RulePlanner;

import java.util.List;
import java.util.function.Supplier;

public final class VectorX {

    public static final String MOD_ID = "vectorx";

    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private static final VectorXLog LOG = new Slf4jLog(LOGGER);

    public static final KernelHook<DensityBinaryKernels> MIN_MAX = new KernelHook<>(MinMaxDispatcher.CONFIG_KEY, LOG);
    public static final KernelHook<DensitySelectKernels> SELECT = new KernelHook<>(SelectDispatcher.CONFIG_KEY, LOG);
    public static final KernelHook<PerlinNoiseKernels> PERLIN_NOISE = new KernelHook<>(PerlinNoiseDispatcher.CONFIG_KEY, LOG);
    public static final KernelHook<AquiferKernels> AQUIFER = new KernelHook<>(AquiferDispatcher.CONFIG_KEY, LOG);
    public static final KernelHook<BiomeZoomKernels> BIOME_ZOOM = new KernelHook<>(BiomeZoomDispatcher.CONFIG_KEY, LOG);
    public static final KernelHook<BiomeSearchKernels> BIOME_SEARCH = new KernelHook<>(BiomeSearchDispatcher.CONFIG_KEY, LOG);
    public static final KernelHook<RulePlanner> MATERIAL_RULES = new KernelHook<>(RulePlanner.CONFIG_KEY, LOG);
    public static final KernelHook<GeodeScan> GEODES = new KernelHook<>(GeodeScan.CONFIG_KEY, LOG);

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

        if (config.materialRulesEnabled()) {
            MATERIAL_RULES.activate(RulePlan::of);
        }
        if (config.geodesEnabled()) {
            GEODES.activate(GeodeBlocks::find);
        }

        List<KernelDispatcher> dispatchers = List.of(minMaxDispatcher, selectDispatcher, perlinNoiseDispatcher, aquiferDispatcher, biomeZoomDispatcher, biomeSearchDispatcher);

        LOGGER.info(Diagnostics.oneLineSummary(dispatchers));

        if (config.diagnosticsEnabled()) {
            LOGGER.info(Diagnostics.fullReport(config, dispatchers, VectorX.class.getClassLoader(), new CompatibilityRegistry(), loadedModIds.get()));
        }
    }
}
