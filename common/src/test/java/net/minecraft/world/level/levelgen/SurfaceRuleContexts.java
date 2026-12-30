package net.minecraft.world.level.levelgen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.blending.Blender;

import java.util.function.Function;

// In this package for the protected members of the classes it uses.
public final class SurfaceRuleContexts {

    private SurfaceRuleContexts() {
    }

    public static SurfaceRules.Context create(
            RandomState randomState, ChunkAccess chunk, NoiseChunk noiseChunk, Function<BlockPos, Holder<Biome>> biomeGetter, Registry<Biome> biomes, WorldGenerationContext context
    ) {
        return new SurfaceRules.Context(randomState.surfaceSystem(), randomState, chunk, noiseChunk, biomeGetter, biomes, context);
    }

    public static NoiseChunk noiseChunk(RandomState randomState, NoiseGeneratorSettings settings) {
        NoiseSettings noise = settings.noiseSettings();
        return new NoiseChunk(
                16 / noise.getCellWidth(), randomState, 0, 0, noise, DensityFunctions.BeardifierMarker.INSTANCE, settings,
                (x, y, z) -> new Aquifer.FluidStatus(settings.seaLevel(), settings.defaultFluid()), Blender.empty());
    }

    public static void updateXZ(SurfaceRules.Context context, int blockX, int blockZ) {
        context.updateXZ(blockX, blockZ);
    }

    public static void updateY(SurfaceRules.Context context, int stoneDepthAbove, int stoneDepthBelow, int waterHeight, int blockX, int blockY, int blockZ) {
        context.updateY(stoneDepthAbove, stoneDepthBelow, waterHeight, blockX, blockY, blockZ);
    }

    public static int blockY(SurfaceRules.Context context) {
        return context.blockY;
    }
}
