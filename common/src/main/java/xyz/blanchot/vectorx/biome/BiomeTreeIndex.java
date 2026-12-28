package xyz.blanchot.vectorx.biome;

import net.minecraft.world.level.biome.Climate;
import xyz.blanchot.vectorx.kernel.BiomeSearchKernels;
import xyz.blanchot.vectorx.kernel.BiomeTree;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** A vanilla biome tree along with its flattened version. Immutable, so threads can share it without synchronization. */
public final class BiomeTreeIndex {

    /**
     * The metric that vanilla always searches with, once it has been seen. The hook leaves searches with any other one to
     * vanilla.
     */
    public static Object vanillaMetric;

    /** Null if the tree is too small to gain anything, or has an unexpected shape: vanilla then handles all searches. */
    private final BiomeTree tree;
    private final BiomeTreeLeaf[] leaves;

    private BiomeTreeIndex(BiomeTree tree, BiomeTreeLeaf[] leaves) {
        this.tree = tree;
        this.leaves = leaves;
    }

    public static BiomeTreeIndex of(Object root) {
        Flattener flattener = new Flattener();
        return flattener.flatten(root)
                ? new BiomeTreeIndex(flattener.build(), flattener.leaves.toArray(BiomeTreeLeaf[]::new))
                : new BiomeTreeIndex(null, null);
    }

    public boolean isUsable() {
        return tree != null;
    }

    /**
     * @param previous the previous result, or null
     * @return null if vanilla must do this search
     */
    public BiomeTreeLeaf closestLeaf(BiomeSearchKernels kernels, Object previous, Climate.TargetPoint target) {
        int candidate = BiomeSearchKernels.NOT_FOUND;
        if (previous != null) {
            if (!(previous instanceof BiomeTreeLeaf leaf)) {
                return null;
            }
            candidate = leaf.vectorx$ordinal();
            if (candidate < 0 || candidate >= leaves.length || leaves[candidate] != leaf) {
                return null;
            }
        }
        int closest = kernels.closestLeaf(
                tree,
                BiomeTree.target(target.temperature(), target.humidity(), target.continentalness(), target.erosion(), target.depth(), target.weirdness()),
                candidate);
        return closest == BiomeSearchKernels.NOT_FOUND ? null : leaves[closest];
    }

    private static final class Flattener {

        /** Where {@link BiomeTree} expects each of the axes of {@code Climate.ParameterPoint}, except the offset. */
        private static final int[] AXES = {5, 4, 3, 2, 0, 1};
        private static final int OFFSET = 6;

        private final List<BiomeTreeLeaf> leaves = new ArrayList<>();
        private final List<int[]> children = new ArrayList<>();
        private final List<int[][]> boxes = new ArrayList<>();
        private final List<long[]> constants = new ArrayList<>();

        /** @return false if the tree must be left to vanilla */
        boolean flatten(Object root) {
            return root instanceof BiomeTreeNode node
                    && node.vectorx$children() != null
                    && addNode(node.vectorx$children())
                    // A single node: the few biomes of the nether are found as fast without a kernel.
                    && children.size() > 1;
        }

        private boolean addNode(Object[] nodes) {
            if (nodes.length == 0 || nodes.length > BiomeTree.MAX_CHILDREN) {
                return false;
            }
            int[] nodeChildren = new int[nodes.length];
            int[][] nodeBoxes = new int[nodes.length][2 * BiomeTree.AXES];
            long[] nodeConstants = new long[nodes.length];
            children.add(nodeChildren);
            boxes.add(nodeBoxes);
            constants.add(nodeConstants);
            for (int i = 0; i < nodes.length; i++) {
                if (!(nodes[i] instanceof BiomeTreeNode node) || !addBox(node.vectorx$parameterSpace(), nodeBoxes[i])) {
                    return false;
                }
                // The climate of a position always has an offset of 0.
                long offsetDistance = Math.min(distanceToZero(node.vectorx$parameterSpace()[OFFSET]), BiomeTree.MAX_AXIS_DISTANCE);
                nodeConstants[i] = offsetDistance * offsetDistance;

                Object[] grandchildren = node.vectorx$children();
                if (grandchildren != null) {
                    nodeChildren[i] = children.size();
                    if (!addNode(grandchildren)) {
                        return false;
                    }
                } else if (node instanceof BiomeTreeLeaf leaf) {
                    nodeChildren[i] = ~leaves.size();
                    leaf.vectorx$setOrdinal(leaves.size());
                    leaves.add(leaf);
                } else {
                    return false;
                }
            }
            return true;
        }

        private static boolean addBox(Climate.Parameter[] parameters, int[] box) {
            if (parameters.length != BiomeTree.AXES + 1) {
                return false;
            }
            for (Climate.Parameter parameter : parameters) {
                if (parameter.min() > parameter.max() || parameter.min() < -BiomeTree.MAX_COORDINATE || parameter.max() > BiomeTree.MAX_COORDINATE) {
                    return false;
                }
            }
            for (int axis = 0; axis < BiomeTree.AXES; axis++) {
                box[2 * AXES[axis]] = (int) parameters[axis].min();
                box[2 * AXES[axis] + 1] = (int) parameters[axis].max();
            }
            return true;
        }

        private static long distanceToZero(Climate.Parameter parameter) {
            return parameter.distance(0L);
        }

        BiomeTree build() {
            return new BiomeTree(
                    children.stream().mapToInt(nodeChildren -> nodeChildren.length).toArray(),
                    children.stream().flatMapToInt(Arrays::stream).toArray(),
                    boxes.stream().flatMap(Arrays::stream).toArray(int[][]::new),
                    constants.stream().flatMapToLong(Arrays::stream).toArray());
        }
    }
}
