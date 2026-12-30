package xyz.blanchot.vectorx.mixin;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.DensityFunction;
import org.apache.commons.lang3.mutable.MutableDouble;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import xyz.blanchot.vectorx.VectorX;
import xyz.blanchot.vectorx.aquifer.AquiferSlab;
import xyz.blanchot.vectorx.kernel.AquiferKernels;

// C2ME overwrites computeSubstance with a priority of up to 1101: below that, Mixin would log a stack trace
// instead of skipping the injection.
@Mixin(value = Aquifer.NoiseBasedAquifer.class, priority = 1102)
public abstract class NoiseBasedAquiferMixin {

    // Terrain is filled one 4x4 column at a time, layer by layer.
    @Unique
    private static final int SLABS_PER_AXIS = 4;

    @Shadow
    @Final
    private static double FLOWING_UPDATE_SIMULARITY;

    @Shadow
    @Final
    private Aquifer.FluidStatus[] aquiferCache;

    @Shadow
    @Final
    private long[] aquiferLocationCache;

    @Shadow
    @Final
    private Aquifer.FluidPicker globalFluidPicker;

    @Shadow
    private boolean shouldScheduleFluidUpdate;

    @Unique
    private final AquiferSlab[] vectorx$slabs = new AquiferSlab[SLABS_PER_AXIS * SLABS_PER_AXIS];

    @Shadow
    private static double similarity(int distanceSqr1, int distanceSqr2) {
        throw new AssertionError("replaced by Mixin");
    }

    @Shadow
    private int getIndex(int gridX, int gridY, int gridZ) {
        throw new AssertionError("replaced by Mixin");
    }

    @Shadow
    private Aquifer.FluidStatus getAquiferStatus(long location) {
        throw new AssertionError("replaced by Mixin");
    }

    @Shadow
    private double calculatePressure(DensityFunction.FunctionContext context, MutableDouble barrierNoiseValue, Aquifer.FluidStatus status1, Aquifer.FluidStatus status2) {
        throw new AssertionError("replaced by Mixin");
    }

    // Right before the search for the closest centers.
    @Inject(
            method = "computeSubstance",
            at = @At(value = "INVOKE", target = "Ljava/lang/Math;floorDiv(II)I", ordinal = 0),
            cancellable = true
    )
    private void vectorx$computeSubstance(DensityFunction.FunctionContext context, double density, CallbackInfoReturnable<BlockState> cir) {
        AquiferKernels kernels = VectorX.AQUIFER.active();
        if (kernels == null) {
            return;
        }
        int blockX = context.blockX();
        int blockY = context.blockY();
        int blockZ = context.blockZ();
        int column = (blockX & SLABS_PER_AXIS - 1) * SLABS_PER_AXIS + (blockZ & SLABS_PER_AXIS - 1);
        AquiferSlab slab = this.vectorx$slabs[column];
        if (slab == null) {
            slab = this.vectorx$slabs[column] = new AquiferSlab();
        }
        try {
            if (!slab.contains(blockX, blockY, blockZ) && !this.vectorx$load(slab, kernels, blockX, blockY, blockZ)) {
                return;
            }
        } catch (Throwable t) {
            VectorX.AQUIFER.disable(t);
            return;
        }
        // outside the try: exceptions from other mods are not ours to handle
        cir.setReturnValue(this.vectorx$substance(slab, context, density));
    }

    // false if a center has not been placed yet, which is left to vanilla
    @Unique
    private boolean vectorx$load(AquiferSlab slab, AquiferKernels kernels, int blockX, int blockY, int blockZ) {
        int anchorX = Math.floorDiv(blockX - 5, 16);
        int anchorY = Math.floorDiv(blockY + 1, 12);
        int anchorZ = Math.floorDiv(blockZ - 5, 16);
        slab.moveTo(blockX, anchorY * 12 - 1, blockZ);
        int center = 0;
        for (int x = 0; x <= 1; x++) {
            for (int y = -1; y <= 1; y++) {
                for (int z = 0; z <= 1; z++) {
                    int cell = this.getIndex(anchorX + x, anchorY + y, anchorZ + z);
                    long location = this.aquiferLocationCache[cell];
                    if (location == Long.MAX_VALUE) {
                        return false;
                    }
                    slab.setCenter(center++, cell, location);
                }
            }
        }
        slab.compute(kernels);
        return true;
    }

    // What vanilla does once it has the closest centers. null = solid
    @Unique
    private BlockState vectorx$substance(AquiferSlab slab, DensityFunction.FunctionContext context, double density) {
        int blockY = context.blockY();
        int nearest1 = slab.nearest(0, blockY);
        int nearest2 = slab.nearest(1, blockY);
        int distanceSqr1 = AquiferKernels.distanceSqr(nearest1);
        int distanceSqr2 = AquiferKernels.distanceSqr(nearest2);

        Aquifer.FluidStatus status1 = this.vectorx$status(slab.cell(nearest1));
        double similarity12 = similarity(distanceSqr1, distanceSqr2);
        BlockState fluid = status1.at(blockY);
        if (similarity12 <= 0.0) {
            this.shouldScheduleFluidUpdate = similarity12 >= FLOWING_UPDATE_SIMULARITY;
            return fluid;
        }
        if (fluid.is(Blocks.WATER) && this.globalFluidPicker.computeFluid(context.blockX(), blockY - 1, context.blockZ()).at(blockY - 1).is(Blocks.LAVA)) {
            this.shouldScheduleFluidUpdate = true;
            return fluid;
        }

        MutableDouble barrierNoise = new MutableDouble(Double.NaN);
        Aquifer.FluidStatus status2 = this.vectorx$status(slab.cell(nearest2));
        double barrier12 = similarity12 * this.calculatePressure(context, barrierNoise, status1, status2);
        if (density + barrier12 > 0.0) {
            this.shouldScheduleFluidUpdate = false;
            return null;
        }

        int nearest3 = slab.nearest(2, blockY);
        int distanceSqr3 = AquiferKernels.distanceSqr(nearest3);
        Aquifer.FluidStatus status3 = this.vectorx$status(slab.cell(nearest3));
        double similarity13 = similarity(distanceSqr1, distanceSqr3);
        if (similarity13 > 0.0) {
            double barrier13 = similarity12 * similarity13 * this.calculatePressure(context, barrierNoise, status1, status3);
            if (density + barrier13 > 0.0) {
                this.shouldScheduleFluidUpdate = false;
                return null;
            }
        }

        double similarity23 = similarity(distanceSqr2, distanceSqr3);
        if (similarity23 > 0.0) {
            double barrier23 = similarity12 * similarity23 * this.calculatePressure(context, barrierNoise, status2, status3);
            if (density + barrier23 > 0.0) {
                this.shouldScheduleFluidUpdate = false;
                return null;
            }
        }

        this.shouldScheduleFluidUpdate = true;
        return fluid;
    }

    @Unique
    private Aquifer.FluidStatus vectorx$status(int cell) {
        Aquifer.FluidStatus status = this.aquiferCache[cell];
        return status != null ? status : this.getAquiferStatus(this.aquiferLocationCache[cell]);
    }
}
