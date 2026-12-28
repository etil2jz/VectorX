package xyz.blanchot.vectorx.kernel.simd;

import jdk.incubator.vector.IntVector;
import jdk.incubator.vector.VectorOperators;
import jdk.incubator.vector.VectorSpecies;
import xyz.blanchot.vectorx.kernel.BiomeSearchKernels;
import xyz.blanchot.vectorx.kernel.BiomeTree;
import xyz.blanchot.vectorx.kernel.SelfDescribing;

/** Handles one child of a node per lane. */
public final class SimdBiomeSearchKernels implements BiomeSearchKernels, SelfDescribing {

    public static final SimdBiomeSearchKernels INSTANCE = new SimdBiomeSearchKernels();

    /** At most 512 bits: nodes are padded for vectors of up to {@link BiomeTree#STRIDE} lanes. */
    private static final VectorSpecies<Integer> SPECIES =
            IntVector.SPECIES_PREFERRED.length() <= BiomeTree.STRIDE ? IntVector.SPECIES_PREFERRED : IntVector.SPECIES_512;

    private SimdBiomeSearchKernels() {
    }

    @Override
    public int closestLeaf(BiomeTree tree, int[] target, int candidate) {
        return BiomeSearchKernels.leaf(search(tree, 0, target, BiomeSearchKernels.start(tree, target, candidate)));
    }

    /** Vectors stay in the methods it calls: here, the recursion would keep the JVM from compiling them well. */
    private static long search(BiomeTree tree, int node, int[] target, long best) {
        if (tree.isLeafParent(node)) {
            return closestChild(tree, node, target, best);
        }
        long closer = closerChildren(tree, node, target, BiomeSearchKernels.distance(best));
        while (closer != 0) {
            int i = Long.numberOfTrailingZeros(closer);
            closer &= closer - 1;
            int child = tree.child(node, i);
            long found = child < 0
                    ? BiomeSearchKernels.best(tree.leafDistance(~child, target), ~child)
                    : search(tree, child, target, best);
            if (found != best) {
                best = found;
                if (closer != 0) {
                    closer &= closerChildren(tree, node, target, BiomeSearchKernels.distance(best));
                }
            }
        }
        return best;
    }

    private static long closestChild(BiomeTree tree, int node, int[] target, long best) {
        int width = tree.width(node);
        int base = tree.bounds(node);
        for (int i = 0; i < width; i += SPECIES.length()) {
            IntVector distances = distances(tree.bounds(), base + i, width, target);
            int distance = distances.reduceLanes(VectorOperators.MIN);
            if (distance < BiomeSearchKernels.distance(best)) {
                best = BiomeSearchKernels.best(distance, ~tree.child(node, i + distances.compare(VectorOperators.EQ, distance).firstTrue()));
            }
        }
        return best;
    }

    /** @return one bit per child: whether it is closer than {@code minDistance} */
    private static long closerChildren(BiomeTree tree, int node, int[] target, int minDistance) {
        int width = tree.width(node);
        int base = tree.bounds(node);
        long closer = 0;
        for (int i = 0; i < width; i += SPECIES.length()) {
            closer |= distances(tree.bounds(), base + i, width, target).compare(VectorOperators.LT, minDistance).toLong() << i;
        }
        return closer;
    }

    private static IntVector distances(int[] bounds, int offset, int width, int[] target) {
        IntVector distances = IntVector.fromArray(SPECIES, bounds, offset + 2 * BiomeTree.AXES * width);
        for (int axis = 0; axis < BiomeTree.AXES; axis++) {
            int row = offset + 2 * axis * width;
            IntVector coordinate = IntVector.broadcast(SPECIES, target[axis]);
            IntVector above = coordinate.sub(IntVector.fromArray(SPECIES, bounds, row + width)).add(1);
            IntVector below = IntVector.fromArray(SPECIES, bounds, row).sub(coordinate);
            IntVector distance = above.max(below).max(0).min(BiomeTree.MAX_AXIS_DISTANCE);
            distances = distances.add(distance.mul(distance));
        }
        return distances;
    }

    /** With 4 lanes, in the tree of the overworld, it is no faster than the scalar backend with AVX, and 4 times slower with SSE alone. */
    @Override
    public boolean isWorthwhile() {
        return SPECIES.length() >= 8;
    }

    @Override
    public String describe() {
        return "species=" + SPECIES;
    }
}
