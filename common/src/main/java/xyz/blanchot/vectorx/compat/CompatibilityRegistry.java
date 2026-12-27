package xyz.blanchot.vectorx.compat;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class CompatibilityRegistry {

    private final Map<String, List<String>> knownConflicts = new HashMap<>();

    public CompatibilityRegistry() {
        knownConflicts.put("lithium", List.of("packedStorageUnpack"));
        List<String> c2meDensityFunctionCompiler = List.of(
                "densityFunctionMap",
                "densityFunctionClamp",
                "densityFunctionMinMax",
                "densityFunctionSelect");
        knownConflicts.put("c2me-opts-dfc", c2meDensityFunctionCompiler);
        // Same module on NeoForge, which does not allow hyphens in mod ids.
        knownConflicts.put("c2me_opts_dfc", c2meDensityFunctionCompiler);
    }

    public Optional<List<String>> conflictingKernels(String modId) {
        return Optional.ofNullable(knownConflicts.get(modId));
    }

    public Map<String, List<String>> knownConflicts() {
        return Collections.unmodifiableMap(knownConflicts);
    }
}
