package xyz.blanchot.vectorx.kernel;

import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.synth.GradientNoise;
import net.minecraft.world.level.levelgen.synth.PerlinNoise;
import net.minecraft.world.level.levelgen.synth.SmearedPerlinNoise;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import xyz.blanchot.vectorx.kernel.scalar.ScalarPerlinNoiseKernels;
import xyz.blanchot.vectorx.kernel.simd.SimdPerlinNoiseKernels;
import xyz.blanchot.vectorx.selftest.PerlinNoiseSelfTest;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Compares both backends with Minecraft's own classes, which run unmodified here: no Mixin is applied in this JVM. */
class PerlinNoiseDifferentialTest {

    private static final PerlinNoiseKernels SCALAR = ScalarPerlinNoiseKernels.INSTANCE;
    private static final PerlinNoiseKernels VECTOR = SimdPerlinNoiseKernels.INSTANCE;

    private static final double[] XZ_SCALES = {0.0, 0.0005, 0.01, 0.25, 1.0, 171.103, -0.37};
    private static final double[] Y_SCALES = {0.0, 0.0005, 0.005, 0.03, 0.125, 0.4, 1.0, 85.5515, -0.21};

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 4, 5, 7, 8, 9, 15, 16, 17, 31, 32, 33, 49, 96, 384})
    void perlinMatchesVanilla(int sizeY) throws ReflectiveOperationException {
        Random random = new Random(sizeY);
        for (double xzScale : XZ_SCALES) {
            for (double yScale : Y_SCALES) {
                compareWithVanilla(new PerlinNoise(new LegacyRandomSource(random.nextLong())), 0.0, randomVolume(random, sizeY), xzScale, yScale, random);
            }
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 5, 8, 9, 16, 17, 33, 49, 96})
    void smearedPerlinMatchesVanilla(int sizeY) throws ReflectiveOperationException {
        Random random = new Random(sizeY);
        for (double xzScale : XZ_SCALES) {
            for (double yScale : Y_SCALES) {
                // BlendedNoise smears by 4 to 8 times the y scale; the others exercise the limits of the rounding.
                for (double smearY : new double[]{yScale * 8.0, yScale * 4.0, 0.1, 1.0E-3, 0.0}) {
                    compareWithVanilla(new SmearedPerlinNoise(new LegacyRandomSource(random.nextLong()), smearY), smearY, randomVolume(random, sizeY), xzScale, yScale, random);
                }
            }
        }
    }

    @Test
    void coordinatesBeyondTheRoundOffWrapLikeVanilla() throws ReflectiveOperationException {
        Random random = new Random(7);
        for (int min : new int[]{16_777_200, -16_777_232, 29_999_984, -30_000_000}) {
            for (double scale : new double[]{1.0, 1.9, 684.412}) {
                DensityVolume volume = new DensityVolume(5, 49, 5, min, -64, -min, 4, 8, 4);
                compareWithVanilla(new PerlinNoise(new LegacyRandomSource(min)), 0.0, volume, scale, scale, random);
                compareWithVanilla(new SmearedPerlinNoise(new LegacyRandomSource(min), scale * 8.0), scale * 8.0, volume, scale, scale, random);
            }
        }
    }

    @Test
    void selfTestPasses() {
        PerlinNoiseSelfTest.Result result = PerlinNoiseSelfTest.run(SCALAR, VECTOR);
        assertTrue(result.passed(), result.failureDescription());
    }

    @Test
    void valuesAreUntouchedWhenTheKernelThrows() {
        PerlinGrid grid = grid(5, 49, 5);
        for (PerlinNoiseKernels kernels : new PerlinNoiseKernels[]{SCALAR, VECTOR}) {
            float[] tooShort = new float[grid.size() - 1];
            assertThrows(IndexOutOfBoundsException.class, () -> kernels.addNoise(tooShort, new byte[256], grid, 1.0F));
            assertArrayEquals(new float[grid.size() - 1], tooShort);

            // Truncated table: only fails once the computation is under way.
            byte[] perms = new byte[200];
            Arrays.fill(perms, (byte) 199);
            float[] values = new float[grid.size()];
            assertThrows(IndexOutOfBoundsException.class, () -> kernels.addNoise(values, perms, grid, 1.0F));
            assertArrayEquals(new float[grid.size()], values);
        }
    }

    @Test
    void valuesPastTheGridAreUntouched() {
        PerlinGrid grid = grid(2, 17, 3);
        for (PerlinNoiseKernels kernels : new PerlinNoiseKernels[]{SCALAR, VECTOR}) {
            float[] values = new float[grid.size() + 32];
            byte[] perms = new byte[256];
            new Random(3).nextBytes(perms);
            kernels.addNoise(values, perms, grid, 1.0F);
            for (int i = grid.size(); i < values.length; i++) {
                assertEquals(0.0F, values[i]);
            }
        }
    }

    @Test
    void nullArgumentsThrowIdenticallyOnBothBackends() {
        PerlinGrid grid = grid(1, 32, 1);
        for (PerlinNoiseKernels kernels : new PerlinNoiseKernels[]{SCALAR, VECTOR}) {
            assertThrows(NullPointerException.class, () -> kernels.addNoise(null, new byte[256], grid, 1.0F));
            assertThrows(NullPointerException.class, () -> kernels.addNoise(new float[32], null, grid, 1.0F));
            assertThrows(NullPointerException.class, () -> kernels.addNoise(new float[32], new byte[256], null, 1.0F));
        }
    }

    /** Gives access to the protected {@code GradientNoise.wrap}. */
    private abstract static class Wrap extends GradientNoise {

        private Wrap() {
            super(null);
        }

        static double apply(double x) {
            return wrap(x);
        }
    }

    private static PerlinGrid grid(int sizeX, int sizeY, int sizeZ) {
        return PerlinGrid.create(new PerlinGrid.Axis(sizeX, 0, 4, 0.3, 12.5), new PerlinGrid.Axis(sizeY, -64, 8, 0.3, 200.25), new PerlinGrid.Axis(sizeZ, 0, 4, 0.3, 77.75), 0.0, Wrap::apply);
    }

    private static DensityVolume randomVolume(Random random, int sizeY) {
        int step = random.nextBoolean() ? 4 : 1;
        return new DensityVolume(1 + random.nextInt(5), sizeY, 1 + random.nextInt(5), random.nextInt(-2_000_000, 2_000_000), -64, random.nextInt(-2_000_000, 2_000_000), step, 2 * step, step);
    }

    private static void compareWithVanilla(GradientNoise noise, double smearY, DensityVolume volume, double xzScale, double yScale, Random random) throws ReflectiveOperationException {
        DensityBuffer buffer = DensityBuffer.createUnpooled(volume.size());
        for (int i = 0; i < volume.size(); i++) {
            buffer.set(i, random.nextFloat() - 0.5F);
        }
        float[] scalarOut = buffer.asArrayUnsafe().clone();
        float[] vectorOut = scalarOut.clone();
        float amplitude = random.nextFloat() * 2.0F - 1.0F;

        noise.addToVolume(buffer, volume, xzScale, yScale, amplitude);

        PerlinGrid grid = PerlinGrid.create(
                new PerlinGrid.Axis(volume.sizeX(), volume.minBlockX(), volume.stepBlockX(), xzScale, (double) field(noise, "offsetX")),
                new PerlinGrid.Axis(volume.sizeY(), volume.minBlockY(), volume.stepBlockY(), yScale, (double) field(noise, "offsetY")),
                new PerlinGrid.Axis(volume.sizeZ(), volume.minBlockZ(), volume.stepBlockZ(), xzScale, (double) field(noise, "offsetZ")),
                smearY, Wrap::apply);
        byte[] perms = (byte[]) field(noise, "perms");
        SCALAR.addNoise(scalarOut, perms, grid, amplitude);
        VECTOR.addNoise(vectorOut, perms, grid, amplitude);

        for (int i = 0; i < volume.size(); i++) {
            int expected = Float.floatToRawIntBits(buffer.get(i));
            int index = i;
            assertEquals(expected, Float.floatToRawIntBits(scalarOut[i]), () -> "scalar " + label(noise, volume, xzScale, yScale, smearY, index));
            assertEquals(expected, Float.floatToRawIntBits(vectorOut[i]), () -> "vector " + label(noise, volume, xzScale, yScale, smearY, index));
        }
    }

    private static String label(GradientNoise noise, DensityVolume volume, double xzScale, double yScale, double smearY, int index) {
        return noise.getClass().getSimpleName() + " " + volume + " xzScale=" + xzScale + " yScale=" + yScale + " smearY=" + smearY + " index=" + index;
    }

    private static Object field(GradientNoise noise, String name) throws ReflectiveOperationException {
        Field field = GradientNoise.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(noise);
    }
}
