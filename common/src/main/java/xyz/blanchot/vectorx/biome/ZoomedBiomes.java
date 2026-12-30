package xyz.blanchot.vectorx.biome;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.util.LinearCongruentialGenerator;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import xyz.blanchot.vectorx.VectorX;
import xyz.blanchot.vectorx.kernel.BiomeZoomKernels;

import java.util.function.Function;

// BiomeManager.getBiome, for many blocks of the same chunk. Not thread-safe.
public final class ZoomedBiomes implements Function<BlockPos, Holder<Biome>> {

    // cells per axis, enough for all those of a chunk along x and z. Must be a power of 2
    private static final int CACHE_SIZE = 8;

    private final BiomeManager biomeManager;
    private final Cell[] cells = new Cell[CACHE_SIZE * CACHE_SIZE];

    public ZoomedBiomes(BiomeManager biomeManager) {
        this.biomeManager = biomeManager;
    }

    @Override
    public Holder<Biome> apply(BlockPos pos) {
        // cells start 2 blocks before their noise sample
        int x = pos.getX() - 2;
        int y = pos.getY() - 2;
        int z = pos.getZ() - 2;
        int slot = (x >> 2 & CACHE_SIZE - 1) * CACHE_SIZE + (z >> 2 & CACHE_SIZE - 1);
        Cell cell = cells[slot];
        if (cell == null || cell.x != x >> 2 || cell.y != y >> 2 || cell.z != z >> 2) {
            cell = cells[slot] = load(x >> 2, y >> 2, z >> 2);
        }
        if (cell.closestCorners == null) {
            return cell.corners == null ? biomeManager.getBiome(pos) : cell.corners[0];
        }
        return cell.corners[(int) cell.closestCorners[BiomeZoomKernels.index(x & 3, y & 3, z & 3)]];
    }

    private Cell load(int x, int y, int z) {
        BiomeZoomKernels kernels = VectorX.BIOME_ZOOM.active();
        if (kernels == null) {
            return new Cell(x, y, z, null, null);
        }
        // outside the try: exceptions from other mods are not ours to handle
        Holder<Biome>[] corners = newHolders();
        boolean sameBiome = true;
        for (int corner = 0; corner < corners.length; corner++) {
            corners[corner] = biomeManager.getNoiseBiomeAtQuart(x + (corner >> 2), y + (corner >> 1 & 1), z + (corner & 1));
            sameBiome &= corners[corner] == corners[0];
        }
        if (sameBiome) {
            return new Cell(x, y, z, corners, null);
        }
        try {
            long[] closestCorners = new long[BiomeZoomKernels.OUTPUT_LENGTH];
            kernels.closestCorners(offsets(biomeManager.biomeZoomSeed, x, y, z), closestCorners);
            return new Cell(x, y, z, corners, closestCorners);
        } catch (Throwable t) {
            VectorX.BIOME_ZOOM.disable(t);
            return new Cell(x, y, z, null, null);
        }
    }

    // The random part of BiomeManager.getFiddledDistance.
    static double[] offsets(long seed, int cellX, int cellY, int cellZ) {
        double[] offsets = new double[BiomeZoomKernels.OFFSETS_LENGTH];
        for (int corner = 0; corner < BiomeZoomKernels.CORNERS; corner++) {
            int x = cellX + (corner >> 2);
            int y = cellY + (corner >> 1 & 1);
            int z = cellZ + (corner & 1);
            long random = LinearCongruentialGenerator.next(seed, x);
            random = LinearCongruentialGenerator.next(random, y);
            random = LinearCongruentialGenerator.next(random, z);
            random = LinearCongruentialGenerator.next(random, x);
            random = LinearCongruentialGenerator.next(random, y);
            random = LinearCongruentialGenerator.next(random, z);
            for (int axis = 0; axis < BiomeZoomKernels.AXES; axis++) {
                offsets[BiomeZoomKernels.AXES * corner + axis] = BiomeManager.getFiddle(random);
                random = LinearCongruentialGenerator.next(random, seed);
            }
        }
        return offsets;
    }

    @SuppressWarnings("unchecked")
    private static Holder<Biome>[] newHolders() {
        return new Holder[BiomeZoomKernels.CORNERS];
    }

    // corners: null if vanilla must find the biomes
    // closestCorners: null if all the corners have the same biome
    private record Cell(int x, int y, int z, Holder<Biome>[] corners, long[] closestCorners) {
    }
}
