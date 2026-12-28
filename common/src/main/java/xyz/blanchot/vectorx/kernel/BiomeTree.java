package xyz.blanchot.vectorx.kernel;

import java.util.Objects;

/**
 * The search tree of a biome list, flattened so that a kernel compares a climate with all the children of a node at once.
 * Each node, leaf or not, is a box in a space of {@link #AXES} climate parameters. The distance to a box is the sum of
 * the squared distances along each axis, plus a constant that belongs to the box.
 *
 * <p>Distances are ints that cover the whole unsigned range, stored with an offset of {@code Integer.MIN_VALUE} so that
 * signed comparisons order them. To fit, the distance along an axis is capped at {@link #MAX_AXIS_DISTANCE}: the exact
 * value no longer matters past {@link #UNREACHABLE}, because kernels never pick such a leaf.
 */
public final class BiomeTree {

    /** Depth, weirdness, erosion, continentalness, humidity and temperature: the axes that rule out the most boxes first. */
    public static final int AXES = 6;
    /** The children of a node take a multiple of this many slots, so that whole vectors can be read. */
    public static final int STRIDE = 16;
    /** One bit of a {@code long} per child. */
    public static final int MAX_CHILDREN = 64;
    /** The largest value for which {@code (AXES + 1) * MAX_AXIS_DISTANCE^2} is below 2^32. */
    public static final int MAX_AXIS_DISTANCE = 24770;
    /** Distances from this one up are not exact. */
    public static final int UNREACHABLE = MAX_AXIS_DISTANCE * MAX_AXIS_DISTANCE + Integer.MIN_VALUE;
    /** Bounds and coordinates stay within this, so that subtracting one from the other cannot overflow. */
    public static final int MAX_COORDINATE = 1 << 29;

    /** Per axis: the lower bounds, then the upper bounds. After all axes: the constants. */
    private static final int ROWS = 2 * AXES + 1;

    private final int[] bounds;
    private final int[] children;
    private final int[] firstSlots;
    private final int[] childCounts;
    private final boolean[] leafParents;
    private final int[] leafNodes;
    private final int[] leafSlots;

    /**
     * @param childCounts for each node that is not a leaf, its number of children; node 0 is the root
     * @param children    the children of all nodes, one node after the other: the index of a node, or {@code ~leaf}. Leaves
     *                    are numbered in the order in which a depth-first search finds them
     * @param boxes       for each entry of {@code children}, the bounds of its box: {@code min, max} for each axis
     * @param constants   for each entry of {@code children}, the constant part of its distance
     */
    public BiomeTree(int[] childCounts, int[] children, int[][] boxes, long[] constants) {
        int slots = 0;
        this.childCounts = childCounts.clone();
        this.firstSlots = new int[childCounts.length];
        for (int node = 0; node < childCounts.length; node++) {
            Objects.checkIndex(childCounts[node] - 1, MAX_CHILDREN);
            this.firstSlots[node] = slots;
            slots += paddedWidth(childCounts[node]);
        }

        this.bounds = new int[Math.multiplyExact(slots, ROWS)];
        this.children = new int[slots];
        this.leafParents = new boolean[childCounts.length];
        int leaves = children.length - (childCounts.length - 1);
        this.leafNodes = new int[leaves];
        this.leafSlots = new int[leaves];
        int entry = 0;
        for (int node = 0; node < childCounts.length; node++) {
            int width = width(node);
            int base = bounds(node);
            this.leafParents[node] = true;
            for (int i = 0; i < width; i++) {
                if (i >= childCounts[node]) {
                    // Padding: out of reach, whatever the climate.
                    this.bounds[base + 2 * AXES * width + i] = UNREACHABLE;
                    continue;
                }
                int child = children[entry];
                this.children[this.firstSlots[node] + i] = child;
                if (child < 0) {
                    this.leafNodes[~child] = node;
                    this.leafSlots[~child] = i;
                } else {
                    this.leafParents[node] = false;
                }
                for (int axis = 0; axis < AXES; axis++) {
                    this.bounds[base + 2 * axis * width + i] = boxes[entry][2 * axis];
                    this.bounds[base + (2 * axis + 1) * width + i] = boxes[entry][2 * axis + 1];
                }
                this.bounds[base + 2 * AXES * width + i] = (int) Math.min(constants[entry] + Integer.MIN_VALUE, UNREACHABLE);
                entry++;
            }
        }
    }

    /** Converts a climate to the coordinates that kernels take. */
    public static int[] target(long temperature, long humidity, long continentalness, long erosion, long depth, long weirdness) {
        return new int[]{coordinate(depth), coordinate(weirdness), coordinate(erosion), coordinate(continentalness), coordinate(humidity), coordinate(temperature)};
    }

    /** Capping a coordinate leaves it out of reach of every box. */
    private static int coordinate(long value) {
        return (int) Math.clamp(value, -2L * MAX_COORDINATE + 1, 2L * MAX_COORDINATE - 1);
    }

    private static int paddedWidth(int childCount) {
        return (childCount + STRIDE - 1) / STRIDE * STRIDE;
    }

    /**
     * For the child {@code i} of a node, its bounds along {@code axis} are at {@code bounds(node) + 2 * axis * width(node) + i}
     * and {@code bounds(node) + (2 * axis + 1) * width(node) + i}, and its constant at {@code bounds(node) + 2 * AXES * width(node) + i}.
     */
    public int[] bounds() {
        return bounds;
    }

    public int bounds(int node) {
        return firstSlots[node] * ROWS;
    }

    public int childCount(int node) {
        return childCounts[node];
    }

    /** The number of children, plus the padding. */
    public int width(int node) {
        return paddedWidth(childCounts[node]);
    }

    /** @return a node, or {@code ~leaf} */
    public int child(int node, int i) {
        return children[firstSlots[node] + i];
    }

    /** @return true if all children of this node are leaves */
    public boolean isLeafParent(int node) {
        return leafParents[node];
    }

    public int leafCount() {
        return leafNodes.length;
    }

    public int leafDistance(int leaf, int[] target) {
        int node = leafNodes[leaf];
        int width = width(node);
        int slot = bounds(node) + leafSlots[leaf];
        int distance = bounds[slot + 2 * AXES * width];
        for (int axis = 0; axis < AXES; axis++) {
            distance += axisDistanceSqr(bounds[slot + 2 * axis * width], bounds[slot + (2 * axis + 1) * width], target[axis]);
        }
        return distance;
    }

    /** Vanilla also counts a distance of 1 to a climate that is exactly on the upper bound. */
    public static int axisDistanceSqr(int min, int max, int coordinate) {
        int distance = Math.min(Math.max(Math.max(coordinate - max + 1, min - coordinate), 0), MAX_AXIS_DISTANCE);
        return distance * distance;
    }
}
