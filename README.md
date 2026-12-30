# VectorX

[![Build](https://github.com/etil2jz/VectorX/actions/workflows/build.yml/badge.svg)](https://github.com/etil2jz/VectorX/actions/workflows/build.yml)
[![Modrinth](https://img.shields.io/badge/download-Modrinth-00AF5C)](https://modrinth.com/mod/vectorx)

A Fabric and NeoForge mod that speeds up Minecraft's world generation, mostly with the
[Java Vector API](https://openjdk.org/jeps/508) (SIMD). The generated terrain is identical to vanilla.

It does nothing for rendering or FPS.

## Installation

Requires Minecraft 26.4.1, Java 25 and:

- **Fabric**: Fabric Loader 0.20.1+, [Fabric API](https://modrinth.com/mod/fabric-api),
  [Fzzy Config](https://modrinth.com/mod/fzzy-config) 0.7.7+ and
  [Fabric Language Kotlin](https://modrinth.com/mod/fabric-language-kotlin)
- **NeoForge**: NeoForge 26.4.1.7-beta+, [Fzzy Config](https://modrinth.com/mod/fzzy-config) 0.7.7+ and
  [KotlinLangForge](https://modrinth.com/mod/kotlin-lang-forge)

Then add this to your JVM arguments:

```
--add-modules=jdk.incubator.vector
```

The mod also works without it, but the gains are smaller. The log shows whether it was picked up:

```
[vectorx] VectorX ready: 6/6 kernels on the vector backend
```

`0/6` means the flag is missing. `4/6` is normal on CPUs with 128-bit vectors, such as most ARM ones.

## What it optimizes

| Option                  | Target                            | Gain                        |
|-------------------------|-----------------------------------|-----------------------------|
| `densityFunctionMinMax` | `min`/`max` density functions     | microbenchmarks only        |
| `densityFunctionSelect` | `lerp` and `range_choice`         | microbenchmarks only        |
| `perlinNoise`           | Perlin noise                      | 12%                         |
| `aquifer`               | closest aquifer search            | 11%                         |
| `biomeZoom`             | biome of each block near borders  | 5%                          |
| `biomeSearch`           | biome lookup from the climate     | 6%                          |
| `materialRules`         | surface rules, bedrock, ore veins | 25%                         |
| `geodes`                | amethyst geodes                   | a geode generates 5x faster |

Percentages are the CPU time saved on overworld terrain generation (biomes, noise, carvers, blocks) with AVX-512, each on
top of the previous ones. AVX2 is up to 3 points behind.

## Configuration

Edit the file in `config/`, or use the in-game screen ([Mod Menu](https://modrinth.com/mod/modmenu) on Fabric). Changes
need a restart, except for `diagnostics`.

- The first six options above take `auto`, `scalar` (no SIMD) or `off` (vanilla code). `materialRules` and `geodes` are
  `true` or `false`.
- `backendForcedScalar` disables SIMD everywhere, like the `-Dvectorized.forceScalar=true` JVM argument.
- `selfTest` compares the SIMD code with the scalar one at startup, and falls back to scalar if they differ.
- `diagnostics` logs which backend each optimization uses, and why.

## Compatibility

- **C2ME** replaces some of the same code. With its default settings, `densityFunctionMinMax`, `densityFunctionSelect`,
  `aquifer` and `biomeSearch` have no effect. `perlinNoise` takes over C2ME's version, set it to `off` to use theirs.
- **TerraBlender** disables `biomeSearch` in the dimensions it manages, and `materialRules` where a mod adds surface rules
  through it.

No known issue with other mods. If you find one, [open an issue](https://github.com/etil2jz/VectorX/issues) with your log
and `diagnostics` enabled.

## Building

```bash
./gradlew build   # jars in fabric/build/libs and neoforge/build/libs
./gradlew jmhRun  # benchmarks
```

## License

[LGPL-3.0-only](LICENSE)
