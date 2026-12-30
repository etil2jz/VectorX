# VectorX

[![Build](https://github.com/etil2jz/VectorX/actions/workflows/build.yml/badge.svg)](https://github.com/etil2jz/VectorX/actions/workflows/build.yml)
[![Modrinth](https://img.shields.io/badge/download-Modrinth-00AF5C)](https://modrinth.com/mod/vectorx)

A Fabric and NeoForge mod that speeds up Minecraft's world generation, mostly with the
[Java Vector API](https://openjdk.org/jeps/508) (SIMD). The generated terrain is identical to vanilla.

It does nothing for rendering or FPS.

## Installation

Requires Minecraft 1.21.1, Java 21 or newer and:

- **Fabric**: Fabric Loader 0.19.5+, [Fabric API](https://modrinth.com/mod/fabric-api),
  [Fzzy Config](https://modrinth.com/mod/fzzy-config) 0.7.7+ and
  [Fabric Language Kotlin](https://modrinth.com/mod/fabric-language-kotlin)
- **NeoForge**: NeoForge 21.1.0+, [Fzzy Config](https://modrinth.com/mod/fzzy-config) 0.7.7+ and
  [Kotlin for Forge](https://modrinth.com/mod/kotlin-for-forge)

Then add this to your JVM arguments:

```
--add-modules=jdk.incubator.vector
```

The mod also works without it, but the gains are smaller. The log shows whether it was picked up:

```
[vectorx] VectorX ready: 4/4 kernels on the vector backend
```

`0/4` means the flag is missing. `1/4` is normal on CPUs with 128-bit vectors, such as most ARM ones.

## What it optimizes

| Option          | Target                           | Gain                                     |
|-----------------|----------------------------------|------------------------------------------|
| `perlinNoise`   | Perlin noise                     | 8%                                       |
| `aquifer`       | closest aquifer search           | 21%                                      |
| `biomeZoom`     | biome of each block near borders | 2%                                       |
| `biomeSearch`   | biome lookup from the climate    | 3%                                       |
| `materialRules` | surface rules, bedrock           | none in the overworld, 33% in the Nether |
| `geodes`        | amethyst geodes                  | finds the blocks of a geode 3x faster    |

Percentages are the CPU time saved on terrain generation (biomes, noise, surface, carvers) with AVX-512. Those of the
first four are for the overworld, each on top of the previous ones. AVX2 is up to 2 points behind.

## Configuration

Edit the file in `config/`, or use the in-game screen ([Mod Menu](https://modrinth.com/mod/modmenu) on Fabric). Changes
need a restart, except for `diagnostics`.

- The first four options above take `auto`, `scalar` (no SIMD) or `off` (vanilla code). `materialRules` and `geodes` are
  `true` or `false`.
- `backendForcedScalar` disables SIMD everywhere, like the `-Dvectorized.forceScalar=true` JVM argument.
- `selfTest` compares the SIMD code with the scalar one at startup, and falls back to scalar if they differ.
- `diagnostics` logs which backend each optimization uses, and why.

## Compatibility

- **C2ME** replaces some of the same code. With its default settings, `aquifer` has no effect, and `perlinNoise` only
  speeds up geodes.
- **TerraBlender** disables `biomeSearch` in the dimensions it manages, and `materialRules` where a mod adds surface rules
  through it.

No known issue with other mods. If you find one, [open an issue](https://github.com/etil2jz/VectorX/issues) with your log
and `diagnostics` enabled.

## Building

Gradle needs JDK 25, and JDK 21 to compile the mod.

```bash
./gradlew build   # jars in fabric/build/libs and neoforge/build/libs
./gradlew jmhRun  # benchmarks
```

## License

[LGPL-3.0-only](LICENSE)
