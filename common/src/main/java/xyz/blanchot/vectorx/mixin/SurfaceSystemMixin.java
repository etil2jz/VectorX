package xyz.blanchot.vectorx.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.levelgen.SurfaceRules;
import net.minecraft.world.level.levelgen.SurfaceSystem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import xyz.blanchot.vectorx.VectorX;
import xyz.blanchot.vectorx.biome.ZoomedBiomes;
import xyz.blanchot.vectorx.material.RulePlan;
import xyz.blanchot.vectorx.material.RulePlanner;

import java.util.function.Function;

@Mixin(SurfaceSystem.class)
public abstract class SurfaceSystemMixin {

    // The biomes of the surface rules.
    @ModifyArg(
            method = "buildSurface",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/level/levelgen/SurfaceRules$Context;<init>(Lnet/minecraft/world/level/levelgen/SurfaceSystem;Lnet/minecraft/world/level/levelgen/RandomState;Lnet/minecraft/world/level/chunk/ChunkAccess;Lnet/minecraft/world/level/levelgen/NoiseChunk;Ljava/util/function/Function;Lnet/minecraft/core/Registry;Lnet/minecraft/world/level/levelgen/WorldGenerationContext;)V"
            )
    )
    private Function<BlockPos, Holder<Biome>> vectorx$biomeGetter(
            Function<BlockPos, Holder<Biome>> biomeGetter, @Local(argsOnly = true) BiomeManager biomeManager, @Share("biomes") LocalRef<ZoomedBiomes> shared
    ) {
        if (VectorX.BIOME_ZOOM.active() == null) {
            return biomeGetter;
        }
        ZoomedBiomes biomes = new ZoomedBiomes(biomeManager);
        shared.set(biomes);
        return biomes;
    }

    // The biome at the top of each column.
    @WrapOperation(
            method = "buildSurface",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/biome/BiomeManager;getBiome(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/core/Holder;")
    )
    private Holder<Biome> vectorx$getBiome(BiomeManager biomeManager, BlockPos pos, Operation<Holder<Biome>> original, @Share("biomes") LocalRef<ZoomedBiomes> shared) {
        ZoomedBiomes biomes = shared.get();
        return biomes == null ? original.call(biomeManager, pos) : biomes.apply(pos);
    }

    @WrapOperation(
            method = "buildSurface",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/SurfaceRules$RuleSource;apply(Ljava/lang/Object;)Ljava/lang/Object;")
    )
    private Object vectorx$applyRules(SurfaceRules.RuleSource rule, Object context, Operation<Object> original) {
        RulePlanner planner = VectorX.MATERIAL_RULES.active();
        RulePlan plan = null;
        if (planner != null) {
            try {
                plan = planner.plan(rule, (SurfaceRules.Context) context);
            } catch (Throwable t) {
                VectorX.MATERIAL_RULES.disable(t);
            }
        }
        // outside the try: exceptions from other mods are not ours to handle
        return plan == null ? original.call(rule, context) : plan.apply((SurfaceRules.Context) context);
    }
}
