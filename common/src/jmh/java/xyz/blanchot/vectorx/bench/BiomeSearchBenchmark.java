package xyz.blanchot.vectorx.bench;

import com.mojang.datafixers.util.Pair;
import net.minecraft.world.level.biome.Climate;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Level;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OperationsPerInvocation;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;
import xyz.blanchot.vectorx.kernel.BiomeSearchKernels;
import xyz.blanchot.vectorx.kernel.BiomeTree;
import xyz.blanchot.vectorx.kernel.scalar.ScalarBiomeSearchKernels;
import xyz.blanchot.vectorx.kernel.simd.SimdBiomeSearchKernels;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.concurrent.TimeUnit;

/**
 * Time per search in the real vanilla tree, built from as many biome entries as the overworld has. The entries and the
 * climates are random, so the times are not those of the game, where a search starts much closer to its result.
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@State(Scope.Thread)
@Warmup(iterations = 5, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(1)
public class BiomeSearchBenchmark {

    private static final int ENTRIES = 7595;
    private static final int SEARCHES = 4096;

    private Climate.ParameterList<Integer> list;
    private BiomeTree tree;
    private final Climate.TargetPoint[] targets = new Climate.TargetPoint[SEARCHES];

    @Setup(Level.Trial)
    public void setup() throws ReflectiveOperationException {
        Random random = new Random(42);
        List<Pair<Climate.ParameterPoint, Integer>> values = new ArrayList<>();
        for (int entry = 0; entry < ENTRIES; entry++) {
            values.add(Pair.of(new Climate.ParameterPoint(span(random), span(random), span(random), span(random), depth(random), span(random), 0), entry));
        }
        list = new Climate.ParameterList<>(values);
        tree = flatten(get(get(list, "index"), "root"));

        long[] climate = new long[6];
        for (int search = 0; search < SEARCHES; search++) {
            for (int axis = 0; axis < climate.length; axis++) {
                climate[axis] = search % 64 == 0 ? random.nextInt(20001) - 10000 : climate[axis] + random.nextInt(201) - 100;
            }
            targets[search] = new Climate.TargetPoint(climate[0], climate[1], climate[2], climate[3], climate[4], climate[5]);
        }
    }

    @Benchmark
    @OperationsPerInvocation(SEARCHES)
    public int vanilla() {
        int sum = 0;
        for (Climate.TargetPoint target : targets) {
            sum += list.findValue(target);
        }
        return sum;
    }

    @Benchmark
    @OperationsPerInvocation(SEARCHES)
    public int scalar() {
        return search(ScalarBiomeSearchKernels.INSTANCE);
    }

    @Benchmark
    @OperationsPerInvocation(SEARCHES)
    public int vector() {
        return search(SimdBiomeSearchKernels.INSTANCE);
    }

    private int search(BiomeSearchKernels kernels) {
        int sum = 0;
        int closest = BiomeSearchKernels.NOT_FOUND;
        for (Climate.TargetPoint target : targets) {
            closest = kernels.closestLeaf(
                    tree,
                    BiomeTree.target(target.temperature(), target.humidity(), target.continentalness(), target.erosion(), target.depth(), target.weirdness()),
                    closest);
            sum += closest;
        }
        return sum;
    }

    private static Climate.Parameter span(Random random) {
        int min = random.nextInt(18001) - 10000;
        return new Climate.Parameter(min, min + 500 + random.nextInt(4000));
    }

    /** Most biomes of the overworld are on the surface, or just below it. */
    private static Climate.Parameter depth(Random random) {
        int depth = random.nextInt(2) * 10000;
        return new Climate.Parameter(depth, depth);
    }

    private static BiomeTree flatten(Object root) throws ReflectiveOperationException {
        List<Object[]> nodes = new ArrayList<>();
        List<int[]> children = new ArrayList<>();
        addNode(root, nodes, children, new int[1]);
        List<int[]> boxes = new ArrayList<>();
        for (Object[] node : nodes) {
            for (Object child : node) {
                Climate.Parameter[] p = (Climate.Parameter[]) get(child, "parameterSpace");
                int[] box = new int[2 * BiomeTree.AXES];
                int axis = 0;
                for (int parameter : new int[]{4, 5, 3, 2, 1, 0}) {
                    box[axis++] = (int) p[parameter].min();
                    box[axis++] = (int) p[parameter].max();
                }
                boxes.add(box);
            }
        }
        long[] constants = new long[boxes.size()];
        Arrays.fill(constants, 1);
        return new BiomeTree(
                nodes.stream().mapToInt(node -> node.length).toArray(),
                children.stream().flatMapToInt(Arrays::stream).toArray(),
                boxes.toArray(int[][]::new),
                constants);
    }

    private static void addNode(Object node, List<Object[]> nodes, List<int[]> children, int[] leaves) throws ReflectiveOperationException {
        Object[] nodeChildren = (Object[]) get(node, "children");
        int[] indices = new int[nodeChildren.length];
        nodes.add(nodeChildren);
        children.add(indices);
        for (int i = 0; i < nodeChildren.length; i++) {
            if (nodeChildren[i].getClass().getSimpleName().equals("Leaf")) {
                indices[i] = ~leaves[0]++;
            } else {
                indices[i] = nodes.size();
                addNode(nodeChildren[i], nodes, children, leaves);
            }
        }
    }

    private static Object get(Object instance, String name) throws ReflectiveOperationException {
        for (Class<?> owner = instance.getClass(); ; owner = owner.getSuperclass()) {
            for (Field field : owner.getDeclaredFields()) {
                if (field.getName().equals(name)) {
                    field.setAccessible(true);
                    return field.get(instance);
                }
            }
        }
    }
}
