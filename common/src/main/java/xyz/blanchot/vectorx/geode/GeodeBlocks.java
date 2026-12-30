package xyz.blanchot.vectorx.geode;

import com.google.common.collect.AbstractIterator;
import com.mojang.datafixers.util.Pair;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.synth.NormalNoise;
import xyz.blanchot.vectorx.VectorX;
import xyz.blanchot.vectorx.kernel.PerlinColumn;
import xyz.blanchot.vectorx.kernel.PerlinNoiseKernels;
import xyz.blanchot.vectorx.kernel.scalar.ScalarPerlinNoiseKernels;
import xyz.blanchot.vectorx.noise.NoiseColumns;

import java.util.Arrays;
import java.util.BitSet;
import java.util.Iterator;
import java.util.List;

public final class GeodeBlocks implements Iterable<BlockPos> {

    // vanilla geodes need 35,937 blocks, data packs can ask for a lot more
    private static final int MAX_BLOCKS = 1 << 18;

    // summing in a different order than vanilla can change the result near the limit
    private static final double MARGIN = 1.0E-4;

    private final int minX;
    private final int minY;
    private final int minZ;
    private final int sizeX;
    private final int sizeY;
    private final int sizeZ;
    // same order as BlockPos.betweenClosed
    private final BitSet blocks;

    private GeodeBlocks(int minX, int minY, int minZ, int sizeX, int sizeY, int sizeZ) {
        this.minX = minX;
        this.minY = minY;
        this.minZ = minZ;
        this.sizeX = sizeX;
        this.sizeY = sizeY;
        this.sizeZ = sizeZ;
        this.blocks = new BitSet(sizeX * sizeY * sizeZ);
    }

    public static GeodeBlocks find(BlockPos from, BlockPos to, List<Pair<BlockPos, Integer>> centers, NormalNoise noise, double noiseMultiplier, double outerLayer) {
        long sizeX = Math.abs((long) to.getX() - from.getX()) + 1;
        long sizeY = Math.abs((long) to.getY() - from.getY()) + 1;
        long sizeZ = Math.abs((long) to.getZ() - from.getZ()) + 1;
        // check each side first so the product can't overflow
        if (sizeX > MAX_BLOCKS || sizeY > MAX_BLOCKS || sizeZ > MAX_BLOCKS || sizeX * sizeY * sizeZ > MAX_BLOCKS) {
            return null;
        }
        GeodeBlocks geode = new GeodeBlocks(
                Math.min(from.getX(), to.getX()), Math.min(from.getY(), to.getY()), Math.min(from.getZ(), to.getZ()),
                (int) sizeX, (int) sizeY, (int) sizeZ);
        PerlinNoiseKernels kernels = VectorX.PERLIN_NOISE.active();
        return geode.select(kernels == null ? ScalarPerlinNoiseKernels.INSTANCE : kernels, centers, noise, noiseMultiplier, outerLayer - MARGIN) ? geode : null;
    }

    // false if the noise is out of reach of the kernels
    private boolean select(PerlinNoiseKernels kernels, List<Pair<BlockPos, Integer>> centers, NormalNoise noise, double noiseMultiplier, double minSum) {
        int centerCount = centers.size();
        double[][] squaredY = new double[centerCount][sizeY];
        for (int i = 0; i < centerCount; i++) {
            int centerY = centers.get(i).getFirst().getY();
            for (int y = 0; y < sizeY; y++) {
                squaredY[i][y] = square(minY + y - centerY);
            }
        }
        PerlinColumn first = new PerlinColumn(sizeY);
        PerlinColumn second = new PerlinColumn(sizeY);
        for (int y = 0; y < sizeY; y++) {
            first.setY(y, minY + y);
            second.setY(y, (minY + y) * NormalNoise.INPUT_FACTOR);
        }

        double[] sums = new double[first.paddedSize()];
        // vanilla adds the noise once per center
        double noiseFactor = noiseMultiplier * centerCount;
        for (int x = 0; x < sizeX; x++) {
            for (int z = 0; z < sizeZ; z++) {
                Arrays.fill(sums, 0.0);
                if (!NoiseColumns.fillNormal(kernels, noise, minX + x, first, second, minZ + z, sums)) {
                    return false;
                }
                for (int y = 0; y < sizeY; y++) {
                    sums[y] *= noiseFactor;
                }
                for (int i = 0; i < centerCount; i++) {
                    BlockPos center = centers.get(i).getFirst();
                    double squaredXz = square(minX + x - center.getX()) + square(minZ + z - center.getZ());
                    addInverseDistances(sums, squaredY[i], squaredXz + centers.get(i).getSecond());
                }
                for (int y = 0; y < sizeY; y++) {
                    // not >=, NaN has to be kept like in vanilla
                    if (!(sums[y] < minSum)) {
                        blocks.set((z * sizeY + y) * sizeX + x);
                    }
                }
            }
        }
        return true;
    }

    // C2 vectorizes this loop
    private static void addInverseDistances(double[] sums, double[] squaredY, double squaredXz) {
        for (int y = 0; y < squaredY.length; y++) {
            sums[y] += 1.0 / Math.sqrt(squaredY[y] + squaredXz);
        }
    }

    private static double square(double value) {
        return value * value;
    }

    // Reuses the same mutable position, like vanilla.
    @Override
    public Iterator<BlockPos> iterator() {
        return new AbstractIterator<>() {
            private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
            private int next;

            @Override
            protected BlockPos computeNext() {
                int index = blocks.nextSetBit(next);
                if (index < 0) {
                    return endOfData();
                }
                next = index + 1;
                int slice = index / sizeX;
                return cursor.set(minX + index % sizeX, minY + slice % sizeY, minZ + slice / sizeY);
            }
        };
    }
}
