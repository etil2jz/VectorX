<div align="center">

# VectorX

**Conservative optimizations using the Java Vector API to vectorize specific Minecraft hot paths, with a mandatory
scalar fallback.**

[![Build](https://github.com/etil2jz/VectorX/actions/workflows/build.yml/badge.svg)](https://github.com/etil2jz/VectorX/actions/workflows/build.yml)
[![License: LGPL-3.0-only](https://img.shields.io/badge/license-LGPL--3.0--only-blue.svg)](LICENSE)
[![Modrinth](https://img.shields.io/badge/download-Modrinth-00AF5C)](https://modrinth.com/mod/vectorx)
[![Minecraft](https://img.shields.io/badge/Minecraft-1.21.1-green)](https://fabricmc.net/)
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

VectorX ships **four kernels**, each independently toggleable and independently resolved at startup:

| Kernel | Vanilla target | What it does |
|--------|----------------|--------------|
| `densityFunctionMap` | `DensityFunctions$Mapped` | Vectorizes `squeeze`, `half_negative` and `quarter_negative` over a whole density array. The other ops (`abs`, `square`, `cube`) are branch-free, so they are deliberately left to vanilla. |
| `densityFunctionClamp` | `DensityFunctions$Clamp` | Vectorizes the clamp applied over a whole density array. Vanilla's own Overworld, Nether and End never reach this path; it is there for data packs and mods whose density functions do. |
| `packedStorageUnpack` | `SimpleBitStorage` / `PalettedContainer` | Vectorizes both directions of palette bit-packing, `long[]` → `int[]` and `int[]` → `long[]`, hit on every chunk save. Chunk loads only need it for sections that use the global palette (more than 256 block states): vanilla keeps the data of the others as is. Also covers `SimpleBitStorage.getAll(IntConsumer)`, used to recount the blocks of every chunk section on load, but only on the vector backend and for the bit widths where it is measurably faster (5 to 8, 15, 16 and 32); vanilla handles the others, including the common 4-bit sections. |
| `canyonCarverSkip` | `CanyonWorldCarver` | Vectorizes the vertical sweep of `WorldCarver.carveEllipsoid`'s ellipsoid test, for canyons only. `CaveWorldCarver` is deliberately not covered: its test depends on `floorLevel`, an RNG-derived local that cannot be reached without reimplementing the tunnel loop, which risks silently changing generated terrain. |

The 26.3 version has two more kernels, `densityFunctionMinMax` and `densityFunctionSelect`. They have no equivalent here:
1.21.1 evaluates the second argument of `min`, `max` and `range_choice` lazily, one element at a time, so there is no array
loop to vectorize, and it has no `lerp` density function.

## Safety model

This is the part that matters more than the speedup.

1. **Startup differential self-test.** Before a vector backend is trusted, it is run side by side with its scalar twin
   over generated inputs (including edge cases and non-multiple-of-lane-width lengths). A single mismatch demotes that
   kernel to scalar for the rest of the session.
2. **Runtime fail-open.** Every Mixin wraps its kernel call in `try`/`catch (Throwable)`. On the first failure it logs the
   error once, disables that kernel's hook for the rest of the session, and runs Mojang's own code instead (a canyon
   ellipsoid already being carved is finished by the scalar twin, since carving cannot be replayed). Exceptions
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
| Minecraft    | 1.21.1 | 1.21.1 |
| Mod loader   | Fabric Loader ≥ 0.19.5 | NeoForge ≥ 21.1.0 |
| Java         | **21 or newer** | **21 or newer** |
| Dependencies | [Fzzy Config](https://modrinth.com/mod/fzzy-config) ≥ 0.7.7, [Fabric Language Kotlin](https://modrinth.com/mod/fabric-language-kotlin) | [Fzzy Config](https://modrinth.com/mod/fzzy-config) ≥ 0.7.7, [Kotlin for Forge](https://modrinth.com/mod/kotlin-for-forge) |
| Side         | Client and server | Client and server |

Each loader has its own jar: `vectorx-fabric-*.jar` or `vectorx-neoforge-*.jar`. Both contain the same kernels and Mixins.

VectorX itself does not use Fabric API, but Fzzy Config requires it on this version.

### ⚠️ Required JVM flag

The Vector API is still an **incubating** module, so the JVM will not expose it unless you ask:

```
--add-modules=jdk.incubator.vector
```

Add it to your JVM arguments (launcher profile, `user_jvm_args.txt`, or your server start script). **Without this flag
VectorX still loads and works perfectly — it just runs every kernel on the scalar backend and gives you no speedup at
all.** The startup log tells you which one you got:

```
[vectorx] VectorX ready: 4/4 kernels on the vector backend
```

If that line says `0/4`, the flag is missing. Enable `diagnostics` in the config for the full report, including the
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
| `packedStorageUnpack`  | `auto`  | Same `auto` / `scalar` / `off` semantics.                                                                                             |
| `canyonCarverSkip`     | `auto`  | Same `auto` / `scalar` / `off` semantics.                                                                                             |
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

| Mod | Status |
|-----|--------|
| **Lithium** | Compatible, tested with 0.15.4. Lithium overwrites `PalettedContainer.pack()`, so its packing no longer goes through VectorX. With it, `packedStorageUnpack` only helps `getAll` and the loading of global-palette sections, and does nothing for the common 4-bit sections. Density functions and canyons still use the vector kernels. |
| **C2ME** | Compatible, tested with 0.4.0-alpha.0.30. With its density function compiler on (`vanillaWorldGenOptimizations.useDensityFunctionCompiler`, on by default in that version), C2ME replaces the whole noise router with generated bytecode, so `densityFunctionMap` and `densityFunctionClamp` have no effect. The other two kernels are unaffected. |
| **Sodium / Iris / rendering mods** | Unaffected: VectorX touches no rendering code. |
| **FerriteCore, Krypton, ModernFix** | No known interaction. |

Carvers added by other mods as subclasses of `CanyonWorldCarver` always run their own code. However, a mod that uses a
Mixin to change `WorldCarver.carveEllipsoid`, `CanyonWorldCarver.shouldSkip` or the skip checker passed between them is
bypassed for vanilla canyons, without any warning: set `canyonCarverSkip` to `off` if you use one.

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

The jars land in `fabric/build/libs/` and `neoforge/build/libs/`. JDK 25 is required to run Gradle, and JDK 21 to compile and
test the mod.

```bash
./gradlew test                # unit + differential + child-JVM scalar-path tests
./gradlew jmhRun              # JMH microbenchmarks (adds --add-modules automatically)
./gradlew :fabric:runServer   # Fabric dev server, Vector API module pre-enabled
./gradlew :neoforge:runServer # NeoForge dev server, Vector API module pre-enabled
```

### Project layout

Three Gradle projects: `common` holds all the code below, compiled against plain Minecraft so that it cannot depend on a
loader. `fabric` and `neoforge` compile those sources into their own jar, and only add an entry point, the mod metadata
and the access widener or transformer.

```
kernel/          interfaces + scalar/ and simd/ implementations of each kernel
dispatch/        fail-open backend resolution and the jdk.incubator.vector probe
selftest/        scalar-vs-vector differential checks run at startup
mixin/           the Minecraft hooks, each with a vanilla fallback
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
