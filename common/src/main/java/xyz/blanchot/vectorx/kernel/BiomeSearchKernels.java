package xyz.blanchot.vectorx.kernel;

/** Finds the biome whose climate is the closest to the one of a position. */
public interface BiomeSearchKernels {

    /** No leaf is close enough for its distance to be exact. */
    int NOT_FOUND = -1;

    /**
     * Finds the closest leaf to {@code target}. At the same distance, {@code candidate} wins, then the lowest leaf: this is
     * what vanilla finds, since it starts from its previous result and only replaces it with a strictly closer leaf.
     *
     * @param target    see {@link BiomeTree#target}
     * @param candidate a leaf that is likely to be the closest one, or {@link #NOT_FOUND}
     * @return a leaf, or {@link #NOT_FOUND}
     */
    int closestLeaf(BiomeTree tree, int[] target, int candidate);

    /** @return false if the scalar backend is as fast as this one on the current CPU */
    default boolean isWorthwhile() {
        return true;
    }

    /** What a search knows so far: the closest leaf and its distance, in a single value. */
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
