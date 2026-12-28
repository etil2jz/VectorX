package xyz.blanchot.vectorx.selftest;

import xyz.blanchot.vectorx.kernel.BiomeSearchKernels;
import xyz.blanchot.vectorx.kernel.BiomeTree;

import java.util.Random;

public final class BiomeSearchSelfTest {

    private static final long SEED = 0x42494F534541L; // "BIOSEA"
    private static final int[] CHILD_COUNTS = {1, 5, 16, 19, 33, 64};
    private static final int SEARCHES = 200;

    private BiomeSearchSelfTest() {
    }

    public static Result run(BiomeSearchKernels scalar, BiomeSearchKernels vector) {
        try {
            Random random = new Random(SEED);
            for (int childCount : CHILD_COUNTS) {
                // From climates that are often at the same distance from several biomes, to the range of the game and past it.
                for (int range : new int[]{3, 20000, 60000}) {
                    compare(random, childCount, range, scalar, vector);
                }
            }
            return Result.ok();
        } catch (SelfTestFailure e) {
            return Result.fail(e.getMessage());
        } catch (Throwable t) {
            // Errors included: a Vector API mismatch only shows up as a LinkageError on the first kernel call.
            return Result.fail("unexpected exception: " + t);
        }
    }

    private static void compare(Random random, int childCount, int range, BiomeSearchKernels scalar, BiomeSearchKernels vector) {
        BiomeTree tree = randomTree(random, childCount, range);
        int candidate = BiomeSearchKernels.NOT_FOUND;
        for (int search = 0; search < SEARCHES; search++) {
            int[] target = BiomeTree.target(
                    coordinate(random, range), coordinate(random, range), coordinate(random, range),
                    coordinate(random, range), coordinate(random, range), coordinate(random, range));
            int scalarLeaf = scalar.closestLeaf(tree, target, candidate);
            int vectorLeaf = vector.closestLeaf(tree, target, candidate);
            if (scalarLeaf != vectorLeaf) {
                throw new SelfTestFailure("children=" + childCount + " range=" + range + " search=" + search + ": scalar=" + scalarLeaf + " vector=" + vectorLeaf);
            }
            candidate = scalarLeaf;
        }
    }

    /** A root with {@code childCount} nodes of as many leaves, each node being the smallest box around its leaves. */
    private static BiomeTree randomTree(Random random, int childCount, int range) {
        int nodes = childCount + 1;
        int[] childCounts = new int[nodes];
        int[] children = new int[nodes * childCount];
        int[][] boxes = new int[children.length][2 * BiomeTree.AXES];
        long[] constants = new long[children.length];
        for (int node = 1; node < nodes; node++) {
            childCounts[node] = childCount;
            children[node - 1] = node;
            constants[node - 1] = Long.MAX_VALUE;
            for (int i = 0; i < childCount; i++) {
                int leaf = node * childCount + i;
                children[leaf] = ~(leaf - childCount);
                constants[leaf] = random.nextInt(3);
                constants[node - 1] = Math.min(constants[node - 1], constants[leaf]);
                for (int axis = 0; axis < BiomeTree.AXES; axis++) {
                    int a = (int) coordinate(random, range);
                    int b = (int) coordinate(random, range);
                    int min = boxes[leaf][2 * axis] = Math.min(a, b);
                    int max = boxes[leaf][2 * axis + 1] = Math.max(a, b);
                    boxes[node - 1][2 * axis] = i == 0 ? min : Math.min(boxes[node - 1][2 * axis], min);
                    boxes[node - 1][2 * axis + 1] = i == 0 ? max : Math.max(boxes[node - 1][2 * axis + 1], max);
                }
            }
        }
        childCounts[0] = childCount;
        return new BiomeTree(childCounts, children, boxes, constants);
    }

    private static long coordinate(Random random, int range) {
        return random.nextInt(2 * range + 1) - range;
    }

    public record Result(boolean passed, String failureDescription) {
        static Result ok() {
            return new Result(true, null);
        }

        static Result fail(String description) {
            return new Result(false, description);
        }
    }

    private static final class SelfTestFailure extends RuntimeException {
        SelfTestFailure(String message) {
            super(message);
        }
    }
}
