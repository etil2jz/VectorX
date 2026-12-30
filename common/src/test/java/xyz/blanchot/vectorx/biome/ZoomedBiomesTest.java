package xyz.blanchot.vectorx.biome;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import xyz.blanchot.vectorx.VectorX;
import xyz.blanchot.vectorx.kernel.BiomeZoomKernels;
import xyz.blanchot.vectorx.kernel.scalar.ScalarBiomeZoomKernels;
import xyz.blanchot.vectorx.kernel.simd.SimdBiomeZoomKernels;

import java.util.Random;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class ZoomedBiomesTest {

    @AfterEach
    void reset() {
        VectorX.BIOME_ZOOM.activate(null);
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 40})
    void matchesVanilla(int biomes) {
        for (BiomeZoomKernels kernels : new BiomeZoomKernels[]{ScalarBiomeZoomKernels.INSTANCE, SimdBiomeZoomKernels.INSTANCE}) {
            VectorX.BIOME_ZOOM.activate(kernels);
            compare(biomes);
        }
    }

    @Test
    void leavesBiomesToVanillaWhenTheKernelFails() {
        VectorX.BIOME_ZOOM.activate((offsets, output) -> {
            throw new IllegalStateException("boom");
        });
        compare(2);
        assertNull(VectorX.BIOME_ZOOM.active());
    }

    private static void compare(int biomeCount) {
        Random random = new Random(biomeCount);
        Holder<Biome>[] biomes = newHolders(biomeCount);
        for (int chunk = 0; chunk < 20; chunk++) {
            long salt = random.nextLong();
            BiomeManager manager = new BiomeManager(
                    (x, y, z) -> biomes[new Random(salt + x * 31L + y * 1009L + z * 65537L).nextInt(biomeCount)], random.nextLong());
            ZoomedBiomes zoomed = new ZoomedBiomes(manager);
            int minX = random.nextInt(-1_875_000, 1_875_000) * 16;
            int minZ = random.nextInt(-1_875_000, 1_875_000) * 16;
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) {
                    int height = random.nextInt(1, 40);
                    for (int y = height; y > -10; y--) {
                        pos.set(minX + x, y, minZ + z);
                        assertSame(manager.getBiome(pos), zoomed.apply(pos), pos::toString);
                    }
                }
            }
            for (int i = 0; i < 2000; i++) {
                pos.set(random.nextInt(), random.nextInt(-64, 320), random.nextInt());
                assertSame(manager.getBiome(pos), zoomed.apply(pos), pos::toString);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static Holder<Biome>[] newHolders(int count) {
        return IntStream.range(0, count).mapToObj(i -> Holder.<Biome>direct(null)).toArray(Holder[]::new);
    }
}
