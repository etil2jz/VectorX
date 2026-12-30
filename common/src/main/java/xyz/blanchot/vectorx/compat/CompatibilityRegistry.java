package xyz.blanchot.vectorx.compat;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class CompatibilityRegistry {

    private final Map<String, List<String>> knownConflicts = new HashMap<>();

    public CompatibilityRegistry() {
        // compiles the density functions, noises included
        knownConflicts.put("c2me-opts-dfc", List.of("perlinNoise"));
        // NeoForge doesn't allow hyphens in mod ids
        knownConflicts.put("c2me_opts_dfc", List.of("perlinNoise"));
        // overwrites NoiseBasedAquifer.computeSubstance
        knownConflicts.put("c2me-opts-worldgen-vanilla", List.of("aquifer"));
        knownConflicts.put("c2me_opts_worldgen_vanilla", List.of("aquifer"));
        // replaces them with native code
        List<String> c2meNatives = List.of("perlinNoise", "aquifer", "biomeZoom", "biomeSearch");
        knownConflicts.put("c2me-opts-natives-math", c2meNatives);
        knownConflicts.put("c2me_opts_natives_math", c2meNatives);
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
