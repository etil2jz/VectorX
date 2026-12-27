# Minecraft 1.21.1

Ryzen 7 9800X3D (AVX-512), Temurin 21.0.13.

**World generation: no measurable gain.** Filling the noise of Overworld chunks takes 12.33 ms per chunk with VectorX and
12.39 ms without (median of 8 rounds of 60 chunks), which is within the noise. The vectorized transforms are a tiny share
of the work: noise sampling dominates, and it is not vectorized.

**Isolated kernels** (JMH, ns/op, lower is better):

| Kernel | Scalar | Vector |
|--------|--------|--------|
| `squeeze`, 128 values | 90.5 | 27.5 |
| `half_negative`, 128 values | 40.9 | 16.5 |
| clamp, 128 values | 57.0 | 18.4 |
| unpack, 4 bits, 4096 values | 1412 | 106 |
| unpack, 15 bits (global block palette), 4096 values | 2158 | 280 |
| pack, 4 bits, 4096 values | 1944 | 361 |
| canyon skip test, 16 blocks high | 23.9 | 8.7 |

**`SimpleBitStorage.getAll`** gains much less than the raw unpack, because the values still go to the consumer one by one
and VectorX needs a 16 KB scratch array. Per section of 4096 values, counting each value (ns/op):

| Bits | Vanilla | VectorX |
|------|---------|---------|
| 4 | 1885 | left to vanilla (1563 ± 245 when vectorized, no reliable gain) |
| 5 | 2149 | 1483 |
| 8 | 2526 | 1288 |
| 15 (global block palette) | 3755 | 1674 |

# Real-server benchmark (Minecraft 26.2)

These figures come from an older version of the mod, on another Minecraft version. They do not apply to 1.21.1.

JMH numbers measure an isolated kernel on synthetic data. This is a separate, real measurement: an actual dedicated
server, real Mixins, real world generation.

## Setup

- CPU: AMD Ryzen 7 9800X3D (Zen 5)
- JDK: Temurin 25.0.4
- `./gradlew runServer`, fresh world, fixed seed, RCON `forceload add` to force generation of 1024 real chunks (4 tiles
  of 256, chunk-aligned), same coordinates for both runs
- Metric: CPU-seconds consumed by the server process (Windows
  `Process.CPU`) from the moment the chunks were requested until it plateaus (generation done, confirmed by querying
  loaded blocks in the area via RCON)

## Vector width actually selected

```
kernel densityFunctionMap:   vector [species=Species[double, 8, S_512_BIT]]
kernel densityFunctionClamp: vector [species=Species[double, 8, S_512_BIT]]
kernel packedStorageUnpack:  vector [int=Species[int, 16, S_512_BIT], ...]
```

`S_512_BIT` everywhere → **AVX-512**, not AVX2, on this CPU/JDK combination.

## Result: 1024 real chunks, vector vs. forced scalar

| Backend                        | CPU-seconds |
|--------------------------------|-------------|
| Vector (AVX-512)               | 4.20        |
| Scalar (`"backend": "scalar"`) | 5.59        |

**~1.33x faster, ~25% less CPU time**, for identical real world generation.

Smaller-scale test (spawn-area prep only, ~121 chunks, 3 runs each side)
showed no clear difference — too short and too dominated by JVM startup/JIT to isolate the gain. The 1024-chunk test
above is the one that's large enough to see it.

## Why 25%, not the 5-12x from JMH

Real chunk generation spends most of its CPU time on noise sampling, feature/structure placement, and biome
computation -- none of which this mod vectorizes. The 25% is the vectorized kernels' actual share of that total cost,
measured in place, not extrapolated from the isolated numbers.
