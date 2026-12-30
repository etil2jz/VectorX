package xyz.blanchot.vectorx.kernel;

import java.util.Objects;

// Distances use the whole unsigned int range, offset by Integer.MIN_VALUE so that signed comparisons work.
public final class BiomeTree {

    // depth, weirdness, erosion, continentalness, humidity, temperature: most selective first
    public static final int AXES = 6;
    // nodes are padded to a multiple of this, to read whole vectors
    public static final int STRIDE = 16;
    // one bit of a long per child
    public static final int MAX_CHILDREN = 64;
    // largest value where (AXES + 1) * MAX_AXIS_DISTANCE^2 < 2^32
    public static final int MAX_AXIS_DISTANCE = 24770;
    // distances are not exact from here
    public static final int UNREACHABLE = MAX_AXIS_DISTANCE * MAX_AXIS_DISTANCE + Integer.MIN_VALUE;
    // keeps the subtractions from overflowing
    public static final int MAX_COORDINATE = 1 << 29;

    // lower then upper bounds of each axis, then the constants
    private static final int ROWS = 2 * AXES + 1;

    private final int[] bounds;
    private final int[] children;
    private final int[] firstSlots;
    private final int[] childCounts;
    private final boolean[] leafParents;
    private final int[] leafNodes;
    private final int[] leafSlots;

    // children: index of a node or ~leaf, with leaves numbered depth-first
    // boxes: min, max for each axis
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
                    // padding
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

    public static int[] target(long temperature, long humidity, long continentalness, long erosion, long depth, long weirdness) {
        return new int[]{coordinate(depth), coordinate(weirdness), coordinate(erosion), coordinate(continentalness), coordinate(humidity), coordinate(temperature)};
    }

    // Still out of reach of every box once clamped.
    private static int coordinate(long value) {
        return (int) Math.clamp(value, -2L * MAX_COORDINATE + 1, 2L * MAX_COORDINATE - 1);
    }

    private static int paddedWidth(int childCount) {
        return (childCount + STRIDE - 1) / STRIDE * STRIDE;
    }

    public int[] bounds() {
        return bounds;
    }

    public int bounds(int node) {
        return firstSlots[node] * ROWS;
    }

    public int childCount(int node) {
        return childCounts[node];
    }

    public int width(int node) {
        return paddedWidth(childCounts[node]);
    }

    // index of a node, or ~leaf
    public int child(int node, int i) {
        return children[firstSlots[node] + i];
    }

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

    // The + 1 is from vanilla: the upper bound itself is at a distance of 1.
    public static int axisDistanceSqr(int min, int max, int coordinate) {
        int distance = Math.min(Math.max(Math.max(coordinate - max + 1, min - coordinate), 0), MAX_AXIS_DISTANCE);
        return distance * distance;
    }
}
