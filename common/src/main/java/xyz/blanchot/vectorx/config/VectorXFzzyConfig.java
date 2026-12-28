package xyz.blanchot.vectorx.config;

import me.fzzyhmstrs.fzzy_config.annotations.Action;
import me.fzzyhmstrs.fzzy_config.annotations.Comment;
import me.fzzyhmstrs.fzzy_config.annotations.RequiresAction;
import me.fzzyhmstrs.fzzy_config.config.Config;
import me.fzzyhmstrs.fzzy_config.validation.misc.ValidatedBoolean;
import me.fzzyhmstrs.fzzy_config.validation.misc.ValidatedEnum;
import net.minecraft.resources.Identifier;
import xyz.blanchot.vectorx.VectorX;
import xyz.blanchot.vectorx.VectorXConfig;
import xyz.blanchot.vectorx.VectorXConfig.KernelMode;
import xyz.blanchot.vectorx.dispatch.AquiferDispatcher;
import xyz.blanchot.vectorx.dispatch.BiomeSearchDispatcher;
import xyz.blanchot.vectorx.dispatch.BiomeZoomDispatcher;
import xyz.blanchot.vectorx.dispatch.CarverSkipDispatcher;
import xyz.blanchot.vectorx.dispatch.ClampDispatcher;
import xyz.blanchot.vectorx.dispatch.DensityMapDispatcher;
import xyz.blanchot.vectorx.dispatch.MinMaxDispatcher;
import xyz.blanchot.vectorx.dispatch.PackedBitsDispatcher;
import xyz.blanchot.vectorx.dispatch.PerlinNoiseDispatcher;
import xyz.blanchot.vectorx.dispatch.SelectDispatcher;

import java.util.LinkedHashMap;
import java.util.Map;

public class VectorXFzzyConfig extends Config {

    @Comment("Force every kernel to the scalar backend, regardless of the settings below (except off). Overridden at runtime by the vectorized.forceScalar system property.")
    @RequiresAction(action = Action.RESTART)
    public ValidatedBoolean backendForcedScalar = new ValidatedBoolean(false);
    @Comment("Backend for DensityFunctions.Mapped. auto = vector if it loads and passes its self-test, scalar fallback otherwise; scalar = force scalar; off = disable the hook and run vanilla code.")
    @RequiresAction(action = Action.RESTART)
    public ValidatedEnum<KernelMode> densityFunctionMap = new ValidatedEnum<>(KernelMode.AUTO, ValidatedEnum.WidgetType.POPUP);
    @Comment("Backend for DensityFunctions.Clamp. Same auto/scalar/off semantics as densityFunctionMap.")
    @RequiresAction(action = Action.RESTART)
    public ValidatedEnum<KernelMode> densityFunctionClamp = new ValidatedEnum<>(KernelMode.AUTO, ValidatedEnum.WidgetType.POPUP);
    @Comment("Backend for BinaryFunction's min/max conditional writes. Only min and max are hooked: add/mul/sub/div are branch-free and measured slower under SIMD than the loop C2 already auto-vectorizes. Same auto/scalar/off semantics as densityFunctionMap.")
    @RequiresAction(action = Action.RESTART)
    public ValidatedEnum<KernelMode> densityFunctionMinMax = new ValidatedEnum<>(KernelMode.AUTO, ValidatedEnum.WidgetType.POPUP);
    @Comment("Backend for LerpFunction and RangeChoiceFunction, whose per-element branches C2 cannot auto-vectorize. Same auto/scalar/off semantics as densityFunctionMap.")
    @RequiresAction(action = Action.RESTART)
    public ValidatedEnum<KernelMode> densityFunctionSelect = new ValidatedEnum<>(KernelMode.AUTO, ValidatedEnum.WidgetType.POPUP);
    @Comment("Backend for SimpleBitStorage/PalettedContainer unpacking. Same auto/scalar/off semantics as densityFunctionMap.")
    @RequiresAction(action = Action.RESTART)
    public ValidatedEnum<KernelMode> packedStorageUnpack = new ValidatedEnum<>(KernelMode.AUTO, ValidatedEnum.WidgetType.POPUP);
    @Comment("Backend for CanyonWorldCarver's ellipsoid skip test during cave/canyon generation. Same auto/scalar/off semantics as densityFunctionMap.")
    @RequiresAction(action = Action.RESTART)
    public ValidatedEnum<KernelMode> canyonCarverSkip = new ValidatedEnum<>(KernelMode.AUTO, ValidatedEnum.WidgetType.POPUP);
    @Comment("Backend for PerlinNoise and SmearedPerlinNoise volumes, the noise that terrain density functions are built on. Same auto/scalar/off semantics as densityFunctionMap.")
    @RequiresAction(action = Action.RESTART)
    public ValidatedEnum<KernelMode> perlinNoise = new ValidatedEnum<>(KernelMode.AUTO, ValidatedEnum.WidgetType.POPUP);
    @Comment("Backend for the search of the closest aquifer centers, which decides where underground water and lava go. Same auto/scalar/off semantics as densityFunctionMap.")
    @RequiresAction(action = Action.RESTART)
    public ValidatedEnum<KernelMode> aquifer = new ValidatedEnum<>(KernelMode.AUTO, ValidatedEnum.WidgetType.POPUP);
    @Comment("Backend for CachedChunkBiomeResolver, which picks the biome of each block near a biome border. Same auto/scalar/off semantics as densityFunctionMap.")
    @RequiresAction(action = Action.RESTART)
    public ValidatedEnum<KernelMode> biomeZoom = new ValidatedEnum<>(KernelMode.AUTO, ValidatedEnum.WidgetType.POPUP);
    @Comment("Backend for the search tree that turns the climate of a position into a biome. Same auto/scalar/off semantics as densityFunctionMap.")
    @RequiresAction(action = Action.RESTART)
    public ValidatedEnum<KernelMode> biomeSearch = new ValidatedEnum<>(KernelMode.AUTO, ValidatedEnum.WidgetType.POPUP);
    @Comment("Run the scalar-vs-vector differential self-test at startup before trusting a kernel's vector backend. Leave this on unless you have a specific reason not to.")
    @RequiresAction(action = Action.RESTART)
    public ValidatedBoolean selfTest = new ValidatedBoolean(true);
    @Comment("Log a full diagnostics block at startup (module resolution, per-kernel backend and fallback reason, known mod conflicts). Takes effect immediately.")
    public ValidatedBoolean diagnostics = new ValidatedBoolean(false);

    public VectorXFzzyConfig() {
        super(Identifier.fromNamespaceAndPath(VectorX.MOD_ID, "config"));
    }

    public VectorXConfig toSnapshot() {
        Map<String, KernelMode> modes = new LinkedHashMap<>();
        modes.put(DensityMapDispatcher.CONFIG_KEY, densityFunctionMap.get());
        modes.put(ClampDispatcher.CONFIG_KEY, densityFunctionClamp.get());
        modes.put(MinMaxDispatcher.CONFIG_KEY, densityFunctionMinMax.get());
        modes.put(SelectDispatcher.CONFIG_KEY, densityFunctionSelect.get());
        modes.put(PackedBitsDispatcher.CONFIG_KEY, packedStorageUnpack.get());
        modes.put(CarverSkipDispatcher.CONFIG_KEY, canyonCarverSkip.get());
        modes.put(PerlinNoiseDispatcher.CONFIG_KEY, perlinNoise.get());
        modes.put(AquiferDispatcher.CONFIG_KEY, aquifer.get());
        modes.put(BiomeZoomDispatcher.CONFIG_KEY, biomeZoom.get());
        modes.put(BiomeSearchDispatcher.CONFIG_KEY, biomeSearch.get());
        return VectorXConfig.of(backendForcedScalar.get(), selfTest.get(), diagnostics.get(), modes);
    }
}
