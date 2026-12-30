package xyz.blanchot.vectorx.geode;

import com.google.common.collect.AbstractIterator;
import com.mojang.datafixers.util.Pair;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.synth.Noise;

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
    // same order as BlockPos.betweenClosed
    private final BitSet blocks;

    private GeodeBlocks(DensityVolume volume, BitSet blocks) {
        this.minX = volume.minBlockX();
        this.minY = volume.minBlockY();
        this.minZ = volume.minBlockZ();
        this.sizeX = volume.sizeX();
        this.sizeY = volume.sizeY();
        this.blocks = blocks;
    }

    public static GeodeBlocks find(BlockPos from, BlockPos to, List<Pair<BlockPos, Integer>> centers, Noise noise, double noiseMultiplier, double outerCrust) {
        long sizeX = Math.abs((long) to.getX() - from.getX()) + 1;
        long sizeY = Math.abs((long) to.getY() - from.getY()) + 1;
        long sizeZ = Math.abs((long) to.getZ() - from.getZ()) + 1;
        // check each side first so the product can't overflow
        if (sizeX > MAX_BLOCKS || sizeY > MAX_BLOCKS || sizeZ > MAX_BLOCKS || sizeX * sizeY * sizeZ > MAX_BLOCKS) {
            return null;
        }
        DensityVolume volume = new DensityVolume(
                (int) sizeX, (int) sizeY, (int) sizeZ,
                Math.min(from.getX(), to.getX()), Math.min(from.getY(), to.getY()), Math.min(from.getZ(), to.getZ()),
                1, 1, 1);
        DensityBuffer noises = DensityBuffer.createUnpooled(volume.size());
        noise.addToVolume(noises, volume, 1.0, 1.0, 1.0F);
        return new GeodeBlocks(volume, select(volume, noises, centers, noiseMultiplier, outerCrust - MARGIN));
    }

    private static BitSet select(DensityVolume volume, DensityBuffer noises, List<Pair<BlockPos, Integer>> centers, double noiseMultiplier, double minSum) {
        int sizeX = volume.sizeX();
        int sizeY = volume.sizeY();
        int centerCount = centers.size();
        double[][] squaredY = new double[centerCount][sizeY];
        for (int i = 0; i < centerCount; i++) {
            int centerY = centers.get(i).getFirst().getY();
            for (int y = 0; y < sizeY; y++) {
                squaredY[i][y] = square(volume.blockY(y) - centerY);
            }
        }

        BitSet blocks = new BitSet(volume.size());
        double[] sums = new double[sizeY];
        // vanilla adds the noise once per center
        double noiseFactor = noiseMultiplier * centerCount;
        int index = 0;
        for (int x = 0; x < sizeX; x++) {
            for (int z = 0; z < volume.sizeZ(); z++) {
                for (int y = 0; y < sizeY; y++) {
                    sums[y] = noises.get(index++) * noiseFactor;
                }
                for (int i = 0; i < centerCount; i++) {
                    BlockPos center = centers.get(i).getFirst();
                    double squaredXz = square(volume.blockX(x) - center.getX()) + square(volume.blockZ(z) - center.getZ());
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
        return blocks;
    }

    // C2 vectorizes this loop
    private static void addInverseDistances(double[] sums, double[] squaredY, double squaredXz) {
        for (int y = 0; y < sums.length; y++) {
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
