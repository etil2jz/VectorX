<div align="center">

# VectorX

**Conservative optimizations using the Java Vector API to vectorize specific Minecraft hot paths, with a mandatory
scalar fallback.**

[![Build](https://github.com/etil2jz/VectorX/actions/workflows/build.yml/badge.svg)](https://github.com/etil2jz/VectorX/actions/workflows/build.yml)
[![License: LGPL-3.0-only](https://img.shields.io/badge/license-LGPL--3.0--only-blue.svg)](LICENSE)
[![Modrinth](https://img.shields.io/badge/download-Modrinth-00AF5C)](https://modrinth.com/mod/vectorx)
[![Minecraft](https://img.shields.io/badge/Minecraft-26.4.1-green)](https://fabricmc.net/)
[![Fabric](https://img.shields.io/badge/mod%20loader-Fabric-dbd0b4)](https://fabricmc.net/)
[![NeoForge](https://img.shields.io/badge/mod%20loader-NeoForge-d7742f)](https://neoforged.net/)

</div>

---

VectorX rewrites a small, carefully chosen set of Minecraft's hottest array loops using the
[Java Vector API](https://openjdk.org/jeps/508) (`jdk.incubator.vector`), so that a single CPU instruction processes 4,
8 or 16 values at once instead of one — SSE, AVX2, AVX-512, or NEON, whichever your CPU and JDK actually provide.

Unlike most SIMD experiments, **every vectorized kernel here ships with a scalar twin**, and the mod will permanently fall back to
that twin the moment anything is off at startup: no Vector API module, an unexpected CPU, or a failed correctness check.
If a kernel throws at runtime, its hook is switched off and Mojang's own code takes over. **Vanilla behaviour is the
floor, never the risk.**

> VectorX is a **world generation and chunk I/O** optimization. It reduces CPU time on the server
> thread (and on singleplayer's integrated server); it is not an FPS/renderer mod, and it does not
> replace Lithium, Sodium or FerriteCore — it complements them.

## Features

VectorX ships **ten kernels**, each independently toggleable and independently resolved at startup:

| Kernel                 | Vanilla target                           | What it does                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                     |
|------------------------|------------------------------------------|--------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `densityFunctionMap`   | `UnaryFunction$SqueezeSampler` / `$LeakyReLUSampler` | Vectorizes the element-wise transforms used during noise/terrain generation. Only `squeeze`, `half_negative` and `quarter_negative` are routed to SIMD — the remaining ops are already branch-free and measured no real gain, so they are deliberately left on vanilla. Since 26.3 compiles each `UnaryFunction.Type` down to its own sampler record, targeting exactly those two classes *is* the op filter; the reflective `Mapped.type()` lookup 26.2 required is gone.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                      |
| `densityFunctionClamp` | `ClampFunction$Sampler`                  | Vectorizes the clamp applied over a whole density buffer, using lane-wise comparisons and blends (about 3x faster than scalar, measured on Java 25), or `min`/`max` when a bound is zero. Follows `Math.clamp`, which 26.4 uses in place of `Mth.clamp`: the two differ on signed zeros.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                            |
| `densityFunctionMinMax` | `BinaryFunction$MinSampler` / `$MaxSampler` / `$ConstMinSampler` / `$ConstMaxSampler` | Vectorizes `min`/`max`, which vanilla writes as a *conditional store* (`if (candidate < current) current = candidate`) rather than `Math.min`. That branch depends on the data, so C2 cannot auto-vectorize it; a lane mask plus `blend` measured **41x-97x** net of the benchmark's copy floor at whole-chunk buffer sizes. The other four `BinaryFunction` ops (`add`, `sub`, `mul`, `div`) are deliberately **not** hooked: they are branch-free, C2 already auto-vectorizes them, and the explicit vector path measured 0.74x-0.89x of scalar — a loss. |
| `densityFunctionSelect` | `LerpFunction$Sampler`, `RangeChoiceFunction$Sampler` / `$ConstSampler` | Vectorizes the two remaining data-dependent selects. `lerp`'s per-element three-way branch measured **6.9x-8.4x**; `range_choice`'s conditional store measured **42x** for the three-buffer form and **79x** for the fully-constant one, the largest margin in the project. Like vanilla since 26.4, the three-buffer form only evaluates one branch when the whole volume is on the same side of the range. `lerp`'s `alpha == 0` / `alpha == 1` special cases are reproduced rather than folded away: they are semantic, since `first + 1.0F * (second - first)` is not `second` for every pair of floats. |
| `packedStorageUnpack`  | `SimpleBitStorage` / `PalettedContainer` | Vectorizes both directions of palette bit-packing — `long[]` → `int[]` unpacking and `int[]` → `long[]` packing — hit on every chunk save and every chunk load. Also covers `SimpleBitStorage.getAll(IntConsumer)`, reached from `PalettedContainer.count()` (the block/fluid count recompute done for every chunk section on chunk load) and `PalettedContainer.getAll(Consumer)` (e.g. the biome-decoration possible-biomes scan), by unpacking through the same kernel into a scratch array and dispatching from it in order. This only applies on the vector backend, for 5 to 8, 15, 16 and 32 bits: vanilla handles the other widths, including the common 4-bit sections, where the scratch array costs more than it saves.                                                                                                                                                                                                                                                                                                                                                                                                                 |
| `canyonCarverSkip`     | `CanyonWorldCarver` (via `WorldCarver`)  | Vectorizes the inner `worldY` sweep of `WorldCarver.carveEllipsoid`'s ellipsoid-membership test (a `public static` method on the `WorldCarver` interface since 26.3), for canyon carving only — bulk-computes the `>= 1.0` skip decision for a whole vertical column instead of one `shouldSkip` call per block. `CaveWorldCarver` is deliberately not covered (its skip test closes over `floorLevel`, an RNG-derived local from two call frames up that can't be reached without either fragile reflection or reimplementing the RNG-heavy tunnel loop, which risks silently desyncing generated terrain from vanilla for a given seed — a correctness bug the fail-open below can't catch, since it wouldn't throw). The surrounding bounds/traversal logic is a faithful reimplementation of `carveEllipsoid` itself, kept in a plain, Mixin-free class (`CanyonCarveGeometry`) so it can be differentially tested against an independent transliteration of the real method, in-process, without a running game. |
| `perlinNoise`          | `PerlinNoise` / `SmearedPerlinNoise` (`addToVolume`) | Vectorizes the gradient noise that terrain density functions are built on: 19% of the CPU time of terrain generation before this kernel. The y axis is computed once per volume instead of once per column, the 8 corner gradients of a cell are packed into a single `int`, and each lane looks up its own. One octave over the usual 5x49x5 volume measured **4.5x-5.8x** faster than vanilla with AVX-512. Over the whole terrain step (biomes, noise, carvers, blocks), that is **12% less CPU time** with AVX-512 and 10% with AVX2, for bit-identical blocks. The scalar backend is also faster than vanilla here (8% over the same step), so this kernel helps even without the JVM flag. Columns of fewer than 4 samples are left to vanilla. |
| `aquifer`              | `Aquifer$NoiseBasedAquifer` (`computeSubstance`) | Vectorizes the search for the 4 aquifer centers closest to a block, which decides where underground water and lava go. Vanilla compares 12 candidates per block with branches that the CPU cannot predict, although 12 blocks on top of each other share the same candidates: the kernel handles them together, one block per lane, and reproduces the order in which vanilla keeps centers at the same distance. The search measured **27x** faster than vanilla with AVX-512. Over the whole terrain step (biomes, noise, carvers, blocks) of the overworld, that is **11% less CPU time** with AVX-512, 10% with AVX2 and 9% with 128-bit vectors, on top of `perlinNoise`, for bit-identical blocks and fluid updates. The scalar backend saves 5%, even without the JVM flag. No effect in the nether, which has no aquifers. The random placement of the centers is left to vanilla. |
| `biomeZoom`            | `CachedChunkBiomeResolver` (`fillWithQuery`) | Vectorizes the choice of the biome of each block near a biome border. Biomes are generated every 4 blocks, and a block takes the one of the closest of the 8 samples around it, once each has been moved by a random offset. Vanilla computes and compares 8 distances per block, although the 64 blocks of a cell share the same 8 samples: the kernel handles the cell at once, with vanilla's rounding. One cell measured **13x** faster than a transliteration of the vanilla code with AVX-512, and 6x with AVX2. Over the whole terrain step (biomes, noise, carvers, blocks) of the overworld, that is about **5% less CPU time** with both, on top of `perlinNoise` and `aquifer`, for identical biomes. The scalar backend saves 3%, even without the JVM flag; it is also the one used on CPUs with 128-bit vectors, where 2 `double` lanes are slower than scalar code. |
| `biomeSearch`          | `Climate$RTree` (`search`)               | Vectorizes the search for the biome whose climate is the closest to the one of a position, which takes most of the time of biome generation. Vanilla walks a tree of 7,595 overworld entries and computes one distance at a time, over 7 axes, through objects scattered in memory: the kernel stores the tree in flat arrays and compares a position with all the children of a node at once, one child per lane. A search of the game measured **4x** faster than a transliteration of the vanilla code with AVX-512, and 3x with AVX2. Biome generation takes **64% less CPU time** with AVX-512 and 57% with AVX2: over the whole terrain step (biomes, noise, carvers, blocks) of the overworld, that is about **6% less CPU time** with both, on top of the other kernels, for identical biomes. The scalar backend saves 3%, even without the JVM flag, by testing first the axes that rule out the most biomes; it is also the one used on CPUs with 128-bit vectors, where the vector one is no faster. It starts from the same previous result as vanilla, since this decides between biomes at the same distance. The nether, which only has 5 biomes, is left to vanilla. |

Minecraft 26.3 rewrote the density-function pipeline: `PureTransformer.fillArray(double[], ContextProvider)` is gone,
replaced by a compiled-sampler tree (`DensitySampler.sampleVolume(SamplerContext, DensityBuffer, DensityVolume)`), and
the whole pipeline moved from `double` to `float` — so VectorX's density kernels are `float`-based, which also doubles
the lane count per vector. The two density hooks inject at the head of `sampleVolume` and cancel on success, so on any
failure the real, unmodified Mojang method body runs. Kernels are handed the buffer's backing `float[]` directly and
are always bounded by `DensityBuffer.size()`, never `values.length`: a pooled `ScopedDensityBuffer` comes from an arena
whose capacity is larger, and the slots past `size()` belong to the pool. `perlinNoise` *adds* to its buffer, so it only
writes there once the whole octave is computed: if it fails, vanilla does not add the same noise twice.

## Safety model

This is the part that matters more than the speedup.

1. **Startup differential self-test.** Before a vector backend is trusted, it is run side by side with its scalar twin
   over generated inputs (including edge cases and non-multiple-of-lane-width lengths). A single mismatch demotes that
   kernel to scalar for the rest of the session.
2. **Runtime fail-open.** Every Mixin wraps its kernel call in `try`/`catch (Throwable)`. On the first failure it logs the
   error once, disables that kernel's hook for the rest of the session, and runs Mojang's own code instead. Exceptions
   thrown by Minecraft or another mod are not swallowed: they propagate exactly as they would in vanilla.
3. **No hard Mixin requirements.** `vectorx.mixins.json` uses `"required": false` and
   `defaultRequire: 0`, so a Minecraft update or a conflicting mod that moves the targeted code makes VectorX inert, not
   crash-prone.
4. **No static reference to the incubator module.** Module detection goes through
   `VectorModuleProbe`, which never names a `jdk.incubator.vector` class statically. The mod loads and runs correctly on
   a JVM where the module is entirely absent.
5. **Informational compatibility registry, never automatic.** Known interactions with other mods are listed for
   diagnostics only; VectorX never silently disables another mod's behaviour.

Resolution order per kernel, evaluated once at startup (first match wins):

```
config mode = off            →  hook disabled, vanilla code runs
vectorized.forceScalar=true  →  scalar
config backendForcedScalar   →  scalar
jdk.incubator.vector absent  →  scalar
SIMD class fails to link     →  scalar
config mode = scalar         →  scalar
self-test fails              →  scalar
otherwise                    →  vector
```

## Requirements

|              | Fabric | NeoForge |
|--------------|--------|----------|
| Minecraft    | 26.4.1 | 26.4.1 |
| Mod loader   | Fabric Loader ≥ 0.20.1 | NeoForge ≥ 26.4.1.7-beta |
| Java         | **25 or newer** | **25 or newer** |
| Dependencies | [Fzzy Config](https://modrinth.com/mod/fzzy-config) ≥ 0.7.7, [Fabric Language Kotlin](https://modrinth.com/mod/fabric-language-kotlin) | [Fzzy Config](https://modrinth.com/mod/fzzy-config) ≥ 0.7.7, [KotlinLangForge](https://modrinth.com/mod/kotlin-lang-forge) |
| Side         | Client and server | Client and server |

Each loader has its own jar: `vectorx-fabric-*.jar` or `vectorx-neoforge-*.jar`. Both contain the same kernels and Mixins.

VectorX itself does not use Fabric API, but Fzzy Config requires it on this version.

### ⚠️ Required JVM flag

The Vector API is still an **incubating** module, so the JVM will not expose it unless you ask:

```
--add-modules=jdk.incubator.vector
```

Add it to your JVM arguments (launcher profile, `user_jvm_args.txt`, or your server start script). **Without this flag
VectorX still loads and works perfectly — it just runs every kernel on the scalar backend, where only `perlinNoise`,
`aquifer`, `biomeZoom` and `biomeSearch` are faster than vanilla.** The startup log tells you which one you got:

```
[vectorx] VectorX ready: 10/10 kernels on the vector backend
```

If that line says `0/10`, the flag is missing. `8/10` is normal on a CPU with 128-bit vectors, such as most ARM ones:
`biomeZoom` and `biomeSearch` then pick the scalar backend, which is at least as fast (measured on x86). Enable `diagnostics` in the config for the full report, including the
exact reason each kernel fell back and the vector width actually selected.

## Configuration

VectorX uses [Fzzy Config](https://modrinth.com/mod/fzzy-config): edit the generated TOML file under `config/`, or open
the settings screen in-game via
[Mod Menu](https://modrinth.com/mod/modmenu) on Fabric, or the built-in mod list on NeoForge.

| Option                 | Default | Effect                                                                                                                                |
|------------------------|---------|---------------------------------------------------------------------------------------------------------------------------------------|
| `backendForcedScalar`  | `false` | Forces every kernel to scalar, regardless of the settings below, except those set to `off`.                                           |
| `densityFunctionMap`   | `auto`  | `auto` = vector if it loads and passes its self-test, scalar otherwise · `scalar` = force scalar · `off` = disable the hook entirely. |
| `densityFunctionClamp` | `auto`  | Same `auto` / `scalar` / `off` semantics.                                                                                             |
| `densityFunctionMinMax` | `auto`  | Same `auto` / `scalar` / `off` semantics.                                                                                             |
| `densityFunctionSelect` | `auto`  | Same `auto` / `scalar` / `off` semantics.                                                                                             |
| `packedStorageUnpack`  | `auto`  | Same `auto` / `scalar` / `off` semantics.                                                                                             |
| `canyonCarverSkip`     | `auto`  | Same `auto` / `scalar` / `off` semantics.                                                                                             |
| `perlinNoise`          | `auto`  | Same `auto` / `scalar` / `off` semantics.                                                                                             |
| `aquifer`              | `auto`  | Same `auto` / `scalar` / `off` semantics.                                                                                             |
| `biomeZoom`            | `auto`  | Same `auto` / `scalar` / `off` semantics.                                                                                             |
| `biomeSearch`          | `auto`  | Same `auto` / `scalar` / `off` semantics.                                                                                             |
| `selfTest`             | `true`  | Runs the scalar-vs-vector differential check at startup before trusting a vector backend. Leave this on.                              |
| `diagnostics`          | `false` | Logs a full startup report: module resolution, per-kernel backend, fallback reason, vector species, and known mod interactions.       |

Every option except `diagnostics` requires a **restart**: backends are resolved once when
the mod is loaded and cached in static fields.

The config is deliberately **not** synced from server to client — it is a per-machine performance setting, not gameplay
data.

### System property

```
-Dvectorized.forceScalar=true
```

Overrides everything except `off` and pins all kernels to scalar. Useful for A/B testing, or as a zero-config kill switch
when you can't reach the config file (e.g. on a hosted server panel).

## Compatibility

| Mod                                        | Status                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                              |
|--------------------------------------------|-------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| **Lithium**                                | Compatible. Lithium `@Overwrite`s `PalettedContainer.pack()` with a fused implementation that never calls `SimpleBitStorage.unpack()`, so VectorX's hook is simply **inert** there — not broken. The chunk-*load* path is untouched by Lithium and always benefits. Lithium's `mixin.util.block_tracking` (on by default) only `@ModifyArg`/`@Inject`s the `CountConsumer` passed into `PalettedContainer.count()` and its own `accept()` callback — it never touches `SimpleBitStorage`, so VectorX's `getAll` hook has no conflict either. Lithium's mixin source tree also contains no path or class touching `WorldCarver`/`CanyonWorldCarver` — it doesn't modify world carving at all, so `canyonCarverSkip` has no conflict. Re-checked against the `develop` branch for 26.3: its `chunk/serialization/SimpleBitStorageMixin` only *adds* a `lithium$compact` method and touches neither `unpack` nor `getAll`. The released 0.27.1 build was also run alongside VectorX on NeoForge 26.4.1: every VectorX Mixin still applies. |
| **Sodium / Iris / rendering mods**         | Unaffected — VectorX touches no rendering code.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                     |
| **C2ME**                                   | Partially inert, not broken — and far more inert than the Lithium case above. C2ME's `c2me-opts-dfc` module (Density Function Compiler, config key `vanillaWorldGenOptimizations.useDensityFunctionCompiler`, **default `true`**) compiles density functions to JVM bytecode and swaps the results in from `MixinNoiseConfig#postCreate` (`@Inject` at `<init>` RETURN), replacing the entire `NoiseRouter` — `temperature`, `vegetation`, `continents`, `erosion`, `depth`, `ridges`, `preliminary_surface_level`, **`final_density`** — plus the `AquiferSampler.Config` noises, the ore-vein samplers and the biome `MultiNoiseSampler`, once per `NoiseConfig`. Its `McToAst` frontend walks vanilla's `ClampDensityFunction` and `UnaryOperationDensityFunction` (Yarn names for the same `op.ClampFunction` / `op.UnaryFunction` records VectorX hooks) through `registerExactMatch`, reading them with plain record accessors (`min()`, `max()`, `input()`, `type()`). **In 26.3 this bypass happens one level earlier than it did in 26.2**: C2ME folds the `DensityFunction` node itself into its own AST before `compileSampler` ever runs, so the `ClampFunction$Sampler` / `UnaryFunction$*Sampler` classes VectorX injects into are never even constructed for a compiled router — the same "hook present but unreachable" failure mode as Lithium's `PalettedContainer.pack()` overwrite, just spanning nearly the whole density-function surface instead of one path. C2ME's `UnaryOperation` switch matches vanilla 26.3's `UnaryFunction.Type` member-for-member (`ABS, SQUARE, CUBE, SQRT, HALF_NEGATIVE, QUARTER_NEGATIVE, RECIPROCAL, NEGATE, SQUEEZE, LOG, SIGN`), so nothing is delegated back to vanilla for these two types. Net effect: all four density kernels (`densityFunctionMap`, `densityFunctionClamp`, `densityFunctionMinMax`, `densityFunctionSelect`) have no effect while C2ME's DFC is active (its default). `canyonCarverSkip` and `packedStorageUnpack` are unaffected — `c2me-opts-dfc`'s mixin set (`MixinChunkNoiseSampler*`, `MixinNoiseRouter`, `MixinNoiseConfig`, `MixinDFTWrapping`, `MixinDensityFunctionVisitorWrapper`, `MixinSplineImplementation`, plus `equality.MixinDFTEndIslands`) never touches `WorldCarver` or `PalettedContainer`/`SimpleBitStorage`. Verified by reading `c2me-opts-dfc`'s actual source on the `RelativityMC/C2ME-fabric` `dev/26.3.0` branch — the branch matching this project's targeted Minecraft version. Users who want VectorX's density vectorization active alongside C2ME can turn off `vanillaWorldGenOptimizations.useDensityFunctionCompiler` in C2ME's config; conversely, C2ME's DFC is a strict superset optimization (whole-tree bytecode compilation) so leaving it on and letting VectorX's `densityFunction*` hooks go inert costs nothing but a config flag's worth of clarity. On NeoForge the module is named `c2me_opts_dfc`, and is present in the 26.4.1 build (checked in 0.4.2-alpha.0.118). Separately, `c2me-opts-math` `@Overwrite`s `addToVolume` in both Perlin noise classes with its own optimized loop, at a higher Mixin priority than VectorX (read on the `dev/26.4.1` branch). An overwrite declared the same way was tested against VectorX: nothing crashes, `perlinNoise` still applies on top of it, and the terrain is unchanged. The two loops have not been benchmarked against each other; set `perlinNoise` to `off` to use C2ME's. `c2me-opts-worldgen-vanilla` also `@Overwrite`s `NoiseBasedAquifer.computeSubstance` with its own branchless search (same branch), without the call that the `aquifer` hook is attached to: the hook is then inert and C2ME's version runs. This was tested with an overwrite declared the same way, not with C2ME itself. `c2me-opts-natives-math` wraps `Climate.ParameterList`'s biome search with native code and never calls the original, so `biomeSearch` is inert while its native acceleration is enabled (its default; read on the same branch). |
| **TerraBlender**                           | Compatible, but `biomeSearch` is inert in the dimensions that TerraBlender manages: it searches its own trees, one per region, with its own distance metric, and the hook only takes the searches that use vanilla's. Read on the `26.4.1` branch, not run. |
| **FerriteCore, Krypton, ModernFix**        | No known interaction.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                               |

Absence from the registry means *"no known conflict"*, not *"verified compatible"*. No entry is added without reading
the other mod's actual source to confirm it transforms the exact class/method a kernel hooks — never from documentation
alone.

If you find a conflict, please [open an issue](https://github.com/etil2jz/VectorX/issues) with your `diagnostics: true`
startup block attached.

## Building from source

```bash
git clone https://github.com/etil2jz/VectorX.git
cd VectorX
./gradlew build
```

The jars land in `fabric/build/libs/` and `neoforge/build/libs/`. JDK 25 is required.

```bash
./gradlew test                # unit + differential + child-JVM scalar-path tests
./gradlew jmhRun              # JMH microbenchmarks (adds --add-modules automatically)
./gradlew :fabric:runServer   # Fabric dev server, Vector API module pre-enabled
./gradlew :neoforge:runServer # NeoForge dev server, Vector API module pre-enabled
```

### Project layout

Three Gradle projects: `common` holds all the code below, compiled against plain Minecraft so that it cannot depend on a
loader. `fabric` and `neoforge` compile those sources into their own jar, and only add an entry point and the mod
metadata.

```
kernel/          interfaces + scalar/ and simd/ implementations of each kernel
dispatch/        fail-open backend resolution and the jdk.incubator.vector probe
selftest/        scalar-vs-vector differential checks run at startup
mixin/           the Minecraft hooks, each with a vanilla fallback
noise/           what the Perlin noise hooks share
aquifer/         what the aquifer hook keeps between two blocks
biome/           what the biome search hook reads from the vanilla tree
config/          Fzzy Config adapter (the only class aware of TOML/GUI)
diag/            one-line summary + optional full startup report
compat/          informational registry of known mod interactions
```

The architecture keeps Minecraft, the mod loaders and Fzzy Config out of the kernels entirely:
`VectorXConfig` is a plain immutable snapshot, so dispatchers, kernels and their tests all run in a bare JVM.

## License

[LGPL-3.0-only](LICENSE).

## Credits

Created by [etil2jz](https://github.com/etil2jz). Built with
[Fabric Loom](https://github.com/FabricMC/fabric-loom) and
[ModDevGradle](https://github.com/neoforged/ModDevGradle), configured with
[Fzzy Config](https://github.com/fzzyhmstrs/fzzy_config) by fzzyhmstrs.
