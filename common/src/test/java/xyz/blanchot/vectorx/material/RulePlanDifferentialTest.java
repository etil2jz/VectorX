package xyz.blanchot.vectorx.material;

import com.mojang.serialization.Lifecycle;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.NoiseSettings;
import net.minecraft.world.level.levelgen.Noises;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.SurfaceRuleContexts;
import net.minecraft.world.level.levelgen.SurfaceRules;
import net.minecraft.world.level.levelgen.VerticalAnchor;
import net.minecraft.world.level.levelgen.WorldGenerationContext;
import net.minecraft.world.level.levelgen.placement.CaveSurface;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RulePlanDifferentialTest {

    private static BlockState[] blocks;
    private static HolderLookup.Provider registries;
    private static Registry<Biome> biomeRegistry;
    private static List<Holder.Reference<Biome>> biomes;

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        blocks = new BlockState[]{
                Blocks.STONE.defaultBlockState(), Blocks.DIRT.defaultBlockState(), Blocks.SAND.defaultBlockState(), Blocks.GRAVEL.defaultBlockState()};
        registries = VanillaRegistries.createLookup();
        MappedRegistry<Biome> registry = new MappedRegistry<>(Registries.BIOME, Lifecycle.stable());
        registries.lookupOrThrow(Registries.BIOME).listElements().forEach(biome -> registry.register(biome.key(), biome.value(), RegistrationInfo.BUILT_IN));
        biomeRegistry = registry.freeze();
        biomes = registry.holders().toList();
    }

    @ParameterizedTest
    @ValueSource(strings = {"overworld", "large_biomes", "amplified", "nether", "end", "caves", "floating_islands"})
    void matchesVanillaRules(String dimension) {
        World world = new World(ResourceKey.create(Registries.NOISE_SETTINGS, ResourceLocation.withDefaultNamespace(dimension)));
        Random random = new Random(dimension.hashCode());
        boolean planned = compare(world, world.settings.surfaceRule(), random, 60_000);
        // the end only has one block
        assertTrue(planned || dimension.equals("end"));
    }

    @Test
    void matchesRandomRules() {
        World world = new World(NoiseGeneratorSettings.OVERWORLD);
        Random random = new Random(42);
        int planned = 0;
        for (int tree = 0; tree < 1500; tree++) {
            if (compare(world, randomRule(random, 5), random, 200)) {
                planned++;
            }
        }
        assertTrue(planned > 500, "only " + planned + " trees had a plan");
    }

    @Test
    void leavesRulesOfUnknownTypesToTheirMod() {
        World world = new World(NoiseGeneratorSettings.OVERWORLD);
        SurfaceRules.RuleSource unknown = new ModdedRule(blocks[1]);
        assertNull(RulePlan.of(unknown, world.context(biomes.getFirst())));

        assertTrue(compare(
                world,
                SurfaceRules.sequence(SurfaceRules.ifTrue(new ModdedCondition(), SurfaceRules.state(blocks[0])), unknown, SurfaceRules.state(blocks[2])),
                new Random(1), 1000));
    }

    @Test
    void leavesTooManyStepsToVanilla() {
        World world = new World(NoiseGeneratorSettings.OVERWORLD);
        SurfaceRules.Context context = world.context(biomes.getFirst());
        assertNotNull(RulePlan.of(sequenceOf(RulePlan.MAX_STEPS), context));
        assertNull(RulePlan.of(sequenceOf(RulePlan.MAX_STEPS + 1), context));
        assertTrue(compare(world, sequenceOf(RulePlan.MAX_STEPS), new Random(1), 2000));
    }

    // What a mod's rule throws must not be mistaken for a failure of VectorX.
    @Test
    void onlyAppliesRulesAfterTheAnalysis() {
        World world = new World(NoiseGeneratorSettings.OVERWORLD);
        SurfaceRules.Context context = world.context(biomes.getFirst());
        RulePlan plan = RulePlan.of(SurfaceRules.sequence(blockBelow(0), new ModdedRule(null)), context);
        assertNotNull(plan);
        assertThrows(IllegalStateException.class, () -> plan.apply(context));
    }

    private static SurfaceRules.RuleSource sequenceOf(int steps) {
        return SurfaceRules.sequence(IntStream.range(0, steps).mapToObj(i -> blockBelow(-60 + i)).toArray(SurfaceRules.RuleSource[]::new));
    }

    private static SurfaceRules.RuleSource blockBelow(int y) {
        return SurfaceRules.ifTrue(SurfaceRules.not(SurfaceRules.yBlockCheck(VerticalAnchor.absolute(y), 0)), SurfaceRules.state(blocks[y & 3]));
    }

    // false if there was no plan to compare
    private static boolean compare(World world, SurfaceRules.RuleSource rule, Random random, int count) {
        Holder<Biome>[] biome = newHolderArray();
        SurfaceRules.Context expectedContext = world.context(biome);
        SurfaceRules.Context actualContext = world.context(biome);
        RulePlan plan = RulePlan.of(rule, actualContext);
        if (plan == null) {
            return false;
        }
        SurfaceRules.SurfaceRule expected = rule.apply(expectedContext);
        SurfaceRules.SurfaceRule actual = plan.apply(actualContext);

        int blockX = 0;
        int blockZ = 0;
        for (int i = 0; i < count; i++) {
            if (i % 25 == 0) {
                blockX = random.nextInt(16);
                blockZ = random.nextInt(16);
                SurfaceRuleContexts.updateXZ(expectedContext, blockX, blockZ);
                SurfaceRuleContexts.updateXZ(actualContext, blockX, blockZ);
            }
            int blockY = world.minY - 3 + random.nextInt(world.height + 6);
            int depthAbove = 1 + random.nextInt(random.nextBoolean() ? 8 : 60);
            int depthBelow = 1 + random.nextInt(random.nextBoolean() ? 8 : 60);
            int waterHeight = random.nextBoolean() ? Integer.MIN_VALUE : blockY + random.nextInt(20);
            biome[0] = biomes.get(random.nextInt(biomes.size()));
            SurfaceRuleContexts.updateY(expectedContext, depthAbove, depthBelow, waterHeight, blockX, blockY, blockZ);
            SurfaceRuleContexts.updateY(actualContext, depthAbove, depthBelow, waterHeight, blockX, blockY, blockZ);
            int x = blockX;
            int z = blockZ;
            assertSame(expected.tryApply(blockX, blockY, blockZ), actual.tryApply(blockX, blockY, blockZ),
                    () -> "at " + x + " " + blockY + " " + z + ", depths " + depthAbove + " and " + depthBelow + ", in " + biome[0].getRegisteredName() + ": " + rule);
        }
        return true;
    }

    private static SurfaceRules.RuleSource randomRule(Random random, int depth) {
        return switch (depth == 0 ? 0 : random.nextInt(6)) {
            case 0 -> SurfaceRules.state(blocks[random.nextInt(blocks.length)]);
            case 1, 2, 3 -> SurfaceRules.ifTrue(randomCondition(random), randomRule(random, depth - 1));
            default -> SurfaceRules.sequence(IntStream.range(0, 1 + random.nextInt(4)).mapToObj(i -> randomRule(random, depth - 1)).toArray(SurfaceRules.RuleSource[]::new));
        };
    }

    private static SurfaceRules.ConditionSource randomCondition(Random random) {
        return switch (random.nextInt(13)) {
            case 0 -> SurfaceRules.not(randomCondition(random));
            case 1, 2 -> SurfaceRules.isBiome(randomBiomes(random, 1 + random.nextInt(40)));
            case 3 -> SurfaceRules.verticalGradient("test", randomAnchor(random), randomAnchor(random));
            case 4 -> {
                int surfaceDepthMultiplier = random.nextBoolean() ? 0 : random.nextInt(5) - 2;
                yield random.nextInt(3) == 0 ? SurfaceRules.yStartCheck(randomAnchor(random), surfaceDepthMultiplier) : SurfaceRules.yBlockCheck(randomAnchor(random), surfaceDepthMultiplier);
            }
            case 5, 6, 7 -> SurfaceRules.stoneDepthCheck(randomOffset(random), random.nextBoolean(), randomOffset(random), random.nextBoolean() ? CaveSurface.FLOOR : CaveSurface.CEILING);
            case 8 -> SurfaceRules.abovePreliminarySurface();
            case 9 -> random.nextBoolean() ? SurfaceRules.waterStartCheck(random.nextInt(9) - 4, random.nextInt(3) - 1) : SurfaceRules.waterBlockCheck(random.nextInt(9) - 4, random.nextInt(3) - 1);
            case 10 -> SurfaceRules.noiseCondition(Noises.SURFACE, -0.2, 0.2);
            case 11 -> SurfaceRules.temperature();
            default -> random.nextBoolean() ? SurfaceRules.hole() : SurfaceRules.steep();
        };
    }

    @SuppressWarnings("unchecked")
    private static ResourceKey<Biome>[] randomBiomes(Random random, int count) {
        return random.ints(biomes.size() * 2L, 0, biomes.size()).distinct().limit(count).mapToObj(i -> biomes.get(i).key()).toArray(ResourceKey[]::new);
    }

    // Vanilla overflows with the largest ones.
    private static int randomOffset(Random random) {
        return switch (random.nextInt(12)) {
            case 0 -> Integer.MAX_VALUE;
            case 1 -> Integer.MIN_VALUE;
            case 2, 3, 4, 5 -> 0;
            default -> random.nextInt(25) - 8;
        };
    }

    private static VerticalAnchor randomAnchor(Random random) {
        return switch (random.nextInt(3)) {
            case 0 -> VerticalAnchor.aboveBottom(random.nextInt(12));
            case 1 -> VerticalAnchor.belowTop(random.nextInt(12));
            default -> VerticalAnchor.absolute(random.nextInt(300) - 40);
        };
    }

    @SuppressWarnings("unchecked")
    private static Holder<Biome>[] newHolderArray() {
        return new Holder[1];
    }

    private static final class World {

        private final NoiseGeneratorSettings settings;
        private final RandomState randomState;
        private final int minY;
        private final int height;
        private final ProtoChunk chunk;
        private final WorldGenerationContext generation;

        World(ResourceKey<NoiseGeneratorSettings> key) {
            Holder<NoiseGeneratorSettings> holder = registries.lookupOrThrow(Registries.NOISE_SETTINGS).getOrThrow(key);
            settings = holder.value();
            randomState = RandomState.create(settings, registries.lookupOrThrow(Registries.NOISE), 1234);
            NoiseSettings noise = settings.noiseSettings();
            minY = noise.minY();
            height = noise.height();
            LevelHeightAccessor level = LevelHeightAccessor.create(minY, height);
            chunk = new ProtoChunk(new ChunkPos(0, 0), UpgradeData.EMPTY, level, biomeRegistry, null);
            // random heights, for the steep condition
            Heightmap heightmap = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE_WG);
            heightmap.setRawData(chunk, Heightmap.Types.WORLD_SURFACE_WG, new Random(5).longs(heightmap.getRawData().length).toArray());
            generation = new WorldGenerationContext(new NoiseBasedChunkGenerator(new FixedBiomeSource(biomes.getFirst()), holder), level);
        }

        @SafeVarargs
        final SurfaceRules.Context context(Holder<Biome>... biome) {
            return SurfaceRuleContexts.create(randomState, chunk, SurfaceRuleContexts.noiseChunk(randomState, settings), pos -> biome[0], biomeRegistry, generation);
        }
    }

    // Fails to apply without a block.
    private record ModdedRule(BlockState block) implements SurfaceRules.RuleSource {

        @Override
        public SurfaceRules.SurfaceRule apply(SurfaceRules.Context context) {
            if (block == null) {
                throw new IllegalStateException("not a failure of VectorX");
            }
            return (blockX, blockY, blockZ) -> blockY % 3 == 0 ? block : null;
        }

        @Override
        public KeyDispatchDataCodec<? extends SurfaceRules.RuleSource> codec() {
            throw new UnsupportedOperationException();
        }
    }

    private record ModdedCondition() implements SurfaceRules.ConditionSource {

        @Override
        public SurfaceRules.Condition apply(SurfaceRules.Context context) {
            return () -> SurfaceRuleContexts.blockY(context) % 5 == 0;
        }

        @Override
        public KeyDispatchDataCodec<? extends SurfaceRules.ConditionSource> codec() {
            throw new UnsupportedOperationException();
        }
    }
}
