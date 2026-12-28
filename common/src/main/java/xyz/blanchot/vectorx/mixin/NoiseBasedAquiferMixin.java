package xyz.blanchot.vectorx.mixin;

import net.minecraft.SharedConstants;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.NoiseColumn;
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

/**
 * The priority is just above the default one because of C2ME, which overwrites {@code computeSubstance}: at the same
 * priority, Mixin rejects the injection with a stack trace, instead of ignoring it since its target is gone.
 */
@Mixin(value = Aquifer.NoiseBasedAquifer.class, priority = 1001)
public abstract class NoiseBasedAquiferMixin {

    @Shadow
    @Final
    private static double FLOWING_UPDATE_SIMULARITY;

    @Shadow
    @Final
    private long[] aquiferLocationCache;

    @Shadow
    @Final
    private Aquifer.FluidPicker globalFluidPicker;

    @Shadow
    private boolean shouldScheduleFluidUpdate;

    @Unique
    private AquiferSlab vectorx$slab;

    @Shadow
    private static int gridX(int blockCoord) {
        throw new AssertionError("replaced by Mixin");
    }

    @Shadow
    private static int gridY(int blockCoord) {
        throw new AssertionError("replaced by Mixin");
    }

    @Shadow
    private static int gridZ(int blockCoord) {
        throw new AssertionError("replaced by Mixin");
    }

    @Shadow
    private static int fromGridY(int gridCoord, int blockOffset) {
        throw new AssertionError("replaced by Mixin");
    }

    @Shadow
    private static double similarity(int distanceSqr1, int distanceSqr2) {
        throw new AssertionError("replaced by Mixin");
    }

    @Shadow
    private int getIndex(int gridX, int gridY, int gridZ) {
        throw new AssertionError("replaced by Mixin");
    }

    @Shadow
    private Aquifer.FluidStatus getAquiferStatus(int index) {
        throw new AssertionError("replaced by Mixin");
    }

    @Shadow
    private double calculatePressure(int blockX, int blockY, int blockZ, MutableDouble barrierNoiseValue, Aquifer.FluidStatus statusClosest1, Aquifer.FluidStatus statusClosest2) {
        throw new AssertionError("replaced by Mixin");
    }

    /** Right before the search for the closest centers: the vanilla code has already dealt with the blocks that need none. */
    @Inject(
            method = "computeSubstance",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/Aquifer$NoiseBasedAquifer;gridX(I)I", ordinal = 0),
            cancellable = true
    )
    private void vectorx$computeSubstance(int blockX, int blockY, int blockZ, double density, CallbackInfoReturnable<BlockState> cir) {
        AquiferKernels kernels = VectorX.AQUIFER.active();
        if (kernels == null) {
            return;
        }
        AquiferSlab slab = this.vectorx$slab;
        if (slab == null) {
            slab = this.vectorx$slab = new AquiferSlab();
        }
        try {
            if (!slab.contains(blockX, blockY, blockZ) && !this.vectorx$load(slab, kernels, blockX, blockY, blockZ)) {
                return;
            }
        } catch (Throwable t) {
            // Nothing to undo: the vanilla code computes the same block from the start.
            VectorX.AQUIFER.disable(t);
            return;
        }
        // Outside the try: this runs code from Minecraft and other mods, whose exceptions are not VectorX's to handle.
        cir.setReturnValue(this.vectorx$substance(slab, blockX, blockY, blockZ, density));
    }

    /**
     * @return false if a center has not been placed yet: the vanilla code then does it, along with the current block
     */
    @Unique
    private boolean vectorx$load(AquiferSlab slab, AquiferKernels kernels, int blockX, int blockY, int blockZ) {
        int anchorX = gridX(blockX - 5);
        int anchorY = gridY(blockY + 1);
        int anchorZ = gridZ(blockZ - 5);
        slab.moveTo(blockX, fromGridY(anchorY, 0) - 1, blockZ);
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

    /** What the vanilla code does once it knows the closest centers. */
    @Unique
    private BlockState vectorx$substance(AquiferSlab slab, int blockX, int blockY, int blockZ, double density) {
        int nearest1 = slab.nearest(0, blockY);
        int nearest2 = slab.nearest(1, blockY);
        int distanceSqr1 = AquiferKernels.distanceSqr(nearest1);
        int distanceSqr2 = AquiferKernels.distanceSqr(nearest2);

        Aquifer.FluidStatus status1 = this.getAquiferStatus(slab.cell(nearest1));
        double similarity12 = similarity(distanceSqr1, distanceSqr2);
        BlockState fluid = status1.at(blockY);
        BlockState result = SharedConstants.DEBUG_DISABLE_FLUID_GENERATION ? Blocks.AIR.defaultBlockState() : fluid;
        if (similarity12 <= 0.0) {
            this.shouldScheduleFluidUpdate = similarity12 >= FLOWING_UPDATE_SIMULARITY && !status1.equals(this.getAquiferStatus(slab.cell(nearest2)));
            return result;
        }
        if (fluid.is(Blocks.WATER) && this.globalFluidPicker.computeFluid(blockX, blockY - 1, blockZ).at(blockY - 1).is(Blocks.LAVA)) {
            this.shouldScheduleFluidUpdate = true;
            return result;
        }

        MutableDouble barrierNoise = new MutableDouble(Double.NaN);
        Aquifer.FluidStatus status2 = this.getAquiferStatus(slab.cell(nearest2));
        double barrier12 = similarity12 * this.calculatePressure(blockX, blockY, blockZ, barrierNoise, status1, status2);
        if (density + barrier12 > 0.0) {
            this.shouldScheduleFluidUpdate = false;
            return NoiseColumn.SOLID;
        }

        int nearest3 = slab.nearest(2, blockY);
        int distanceSqr3 = AquiferKernels.distanceSqr(nearest3);
        Aquifer.FluidStatus status3 = this.getAquiferStatus(slab.cell(nearest3));
        double similarity13 = similarity(distanceSqr1, distanceSqr3);
        if (similarity13 > 0.0) {
            double barrier13 = similarity12 * similarity13 * this.calculatePressure(blockX, blockY, blockZ, barrierNoise, status1, status3);
            if (density + barrier13 > 0.0) {
                this.shouldScheduleFluidUpdate = false;
                return NoiseColumn.SOLID;
            }
        }

        double similarity23 = similarity(distanceSqr2, distanceSqr3);
        if (similarity23 > 0.0) {
            double barrier23 = similarity12 * similarity23 * this.calculatePressure(blockX, blockY, blockZ, barrierNoise, status2, status3);
            if (density + barrier23 > 0.0) {
                this.shouldScheduleFluidUpdate = false;
                return NoiseColumn.SOLID;
            }
        }

        boolean mayFlow12 = !status1.equals(status2);
        boolean mayFlow23 = similarity23 >= FLOWING_UPDATE_SIMULARITY && !status2.equals(status3);
        boolean mayFlow13 = similarity13 >= FLOWING_UPDATE_SIMULARITY && !status1.equals(status3);
        if (mayFlow12 || mayFlow23 || mayFlow13) {
            this.shouldScheduleFluidUpdate = true;
        } else {
            int nearest4 = slab.nearest(3, blockY);
            this.shouldScheduleFluidUpdate = similarity13 >= FLOWING_UPDATE_SIMULARITY
                    && similarity(distanceSqr1, AquiferKernels.distanceSqr(nearest4)) >= FLOWING_UPDATE_SIMULARITY
                    && !status1.equals(this.getAquiferStatus(slab.cell(nearest4)));
        }
        return result;
    }
}
