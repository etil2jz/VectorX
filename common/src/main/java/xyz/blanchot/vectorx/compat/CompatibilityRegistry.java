package xyz.blanchot.vectorx.compat;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class CompatibilityRegistry {

    private final Map<String, List<String>> knownConflicts = new HashMap<>();

    public CompatibilityRegistry() {
        List<String> c2meDensityFunctionCompiler = List.of("densityFunctionMinMax", "densityFunctionSelect");
        knownConflicts.put("c2me-opts-dfc", c2meDensityFunctionCompiler);
        // NeoForge doesn't allow hyphens in mod ids
        knownConflicts.put("c2me_opts_dfc", c2meDensityFunctionCompiler);
        // overwrites addToVolume in both Perlin noise classes
        knownConflicts.put("c2me-opts-math", List.of("perlinNoise"));
        knownConflicts.put("c2me_opts_math", List.of("perlinNoise"));
        // overwrites NoiseBasedAquifer.computeSubstance
        knownConflicts.put("c2me-opts-worldgen-vanilla", List.of("aquifer"));
        knownConflicts.put("c2me_opts_worldgen_vanilla", List.of("aquifer"));
        // replaces the biome search with native code
        knownConflicts.put("c2me-opts-natives-math", List.of("biomeSearch"));
        knownConflicts.put("c2me_opts_natives_math", List.of("biomeSearch"));
        // has its own search trees, and wraps the material rules in its own type
        knownConflicts.put("terrablender", List.of("biomeSearch", "materialRules"));
    }

    public Optional<List<String>> conflictingKernels(String modId) {
        return Optional.ofNullable(knownConflicts.get(modId));
    }

    public Map<String, List<String>> knownConflicts() {
        return Collections.unmodifiableMap(knownConflicts);
    }
}
