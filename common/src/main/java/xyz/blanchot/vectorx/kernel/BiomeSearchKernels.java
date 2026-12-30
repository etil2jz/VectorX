package xyz.blanchot.vectorx.kernel;

public interface BiomeSearchKernels {

    int NOT_FOUND = -1;

    // Ties go to the candidate, then to the lowest leaf, like in vanilla.
    int closestLeaf(BiomeTree tree, int[] target, int candidate);

    // false if scalar is as fast on this CPU
    default boolean isWorthwhile() {
        return true;
    }

    static long best(int distance, int leaf) {
        return (long) distance << 32 | leaf & 0xFFFFFFFFL;
    }

    static int distance(long best) {
        return (int) (best >> 32);
    }

    static int leaf(long best) {
        return (int) best;
    }

    static long start(BiomeTree tree, int[] target, int candidate) {
        if (candidate != NOT_FOUND) {
            int distance = tree.leafDistance(candidate, target);
            if (distance < BiomeTree.UNREACHABLE) {
                return best(distance, candidate);
            }
        }
        return best(BiomeTree.UNREACHABLE, NOT_FOUND);
    }
}
