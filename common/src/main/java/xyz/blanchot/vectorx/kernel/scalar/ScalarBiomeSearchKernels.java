package xyz.blanchot.vectorx.kernel.scalar;

import xyz.blanchot.vectorx.kernel.BiomeSearchKernels;
import xyz.blanchot.vectorx.kernel.BiomeTree;
import xyz.blanchot.vectorx.kernel.SelfDescribing;

public final class ScalarBiomeSearchKernels implements BiomeSearchKernels, SelfDescribing {

    public static final ScalarBiomeSearchKernels INSTANCE = new ScalarBiomeSearchKernels();

    private ScalarBiomeSearchKernels() {
    }

    @Override
    public int closestLeaf(BiomeTree tree, int[] target, int candidate) {
        return BiomeSearchKernels.leaf(search(tree, 0, target, BiomeSearchKernels.start(tree, target, candidate)));
    }

    private static long search(BiomeTree tree, int node, int[] target, long best) {
        int[] bounds = tree.bounds();
        int width = tree.width(node);
        int base = tree.bounds(node);
        int count = tree.childCount(node);
        for (int i = 0; i < count; i++) {
            int minDistance = BiomeSearchKernels.distance(best);
            int distance = bounds[base + 2 * BiomeTree.AXES * width + i];
            // Most boxes are ruled out by their first axes.
            for (int axis = 0; axis < BiomeTree.AXES && distance < minDistance; axis++) {
                int row = base + 2 * axis * width + i;
                distance += BiomeTree.axisDistanceSqr(bounds[row], bounds[row + width], target[axis]);
            }
            if (distance < minDistance) {
                int child = tree.child(node, i);
                best = child < 0 ? BiomeSearchKernels.best(distance, ~child) : search(tree, child, target, best);
            }
        }
        return best;
    }

    @Override
    public String describe() {
        return "scalar reference backend for the biome search";
    }
}
