package xyz.blanchot.vectorx.biome;

import com.mojang.datafixers.util.Pair;
import net.minecraft.world.level.biome.Climate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import xyz.blanchot.vectorx.kernel.BiomeSearchKernels;
import xyz.blanchot.vectorx.kernel.BiomeTree;
import xyz.blanchot.vectorx.kernel.scalar.ScalarBiomeSearchKernels;
import xyz.blanchot.vectorx.kernel.simd.SimdBiomeSearchKernels;
import xyz.blanchot.vectorx.selftest.BiomeSearchSelfTest;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Tests run without Mixin, so the vanilla tree is read by reflection.
class BiomeSearchDifferentialTest {

    private static final BiomeSearchKernels[] BACKENDS = {ScalarBiomeSearchKernels.INSTANCE, SimdBiomeSearchKernels.INSTANCE};
    private static final long MAX_DISTANCE = (long) BiomeTree.MAX_AXIS_DISTANCE * BiomeTree.MAX_AXIS_DISTANCE;

    // Small ranges give many ties, 20000 is the game's, and some climates are out of reach past it.
    @ParameterizedTest
    @CsvSource({"20,3", "20,20000", "40,2", "300,1", "300,5", "300,20000", "300,60000", "3000,20", "3000,20000"})
    void matchesVanilla(int biomes, int range) throws ReflectiveOperationException {
        Random random = new Random(31L * biomes + range);
        for (BiomeSearchKernels kernels : BACKENDS) {
            Climate.ParameterList<Integer> list = randomList(random, biomes, range);
            BiomeTreeIndex index = BiomeTreeIndex.of(wrap(root(list)));
            assertTrue(index.isUsable());
            BiomeTreeLeaf previous = null;
            int found = 0;
            Climate.TargetPoint target = randomTarget(random, range);
            for (int search = 0; search < 5000; search++) {
                target = random.nextInt(8) == 0 ? randomTarget(random, range) : move(random, target, Math.max(1, range / 50));
                Integer expected = list.findValue(target);
                BiomeTreeLeaf closest = index.closestLeaf(kernels, previous, target);
                long distance = distance(list.values().get(expected).getFirst(), target);
                assertEquals(distance >= MAX_DISTANCE, closest == null);
                if (closest == null) {
                    previous = null;
                    list = copyWithoutPreviousResult(list);
                    index = BiomeTreeIndex.of(wrap(root(list)));
                } else {
                    found++;
                    assertEquals(expected, closest.vectorx$value(), () -> kernels.getClass().getSimpleName());
                    previous = closest;
                }
            }
            assertTrue(found > 1000);
        }
    }

    @Test
    void leavesClimatesTooFarFromAllBiomesToVanilla() {
        BiomeTree tree = new BiomeTree(new int[]{2}, new int[]{~0, ~1}, new int[2][2 * BiomeTree.AXES], new long[2]);
        for (BiomeSearchKernels kernels : BACKENDS) {
            for (long far : new long[]{BiomeTree.MAX_AXIS_DISTANCE, Integer.MAX_VALUE, Long.MAX_VALUE, Long.MIN_VALUE}) {
                assertEquals(BiomeSearchKernels.NOT_FOUND, kernels.closestLeaf(tree, BiomeTree.target(0, 0, 0, 0, far, 0), BiomeSearchKernels.NOT_FOUND));
                assertEquals(BiomeSearchKernels.NOT_FOUND, kernels.closestLeaf(tree, BiomeTree.target(far, far, far, far, far, far), 1));
            }
            assertEquals(0, kernels.closestLeaf(tree, BiomeTree.target(0, 0, 0, 0, BiomeTree.MAX_AXIS_DISTANCE - 2, 0), BiomeSearchKernels.NOT_FOUND));
            assertEquals(1, kernels.closestLeaf(tree, BiomeTree.target(0, 0, 0, 0, 0, 0), 1));
        }
    }

    // Vanilla doesn't build such a node today.
    @Test
    void handlesNodesWithLeavesAndNodes() {
        int[][] boxes = new int[5][2 * BiomeTree.AXES];
        int[] positions = {100, 0, 300, 0, 200};
        for (int i = 0; i < boxes.length; i++) {
            boxes[i][0] = boxes[i][1] = positions[i];
        }
        boxes[1][1] = 200;
        // root: leaf 0 at 100, a node with leaves 1 and 2 at 0 and 200, leaf 3 at 300
        BiomeTree tree = new BiomeTree(new int[]{3, 2}, new int[]{~0, 1, ~3, ~1, ~2}, boxes, new long[5]);
        for (BiomeSearchKernels kernels : BACKENDS) {
            for (int candidate = BiomeSearchKernels.NOT_FOUND; candidate < 4; candidate++) {
                assertEquals(0, kernels.closestLeaf(tree, BiomeTree.target(0, 0, 0, 0, 90, 0), candidate));
                assertEquals(1, kernels.closestLeaf(tree, BiomeTree.target(0, 0, 0, 0, 10, 0), candidate));
                assertEquals(2, kernels.closestLeaf(tree, BiomeTree.target(0, 0, 0, 0, 190, 0), candidate));
                assertEquals(3, kernels.closestLeaf(tree, BiomeTree.target(0, 0, 0, 0, 290, 0), candidate));
            }
        }
    }

    @Test
    void rejectsTreesItCannotRepresent() throws ReflectiveOperationException {
        Climate.Parameter zero = new Climate.Parameter(0, 0);
        assertTrue(BiomeTreeIndex.of(wrap(root(listWith(zero)))).isUsable());
        // too small
        assertFalse(BiomeTreeIndex.of(wrap(root(new Climate.ParameterList<>(List.of(Pair.of(point(zero), 0)))))).isUsable());
        assertFalse(BiomeTreeIndex.of(wrap(root(randomList(new Random(1), 6, 100)))).isUsable());
        assertFalse(BiomeTreeIndex.of(wrap(root(listWith(new Climate.Parameter(0, 1L << 40))))).isUsable());
        assertFalse(BiomeTreeIndex.of(wrap(root(listWith(new Climate.Parameter(1, 0))))).isUsable());
        assertTrue(BiomeTreeIndex.of(rootOfNodeWithLeaves(BiomeTree.MAX_CHILDREN)).isUsable());
        assertFalse(BiomeTreeIndex.of(rootOfNodeWithLeaves(BiomeTree.MAX_CHILDREN + 1)).isUsable());
        assertFalse(BiomeTreeIndex.of(null).isUsable());
        // as if the other mixins didn't apply
        assertFalse(BiomeTreeIndex.of(root(listWith(zero))).isUsable());
    }

    @Test
    void leavesUnknownPreviousResultsToVanilla() throws ReflectiveOperationException {
        Climate.ParameterList<Integer> list = randomList(new Random(1), 50, 100);
        BiomeTreeIndex index = BiomeTreeIndex.of(wrap(root(list)));
        BiomeTreeIndex other = BiomeTreeIndex.of(wrap(root(list)));
        Climate.TargetPoint target = new Climate.TargetPoint(0, 0, 0, 0, 0, 0);
        BiomeTreeLeaf leaf = index.closestLeaf(ScalarBiomeSearchKernels.INSTANCE, null, target);
        assertSame(leaf, index.closestLeaf(ScalarBiomeSearchKernels.INSTANCE, leaf, target));
        assertNull(other.closestLeaf(ScalarBiomeSearchKernels.INSTANCE, leaf, target));
        assertNull(index.closestLeaf(ScalarBiomeSearchKernels.INSTANCE, "not a leaf", target));
    }

    @Test
    void selfTestPasses() {
        BiomeSearchSelfTest.Result result = BiomeSearchSelfTest.run(ScalarBiomeSearchKernels.INSTANCE, SimdBiomeSearchKernels.INSTANCE);
        assertTrue(result.passed(), result.failureDescription());
    }

    // Climate.ParameterPoint.fitness
    private static long distance(Climate.ParameterPoint point, Climate.TargetPoint target) {
        return square(point.temperature().distance(target.temperature()))
                + square(point.humidity().distance(target.humidity()))
                + square(point.continentalness().distance(target.continentalness()))
                + square(point.erosion().distance(target.erosion()))
                + square(point.depth().distance(target.depth()))
                + square(point.weirdness().distance(target.weirdness()))
                + square(point.offset());
    }

    private static long square(long value) {
        return value * value;
    }

    private static Climate.ParameterList<Integer> randomList(Random random, int biomes, int range) {
        List<Pair<Climate.ParameterPoint, Integer>> values = new ArrayList<>();
        for (int biome = 0; biome < biomes; biome++) {
            values.add(Pair.of(
                    new Climate.ParameterPoint(
                            randomParameter(random, range), randomParameter(random, range), randomParameter(random, range),
                            randomParameter(random, range), randomParameter(random, range), randomParameter(random, range),
                            random.nextInt(4) == 0 ? random.nextInt(Math.min(range, 10000) + 1) : 0),
                    biome));
        }
        return new Climate.ParameterList<>(values);
    }

    private static Climate.Parameter randomParameter(Random random, int range) {
        long a = coordinate(random, range);
        long b = random.nextInt(4) == 0 ? a : coordinate(random, range);
        return new Climate.Parameter(Math.min(a, b), Math.max(a, b));
    }

    private static Climate.TargetPoint randomTarget(Random random, int range) {
        return new Climate.TargetPoint(
                coordinate(random, range), coordinate(random, range), coordinate(random, range),
                coordinate(random, range), coordinate(random, range), coordinate(random, range));
    }

    private static Climate.TargetPoint move(Random random, Climate.TargetPoint from, int step) {
        return new Climate.TargetPoint(
                from.temperature() + coordinate(random, step), from.humidity() + coordinate(random, step), from.continentalness() + coordinate(random, step),
                from.erosion() + coordinate(random, step), from.depth() + coordinate(random, step), from.weirdness() + coordinate(random, step));
    }

    private static long coordinate(Random random, int range) {
        return random.nextInt(2 * range + 1) - range;
    }

    private static Climate.ParameterList<Integer> copyWithoutPreviousResult(Climate.ParameterList<Integer> list) {
        return new Climate.ParameterList<>(list.values());
    }

    private static Climate.ParameterList<Integer> listWith(Climate.Parameter parameter) {
        List<Pair<Climate.ParameterPoint, Integer>> values = new ArrayList<>(randomList(new Random(1), 100, 100).values());
        values.add(Pair.of(point(parameter), values.size()));
        return new Climate.ParameterList<>(values);
    }

    private static BiomeTreeNode rootOfNodeWithLeaves(int count) {
        Climate.Parameter[] box = new Climate.Parameter[BiomeTree.AXES + 1];
        Arrays.fill(box, new Climate.Parameter(0, 0));
        Object[] leaves = new Object[count];
        Arrays.setAll(leaves, i -> new TestLeaf(box, i));
        return new TestSubTree(box, new Object[]{new TestSubTree(box, leaves), new TestLeaf(box, count)});
    }

    private static Climate.ParameterPoint point(Climate.Parameter parameter) {
        return new Climate.ParameterPoint(parameter, parameter, parameter, parameter, parameter, parameter, 0);
    }

    private static Object root(Climate.ParameterList<?> list) throws ReflectiveOperationException {
        return get(get(list, "index"), "root");
    }

    private static Object get(Object instance, String name) throws ReflectiveOperationException {
        Class<?> owner = instance.getClass();
        while (true) {
            try {
                Field field = owner.getDeclaredField(name);
                field.setAccessible(true);
                return field.get(instance);
            } catch (NoSuchFieldException e) {
                owner = owner.getSuperclass();
                if (owner == null) {
                    throw e;
                }
            }
        }
    }

    // What the mixins do in game.
    private static BiomeTreeNode wrap(Object node) throws ReflectiveOperationException {
        Climate.Parameter[] parameterSpace = (Climate.Parameter[]) get(node, "parameterSpace");
        if (node.getClass().getSimpleName().equals("Leaf")) {
            return new TestLeaf(parameterSpace, get(node, "value"));
        }
        Object[] children = (Object[]) get(node, "children");
        Object[] wrapped = new Object[children.length];
        for (int i = 0; i < children.length; i++) {
            wrapped[i] = wrap(children[i]);
        }
        return new TestSubTree(parameterSpace, wrapped);
    }

    private record TestSubTree(Climate.Parameter[] vectorx$parameterSpace, Object[] vectorx$children) implements BiomeTreeNode {
    }

    private static final class TestLeaf implements BiomeTreeLeaf {

        private final Climate.Parameter[] parameterSpace;
        private final Object value;
        private int ordinal;

        TestLeaf(Climate.Parameter[] parameterSpace, Object value) {
            this.parameterSpace = parameterSpace;
            this.value = value;
        }

        @Override
        public Climate.Parameter[] vectorx$parameterSpace() {
            return parameterSpace;
        }

        @Override
        public int vectorx$ordinal() {
            return ordinal;
        }

        @Override
        public void vectorx$setOrdinal(int ordinal) {
            this.ordinal = ordinal;
        }

        @Override
        public Object vectorx$value() {
            return value;
        }
    }
}
