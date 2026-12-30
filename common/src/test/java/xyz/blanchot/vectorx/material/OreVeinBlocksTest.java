package xyz.blanchot.vectorx.material;

import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OreVeinBlocksTest {

    private static final float[] EDGE_CASES = {0.0F, -0.0F, Float.MIN_VALUE, -Float.MIN_VALUE, Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY};

    /** Not a multiple of 64 blocks. */
    private static final DensityVolume VOLUME = new DensityVolume(3, 7, 5, -16, -64, 32);

    @Test
    void onlySkipsTheBlocksThatVanillaSkips() {
        Random random = new Random(7);
        // Longer than the volume, like the buffers of a pool.
        float[] densities = new float[VOLUME.size() + 20];
        for (int i = 0; i < densities.length; i++) {
            densities[i] = random.nextInt(3) == 0 ? EDGE_CASES[random.nextInt(EDGE_CASES.length)] : random.nextFloat() - 0.5F;
        }
        OreVeinBlocks blocks = new OreVeinBlocks(VOLUME, densities);
        for (int x = 0; x < VOLUME.sizeX(); x++) {
            for (int y = 0; y < VOLUME.sizeY(); y++) {
                for (int z = 0; z < VOLUME.sizeZ(); z++) {
                    float density = densities[VOLUME.indexUnchecked(x, y, z)];
                    assertEquals(!(density <= 0.0F), blocks.mayContain(VOLUME.blockX(x), VOLUME.blockY(y), VOLUME.blockZ(z)), () -> "density " + density);
                }
            }
        }
    }

    @Test
    void doesNotSkipBlocksOutsideTheVolume() {
        float[] densities = new float[VOLUME.size()];
        Arrays.fill(densities, -1.0F);
        densities[0] = 1.0F;
        OreVeinBlocks some = new OreVeinBlocks(VOLUME, densities);
        densities[0] = -1.0F;
        OreVeinBlocks none = new OreVeinBlocks(VOLUME, densities);
        for (OreVeinBlocks blocks : new OreVeinBlocks[]{some, none}) {
            assertTrue(blocks.mayContain(VOLUME.minBlockX() - 1, VOLUME.minBlockY(), VOLUME.minBlockZ()));
            assertTrue(blocks.mayContain(VOLUME.minBlockX(), VOLUME.maxBlockY() + 1, VOLUME.minBlockZ()));
        }
        assertTrue(some.mayContain(VOLUME.minBlockX(), VOLUME.minBlockY(), VOLUME.minBlockZ()));
        assertFalse(none.mayContain(VOLUME.minBlockX(), VOLUME.minBlockY(), VOLUME.minBlockZ()));
    }
}
