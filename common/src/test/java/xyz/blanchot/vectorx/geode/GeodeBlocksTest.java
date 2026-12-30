package xyz.blanchot.vectorx.geode;

import com.mojang.datafixers.util.Pair;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.synth.Noise;
import net.minecraft.world.level.levelgen.synth.NormalNoise;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Compares the blocks found with those that the loop of {@code GeodeFeature.place} does not skip. */
class GeodeBlocksTest {

    private static final int WORLD_LIMIT = 29_999_000;

    @Test
    void findsTheBlocksOfVanillaGeodes() {
        Random random = new Random(1);
        int kept = 0;
        int found = 0;
        for (int i = 0; i < 60; i++) {
            Noise noise = noise(random.nextLong());
            BlockPos origin = randomOrigin(random, i % 3 == 0 ? WORLD_LIMIT : 100_000);
            int centerCount = 3 + random.nextInt(2);
            List<Pair<BlockPos, Integer>> centers = new ArrayList<>();
            for (int j = 0; j < centerCount; j++) {
                centers.add(Pair.of(origin.offset(4 + random.nextInt(3), 4 + random.nextInt(3), 4 + random.nextInt(3)), 1 + random.nextInt(2)));
            }
            double outerCrust = 1.0 / Math.sqrt(4.2 + centerCount / 6.0);
            List<BlockPos> expected = vanilla(origin.offset(-16, -16, -16), origin.offset(16, 16, 16), centers, noise, 0.05, outerCrust);
            List<BlockPos> actual = found(origin.offset(-16, -16, -16), origin.offset(16, 16, 16), centers, noise, 0.05, outerCrust);
            assertKeeps(expected, actual);
            kept += expected.size();
            found += actual.size();
        }
        assertTrue(kept > 0);
        // The margin must not let many more blocks through.
        assertTrue(found - kept <= kept / 100, found + " blocks found for " + kept);
    }

    @Test
    void findsTheBlocksOfUnusualGeodes() {
        Random random = new Random(2);
        for (int i = 0; i < 400; i++) {
            Noise noise = noise(random.nextLong());
            BlockPos origin = randomOrigin(random, 100_000);
            // The corners come in any order, and the box is rarely a cube.
            BlockPos from = origin.offset(random.nextInt(41) - 20, random.nextInt(41) - 20, random.nextInt(41) - 20);
            BlockPos to = origin.offset(random.nextInt(41) - 20, random.nextInt(41) - 20, random.nextInt(41) - 20);
            List<Pair<BlockPos, Integer>> centers = new ArrayList<>();
            int centerCount = random.nextInt(21);
            for (int j = 0; j < centerCount; j++) {
                // Without an offset, the sum of the center itself is infinite.
                centers.add(Pair.of(origin.offset(random.nextInt(21), random.nextInt(21), random.nextInt(21)), random.nextInt(11)));
            }
            double noiseMultiplier = random.nextInt(4) == 0 ? 0.0 : random.nextDouble();
            double outerCrust = random.nextInt(20) == 0 ? Double.NaN : random.nextDouble() * 2.0;
            assertKeeps(
                    vanilla(from, to, centers, noise, noiseMultiplier, outerCrust),
                    found(from, to, centers, noise, noiseMultiplier, outerCrust));
        }
    }

    @Test
    void visitsBlocksInVanillaOrder() {
        BlockPos from = new BlockPos(3, -7, 11);
        BlockPos to = new BlockPos(-2, 1, 4);
        List<BlockPos> all = copy(BlockPos.betweenClosed(from, to));

        // Every sum is above this limit.
        assertEquals(all, found(from, to, List.of(), noise(3), 0.0, -1.0));
        assertEquals(List.of(), found(from, to, List.of(), noise(3), 0.0, 1.0));
    }

    @Test
    void leavesHugeBoxesToVanilla() {
        BlockPos from = new BlockPos(0, 0, 0);
        assertNull(GeodeBlocks.find(from, new BlockPos(63, 63, 64), List.of(), noise(4), 0.05, 0.5));
        assertNotNull(GeodeBlocks.find(from, new BlockPos(63, 63, 63), List.of(), noise(4), 0.05, 0.5));
        // The product would be 0 as an int, and the side of the second box negative.
        assertNull(GeodeBlocks.find(from, new BlockPos(65535, 65535, 65535), List.of(), noise(4), 0.05, 0.5));
        assertNull(GeodeBlocks.find(new BlockPos(Integer.MIN_VALUE, 0, 0), new BlockPos(Integer.MAX_VALUE, 0, 0), List.of(), noise(4), 0.05, 0.5));
    }

    /** All the blocks of vanilla must be there, in the same order. It skips the others by itself. */
    private static void assertKeeps(List<BlockPos> expected, List<BlockPos> actual) {
        List<BlockPos> kept = new ArrayList<>(actual);
        kept.retainAll(new HashSet<>(expected));
        assertEquals(expected, kept);
    }

    /** The loop of {@code GeodeFeature.place}, up to the choice of the layer. */
    private static List<BlockPos> vanilla(BlockPos from, BlockPos to, List<Pair<BlockPos, Integer>> centers, Noise noise, double noiseMultiplier, double outerCrust) {
        List<BlockPos> blocks = new ArrayList<>();
        for (BlockPos block : BlockPos.betweenClosed(from, to)) {
            double noiseOffset = noise.get(block.getX(), block.getY(), block.getZ()) * noiseMultiplier;
            double sum = 0.0;
            for (Pair<BlockPos, Integer> center : centers) {
                sum += Mth.invSqrt(block.distSqr(center.getFirst()) + center.getSecond().intValue()) + noiseOffset;
            }
            if (!(sum < outerCrust)) {
                blocks.add(block.immutable());
            }
        }
        return blocks;
    }

    private static List<BlockPos> found(BlockPos from, BlockPos to, List<Pair<BlockPos, Integer>> centers, Noise noise, double noiseMultiplier, double outerCrust) {
        return copy(GeodeBlocks.find(from, to, centers, noise, noiseMultiplier, outerCrust));
    }

    private static List<BlockPos> copy(Iterable<BlockPos> blocks) {
        List<BlockPos> copy = new ArrayList<>();
        blocks.forEach(block -> copy.add(block.immutable()));
        return copy;
    }

    private static BlockPos randomOrigin(Random random, int limit) {
        return new BlockPos(random.nextInt(2 * limit) - limit, random.nextInt(90) - 60, random.nextInt(2 * limit) - limit);
    }

    private static Noise noise(long seed) {
        return NormalNoise.createParity(-4, 1.0).create(new WorldgenRandom(new LegacyRandomSource(seed)));
    }
}
