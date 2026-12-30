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

> VectorX is a **world generation** optimization. It reduces CPU time on the server
> thread (and on singleplayer's integrated server); it is not an FPS/renderer mod, and it does not
> replace Lithium, Sodium or FerriteCore — it complements them.

## Features

VectorX ships **six kernels**, each independently toggleable and independently resolved at startup:

| Kernel                 | Vanilla target                           | What it does                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                     |
|------------------------|------------------------------------------|--------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `densityFunctionMinMax` | `BinaryFunction$MinSampler` / `$MaxSampler` / `$ConstMinSampler` / `$ConstMaxSampler` | Vectorizes `min`/`max`, which vanilla writes as a *conditional store* (`if (candidate < current) current = candidate`) rather than `Math.min`. That branch depends on the data, so C2 cannot auto-vectorize it; a lane mask plus `blend` measured **41x-97x** net of the benchmark's copy floor at whole-chunk buffer sizes. The other four `BinaryFunction` ops (`add`, `sub`, `mul`, `div`) are deliberately **not** hooked: they are branch-free, C2 already auto-vectorizes them, and the explicit vector path measured 0.74x-0.89x of scalar — a loss. |
| `densityFunctionSelect` | `LerpFunction$Sampler`, `RangeChoiceFunction$Sampler` / `$ConstSampler` | Vectorizes the two remaining data-dependent selects. `lerp`'s per-element three-way branch measured **6.9x-8.4x**; `range_choice`'s conditional store measured **42x** for the three-buffer form and **79x** for the fully-constant one, the largest margin in the project. Like vanilla since 26.4, the three-buffer form only evaluates one branch when the whole volume is on the same side of the range. `lerp`'s `alpha == 0` / `alpha == 1` special cases are reproduced rather than folded away: they are semantic, since `first + 1.0F * (second - first)` is not `second` for every pair of floats. |
| `perlinNoise`          | `PerlinNoise` / `SmearedPerlinNoise` (`addToVolume`) | Vectorizes the gradient noise that terrain density functions are built on: 19% of the CPU time of terrain generation before this kernel. The y axis is computed once per volume instead of once per column, the 8 corner gradients of a cell are packed into a single `int`, and each lane looks up its own. One octave over the usual 5x49x5 volume measured **4.5x-5.8x** faster than vanilla with AVX-512. Over the whole terrain step (biomes, noise, carvers, blocks), that is **12% less CPU time** with AVX-512 and 10% with AVX2, for bit-identical blocks. The scalar backend is also faster than vanilla here (8% over the same step), so this kernel helps even without the JVM flag. Columns of fewer than 4 samples are left to vanilla. |
| `aquifer`              | `Aquifer$NoiseBasedAquifer` (`computeSubstance`) | Vectorizes the search for the 4 aquifer centers closest to a block, which decides where underground water and lava go. Vanilla compares 12 candidates per block with branches that the CPU cannot predict, although 12 blocks on top of each other share the same candidates: the kernel handles them together, one block per lane, and reproduces the order in which vanilla keeps centers at the same distance. The search measured **27x** faster than vanilla with AVX-512. Over the whole terrain step (biomes, noise, carvers, blocks) of the overworld, that is **11% less CPU time** with AVX-512, 10% with AVX2 and 9% with 128-bit vectors, on top of `perlinNoise`, for bit-identical blocks and fluid updates. The scalar backend saves 5%, even without the JVM flag. No effect in the nether, which has no aquifers. The random placement of the centers is left to vanilla. |
| `biomeZoom`            | `CachedChunkBiomeResolver` (`fillWithQuery`) | Vectorizes the choice of the biome of each block near a biome border. Biomes are generated every 4 blocks, and a block takes the one of the closest of the 8 samples around it, once each has been moved by a random offset. Vanilla computes and compares 8 distances per block, although the 64 blocks of a cell share the same 8 samples: the kernel handles the cell at once, with vanilla's rounding. One cell measured **13x** faster than a transliteration of the vanilla code with AVX-512, and 6x with AVX2. Over the whole terrain step (biomes, noise, carvers, blocks) of the overworld, that is about **5% less CPU time** with both, on top of `perlinNoise` and `aquifer`, for identical biomes. The scalar backend saves 3%, even without the JVM flag; it is also the one used on CPUs with 128-bit vectors, where 2 `double` lanes are slower than scalar code. |
| `biomeSearch`          | `Climate$RTree` (`search`)               | Vectorizes the search for the biome whose climate is the closest to the one of a position, which takes most of the time of biome generation. Vanilla walks a tree of 7,595 overworld entries and computes one distance at a time, over 7 axes, through objects scattered in memory: the kernel stores the tree in flat arrays and compares a position with all the children of a node at once, one child per lane. A search of the game measured **4x** faster than a transliteration of the vanilla code with AVX-512, and 3x with AVX2. Biome generation takes **64% less CPU time** with AVX-512 and 57% with AVX2: over the whole terrain step (biomes, noise, carvers, blocks) of the overworld, that is about **6% less CPU time** with both, on top of the other kernels, for identical biomes. The scalar backend saves 3%, even without the JVM flag, by testing first the axes that rule out the most biomes; it is also the one used on CPUs with 128-bit vectors, where the vector one is no faster. It starts from the same previous result as vanilla, since this decides between biomes at the same distance. The nether, which only has 5 biomes, is left to vanilla. |

One more optimization, `materialRules`, is not a kernel: it needs neither vectors nor the JVM flag. To choose the material
of a block (stone, deepslate, dirt, ore veins...), vanilla tries every rule of the dimension in order, although most cannot
apply: the rules of the surface deep underground, those of bedrock far from it, or those of biomes that the chunk does not
have. VectorX reads the structure of the rules once per chunk to know the heights, the depths below a floor and the ore vein
densities where each one can apply, and only tries those. The rules that remain are still run by Minecraft, including those
that data packs change, and rules of a type that a mod adds are always tried. Over the whole terrain step (biomes, noise,
carvers, blocks), on top of the kernels, that is **25% less CPU time** in the overworld with AVX-512 and 22% with AVX2, 34%
in amplified worlds and 36% in the nether, for bit-identical blocks and fluid updates. Without the JVM flag, it is still 20%
less in the overworld. The end has too few rules to gain anything.

A second one, `geodes`, does the same for amethyst geodes. Vanilla computes the noise of each of the 35,937 blocks around a
geode, one at a time, although only about 6% of them end up in it. VectorX computes the noise of the whole box at once, with
the `perlinNoise` kernel, and leaves out the blocks that are too far for the geode to reach. Minecraft still handles all the
others, in the same order. Generating a geode takes **5x less time** with AVX-512, and 4x less with AVX2 or without the JVM
flag, for identical blocks. On a Fabric server generating the overworld, geodes went from 2.5% to 0.7% of the CPU time.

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
`aquifer`, `biomeZoom` and `biomeSearch` are faster than vanilla. `materialRules` and `geodes` do not depend on it.** The startup log tells you which one you got:

```
[vectorx] VectorX ready: 6/6 kernels on the vector backend
```

If that line says `0/6`, the flag is missing. `4/6` is normal on a CPU with 128-bit vectors, such as most ARM ones:
`biomeZoom` and `biomeSearch` then pick the scalar backend, which is at least as fast (measured on x86). Enable `diagnostics` in the config for the full report, including the
exact reason each kernel fell back and the vector width actually selected.

## Configuration

VectorX uses [Fzzy Config](https://modrinth.com/mod/fzzy-config): edit the generated TOML file under `config/`, or open
the settings screen in-game via
[Mod Menu](https://modrinth.com/mod/modmenu) on Fabric, or the built-in mod list on NeoForge.

| Option                 | Default | Effect                                                                                                                                |
|------------------------|---------|---------------------------------------------------------------------------------------------------------------------------------------|
| `backendForcedScalar`  | `false` | Forces every kernel to scalar, regardless of the settings below, except those set to `off`.                                           |
| `densityFunctionMinMax` | `auto`  | `auto` = vector if it loads and passes its self-test, scalar otherwise · `scalar` = force scalar · `off` = disable the hook entirely. |
| `densityFunctionSelect` | `auto`  | Same `auto` / `scalar` / `off` semantics.                                                                                             |
| `perlinNoise`          | `auto`  | Same `auto` / `scalar` / `off` semantics.                                                                                             |
| `aquifer`              | `auto`  | Same `auto` / `scalar` / `off` semantics.                                                                                             |
| `biomeZoom`            | `auto`  | Same `auto` / `scalar` / `off` semantics.                                                                                             |
| `biomeSearch`          | `auto`  | Same `auto` / `scalar` / `off` semantics.                                                                                             |
| `materialRules`        | `true`  | `false` = run vanilla code. A plain switch, since it has no vector version: `backendForcedScalar` has no effect on it.                 |
| `geodes`               | `true`  | `false` = run vanilla code. A plain switch too: the noise goes through `perlinNoise`, which has its own setting.                       |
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
when you can't reach the config file (e.g. on a hosted server panel). It does not turn `materialRules` or `geodes` off.

## Compatibility

| Mod                                        | Status                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                              |
|--------------------------------------------|-------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| **Lithium**                                | Compatible: no known conflict with the kernels above. The released 0.27.1 build was run alongside VectorX 0.2.1 on NeoForge 26.4.1: every VectorX Mixin applied. |
| **Sodium / Iris / rendering mods**         | Unaffected — VectorX touches no rendering code.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                     |
| **C2ME**                                   | Partially inert, not broken. C2ME's `c2me-opts-dfc` module (Density Function Compiler, config key `vanillaWorldGenOptimizations.useDensityFunctionCompiler`, **default `true`**) compiles density functions to JVM bytecode and swaps the results in from `MixinNoiseConfig#postCreate` (`@Inject` at `<init>` RETURN), replacing the entire `NoiseRouter` — `temperature`, `vegetation`, `continents`, `erosion`, `depth`, `ridges`, `preliminary_surface_level`, **`final_density`** — plus the `AquiferSampler.Config` noises, the ore-vein samplers and the biome `MultiNoiseSampler`, once per `NoiseConfig`. C2ME folds the `DensityFunction` nodes into its own AST before `compileSampler` ever runs, so the sampler classes VectorX injects into are never even constructed for a compiled router. Net effect: `densityFunctionMinMax` and `densityFunctionSelect` have no effect while C2ME's DFC is active (its default). Verified by reading `c2me-opts-dfc`'s actual source on the `RelativityMC/C2ME-fabric` `dev/26.3.0` branch — the branch matching this project's targeted Minecraft version. Users who want VectorX's density vectorization active alongside C2ME can turn off `vanillaWorldGenOptimizations.useDensityFunctionCompiler` in C2ME's config; conversely, C2ME's DFC is a strict superset optimization (whole-tree bytecode compilation) so leaving it on and letting VectorX's `densityFunction*` hooks go inert costs nothing but a config flag's worth of clarity. On NeoForge the module is named `c2me_opts_dfc`, and is present in the 26.4.1 build (checked in 0.4.2-alpha.0.118). Separately, `c2me-opts-math` `@Overwrite`s `addToVolume` in both Perlin noise classes with its own optimized loop, at a higher Mixin priority than VectorX (read on the `dev/26.4.1` branch). An overwrite declared the same way was tested against VectorX: nothing crashes, `perlinNoise` still applies on top of it, and the terrain is unchanged. The two loops have not been benchmarked against each other; set `perlinNoise` to `off` to use C2ME's. `c2me-opts-worldgen-vanilla` also `@Overwrite`s `NoiseBasedAquifer.computeSubstance` with its own branchless search (same branch), without the call that the `aquifer` hook is attached to: the hook is then inert and C2ME's version runs. This was tested with an overwrite declared the same way, not with C2ME itself. `c2me-opts-natives-math` wraps `Climate.ParameterList`'s biome search with native code and never calls the original, so `biomeSearch` is inert while its native acceleration is enabled (its default; read on the same branch). |
| **TerraBlender**                           | Compatible, but `biomeSearch` is inert in the dimensions that TerraBlender manages: it searches its own trees, one per region, with its own distance metric, and the hook only takes the searches that use vanilla's. `materialRules` is inert too in the dimensions where a mod adds rules through TerraBlender, which puts them all behind a rule of its own type. Read on the `26.4.1` branch, not run. |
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
material/        what tells which material rules can apply to a block
geode/           what tells which blocks a geode can reach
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
