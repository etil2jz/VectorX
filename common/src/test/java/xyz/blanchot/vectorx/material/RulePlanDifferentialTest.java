package xyz.blanchot.vectorx.material;

import com.mojang.serialization.MapCodec;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.NoiseSettings;
import net.minecraft.world.level.levelgen.Noises;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.VerticalAnchor;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.material.MaterialRuleContext;
import net.minecraft.world.level.levelgen.material.condition.AbovePreliminarySurfaceCondition;
import net.minecraft.world.level.levelgen.material.condition.BiomeCondition;
import net.minecraft.world.level.levelgen.material.condition.ConditionEvaluator;
import net.minecraft.world.level.levelgen.material.condition.HoleCondition;
import net.minecraft.world.level.levelgen.material.condition.MaterialCondition;
import net.minecraft.world.level.levelgen.material.condition.NoiseThresholdCondition;
import net.minecraft.world.level.levelgen.material.condition.NotCondition;
import net.minecraft.world.level.levelgen.material.condition.SteepCondition;
import net.minecraft.world.level.levelgen.material.condition.StoneDepthCondition;
import net.minecraft.world.level.levelgen.material.condition.VerticalGradientCondition;
import net.minecraft.world.level.levelgen.material.condition.WaterCondition;
import net.minecraft.world.level.levelgen.material.condition.YCondition;
import net.minecraft.world.level.levelgen.material.rule.BlockRule;
import net.minecraft.world.level.levelgen.material.rule.ConditionRule;
import net.minecraft.world.level.levelgen.material.rule.MaterialRule;
import net.minecraft.world.level.levelgen.material.rule.RuleEvaluator;
import net.minecraft.world.level.levelgen.material.rule.SequenceRule;
import net.minecraft.world.level.levelgen.placement.CaveSurface;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Compares the plans with the rules as Minecraft compiles them, on the same blocks. */
class RulePlanDifferentialTest {

    private static BlockState[] blocks;
    private static HolderLookup.Provider registries;
    private static List<Holder<Biome>> biomes;

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        blocks = new BlockState[]{
                Blocks.STONE.defaultBlockState(), Blocks.DIRT.defaultBlockState(), Blocks.SAND.defaultBlockState(), Blocks.GRAVEL.defaultBlockState()};
        registries = VanillaRegistries.createWorldLookup();
        biomes = new ArrayList<>();
        registries.lookupOrThrow(Registries.BIOME).listElements().forEach(biomes::add);
    }

    @ParameterizedTest
    @ValueSource(strings = {"overworld", "amplified", "nether", "end", "caves", "floating_islands"})
    void matchesVanillaRules(String dimension) {
        World world = new World(ResourceKey.create(Registries.NOISE_SETTINGS, Identifier.withDefaultNamespace(dimension)));
        MaterialRule rule = world.settings.materialRule().value();
        Random random = new Random(dimension.hashCode());
        for (int chunk = 0; chunk < 60; chunk++) {
            // Few biomes leave the most to prune. Vanilla does not always know them.
            Set<Holder<Biome>> possibleBiomes = chunk % 10 == 0 ? null : randomBiomes(random, 1 + random.nextInt(6));
            compare(world, rule, possibleBiomes, random, 1500);
        }
    }

    @Test
    void matchesRandomRules() {
        World world = new World(NoiseGeneratorSettings.OVERWORLD);
        Random random = new Random(42);
        int planned = 0;
        for (int tree = 0; tree < 1500; tree++) {
            Set<Holder<Biome>> possibleBiomes = random.nextInt(8) == 0 ? null : randomBiomes(random, 1 + random.nextInt(3));
            if (compare(world, randomRule(random, 5), possibleBiomes, random, 200)) {
                planned++;
            }
        }
        assertTrue(planned > 500, "only " + planned + " trees had a plan");
    }

    @Test
    void leavesRulesOfUnknownTypesToTheirMod() {
        World world = new World(NoiseGeneratorSettings.OVERWORLD);
        MaterialRule unknown = new ModdedRule(blocks[1]);
        assertNull(RulePlan.of(unknown, world.context(null, biomes.getFirst())));
        assertNull(RulePlan.of(new MaterialRule.HolderHolder(Holder.direct(unknown)), world.context(null, biomes.getFirst())));

        compare(world, new SequenceRule(List.of(new ConditionRule(new ModdedCondition(), new BlockRule(blocks[0])), unknown, new BlockRule(blocks[2]))), null, new Random(1), 1000);
    }

    @Test
    void leavesTooManyStepsToVanilla() {
        World world = new World(NoiseGeneratorSettings.OVERWORLD);
        MaterialRuleContext context = world.context(null, biomes.getFirst());
        assertNotNull(RulePlan.of(sequenceOf(RulePlan.MAX_STEPS), context));
        assertNull(RulePlan.of(sequenceOf(RulePlan.MAX_STEPS + 1), context));
        compare(world, sequenceOf(RulePlan.MAX_STEPS), null, new Random(1), 2000);
    }

    /** The hook only guards the plan: what a mod throws while it compiles its rules must not be mistaken for a failure of VectorX. */
    @Test
    void onlyCompilesRulesAfterTheAnalysis() {
        World world = new World(NoiseGeneratorSettings.OVERWORLD);
        MaterialRuleContext context = world.context(null, biomes.getFirst());
        MaterialRule failing = new ModdedRule(null);
        RulePlan plan = RulePlan.of(new SequenceRule(List.of(new BlockRuleBelow(0).rule(), failing)), context);
        assertNotNull(plan);
        assertThrows(IllegalStateException.class, () -> plan.compile(context));
    }

    /** Without Mixin, plans do not know the densities of ore veins: this gives them some. */
    @Test
    void onlySkipsOreVeinsWhereTheyHaveNoBlock() {
        World world = new World(NoiseGeneratorSettings.OVERWORLD);
        MaterialRuleContext context = world.context(null, biomes.getFirst());
        // Lower than the world, so that some blocks of the chunk have no known density.
        DensityVolume volume = new DensityVolume(16, 100, 16, 0, world.minY, 0);
        Random random = new Random(3);
        for (int positiveTenths = 0; positiveTenths <= 2; positiveTenths++) {
            float[] first = randomDensities(random, volume, positiveTenths);
            float[] second = randomDensities(random, volume, 1);
            RuleGate[] gates = {RuleGate.OPEN, RuleGate.OPEN, RuleGate.OPEN};
            RuleEvaluator[] steps = {
                    (x, y, z) -> isPositive(first, volume, x, y, z) ? blocks[0] : null,
                    (x, y, z) -> isPositive(second, volume, x, y, z) ? blocks[1] : null,
                    (x, y, z) -> blocks[2]};
            OreVeinBlocks[] oreVeins = {new OreVeinBlocks(volume, first), new OreVeinBlocks(volume, second), null};
            GatedRules rules = new GatedRules(context, gates, steps, oreVeins);
            for (int blockX = -1; blockX <= 16; blockX++) {
                for (int blockZ = -1; blockZ <= 16; blockZ++) {
                    context.updateXZ(blockX, blockZ, 0, 0);
                    for (int blockY = world.minY - 2; blockY < world.minY + 104; blockY++) {
                        context.updateY(1, 1, Integer.MIN_VALUE, blockY);
                        BlockState expected = isPositive(first, volume, blockX, blockY, blockZ) ? blocks[0]
                                : isPositive(second, volume, blockX, blockY, blockZ) ? blocks[1] : blocks[2];
                        assertSame(expected, rules.tryApply(blockX, blockY, blockZ));
                    }
                }
            }
        }
    }

    private static float[] randomDensities(Random random, DensityVolume volume, int positiveTenths) {
        float[] densities = new float[volume.size()];
        for (int i = 0; i < densities.length; i++) {
            densities[i] = random.nextInt(10) < positiveTenths ? 1.0F : -1.0F;
        }
        return densities;
    }

    /** The game computes the densities outside the volume on demand: positive here, so that a step skipped by mistake shows. */
    private static boolean isPositive(float[] densities, DensityVolume volume, int blockX, int blockY, int blockZ) {
        int index = volume.indexOfBlock(blockX, blockY, blockZ);
        return index == DensityVolume.NO_BLOCK || densities[index] > 0.0F;
    }

    private static MaterialRule sequenceOf(int steps) {
        return new SequenceRule(IntStream.range(0, steps).mapToObj(i -> new BlockRuleBelow(-60 + i).rule()).toList());
    }

    /**
     * @return whether there was a plan to compare
     */
    private static boolean compare(World world, MaterialRule rule, Set<Holder<Biome>> possibleBiomes, Random random, int count) {
        Holder<Biome>[] biome = newHolderArray();
        MaterialRuleContext expectedContext = world.context(possibleBiomes, biome);
        MaterialRuleContext actualContext = world.context(possibleBiomes, biome);
        RulePlan plan = RulePlan.of(rule, actualContext);
        if (plan == null) {
            return false;
        }
        RuleEvaluator expected = rule.compile(expectedContext);
        RuleEvaluator actual = plan.compile(actualContext);

        List<Holder<Biome>> candidates = possibleBiomes == null ? biomes : List.copyOf(possibleBiomes);
        int blockX = 0;
        int blockZ = 0;
        for (int i = 0; i < count; i++) {
            if (i % 25 == 0) {
                // Also outside the chunk, where nothing is known in advance.
                blockX = random.nextInt(18) - 1;
                blockZ = random.nextInt(18) - 1;
                int gradientX = random.nextInt(13) - 6;
                int gradientZ = random.nextInt(13) - 6;
                expectedContext.updateXZ(blockX, blockZ, gradientX, gradientZ);
                actualContext.updateXZ(blockX, blockZ, gradientX, gradientZ);
            }
            int blockY = world.minY - 3 + random.nextInt(world.height + 6);
            int depthAbove = 1 + random.nextInt(random.nextBoolean() ? 8 : 60);
            int depthBelow = 1 + random.nextInt(random.nextBoolean() ? 8 : 60);
            int waterHeight = random.nextBoolean() ? Integer.MIN_VALUE : blockY + random.nextInt(20);
            biome[0] = candidates.get(random.nextInt(candidates.size()));
            expectedContext.updateY(depthAbove, depthBelow, waterHeight, blockY);
            actualContext.updateY(depthAbove, depthBelow, waterHeight, blockY);
            int x = blockX;
            int z = blockZ;
            assertSame(expected.tryApply(blockX, blockY, blockZ), actual.tryApply(blockX, blockY, blockZ),
                    () -> "at " + x + " " + blockY + " " + z + ", depths " + depthAbove + " and " + depthBelow + ", in " + biome[0] + ": " + rule);
        }
        return true;
    }

    private static Set<Holder<Biome>> randomBiomes(Random random, int count) {
        Set<Holder<Biome>> chosen = new HashSet<>();
        for (int i = 0; i < count; i++) {
            chosen.add(biomes.get(random.nextInt(biomes.size())));
        }
        return chosen;
    }

    private static MaterialRule randomRule(Random random, int depth) {
        MaterialRule rule = switch (depth == 0 ? 0 : random.nextInt(6)) {
            case 0 -> new BlockRule(blocks[random.nextInt(blocks.length)]);
            case 1, 2, 3 -> new ConditionRule(randomCondition(random), randomRule(random, depth - 1));
            default -> new SequenceRule(IntStream.range(0, 1 + random.nextInt(4)).mapToObj(i -> randomRule(random, depth - 1)).toList());
        };
        return random.nextInt(4) == 0 ? new MaterialRule.HolderHolder(Holder.direct(rule)) : rule;
    }

    private static MaterialCondition randomCondition(Random random) {
        MaterialCondition condition = switch (random.nextInt(12)) {
            case 0 -> new NotCondition(randomCondition(random));
            case 1, 2 -> new BiomeCondition(HolderSet.direct(List.copyOf(randomBiomes(random, 1 + random.nextInt(40)))));
            case 3 -> new VerticalGradientCondition(Identifier.withDefaultNamespace("test"), randomAnchor(random), randomAnchor(random));
            case 4 -> new YCondition(randomAnchor(random), random.nextBoolean() ? 0 : random.nextInt(5) - 2, random.nextInt(3) == 0);
            case 5, 6, 7 -> new StoneDepthCondition(randomOffset(random), random.nextBoolean(), randomOffset(random), random.nextBoolean() ? CaveSurface.FLOOR : CaveSurface.CEILING);
            case 8 -> AbovePreliminarySurfaceCondition.INSTANCE;
            case 9 -> new WaterCondition(random.nextInt(9) - 4, random.nextInt(3) - 1, random.nextBoolean());
            case 10 -> new NoiseThresholdCondition(Noises.SURFACE, -0.2, 0.2, random.nextBoolean());
            default -> random.nextBoolean() ? HoleCondition.INSTANCE : SteepCondition.INSTANCE;
        };
        return random.nextInt(4) == 0 ? new MaterialCondition.HolderHolder(Holder.direct(condition)) : condition;
    }

    /** Vanilla overflows with the largest ones, which data packs are free to use. */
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

        World(ResourceKey<NoiseGeneratorSettings> key) {
            settings = registries.lookupOrThrow(Registries.NOISE_SETTINGS).getOrThrow(key).value();
            randomState = RandomState.createForTesting(registries.lookupOrThrow(Registries.NOISE), 1234, settings);
            NoiseSettings noise = settings.noiseSettings();
            minY = noise.minY();
            height = noise.height();
        }

        @SafeVarargs
        final MaterialRuleContext context(Set<Holder<Biome>> possibleBiomes, Holder<Biome>... biome) {
            return new MaterialRuleContext(
                    randomState.materialSystem(), randomState, new DensityVolume(16, height, 16, 0, minY, 0),
                    randomState.samplersWithContext(SamplerContext.builder().build()), (x, y, z) -> biome[0], possibleBiomes);
        }
    }

    private record BlockRuleBelow(int y) {

        MaterialRule rule() {
            return new ConditionRule(new NotCondition(new YCondition(VerticalAnchor.absolute(y), 0, false)), new BlockRule(blocks[y & 3]));
        }
    }

    /** Fails to compile without a block. */
    private record ModdedRule(BlockState block) implements MaterialRule {

        @Override
        public RuleEvaluator compile(MaterialRuleContext context) {
            if (block == null) {
                throw new IllegalStateException("not a failure of VectorX");
            }
            return (blockX, blockY, blockZ) -> blockY % 3 == 0 ? block : null;
        }

        @Override
        public MapCodec<? extends MaterialRule> codec() {
            throw new UnsupportedOperationException();
        }
    }

    private record ModdedCondition() implements MaterialCondition {

        @Override
        public ConditionEvaluator compile(MaterialRuleContext context) {
            return () -> context.blockY() % 5 == 0;
        }

        @Override
        public MapCodec<? extends MaterialCondition> codec() {
            throw new UnsupportedOperationException();
        }
    }
}
