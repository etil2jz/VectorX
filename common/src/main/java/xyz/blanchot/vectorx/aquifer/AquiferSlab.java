package xyz.blanchot.vectorx.aquifer;

import net.minecraft.core.BlockPos;
import xyz.blanchot.vectorx.kernel.AquiferKernels;

public final class AquiferSlab {

    private final int[] cells = new int[AquiferKernels.CENTERS];
    private final int[] centerY = new int[AquiferKernels.CENTERS];
    private final int[] horizontalSqr = new int[AquiferKernels.CENTERS];
    private final int[] nearest = new int[AquiferKernels.OUTPUT_LENGTH];
    private boolean ready;
    private int blockX;
    private int minBlockY;
    private int blockZ;

    public boolean contains(int blockX, int blockY, int blockZ) {
        int offset = blockY - this.minBlockY;
        return this.ready && blockX == this.blockX && blockZ == this.blockZ && offset >= 0 && offset < AquiferKernels.BLOCKS;
    }

    // Call setCenter for every center, then compute.
    public void moveTo(int blockX, int minBlockY, int blockZ) {
        this.ready = false;
        this.blockX = blockX;
        this.minBlockY = minBlockY;
        this.blockZ = blockZ;
    }

    public void setCenter(int center, int cell, long location) {
        int dx = BlockPos.getX(location) - this.blockX;
        int dz = BlockPos.getZ(location) - this.blockZ;
        this.cells[center] = cell;
        this.centerY[center] = BlockPos.getY(location);
        this.horizontalSqr[center] = dx * dx + dz * dz;
    }

    public void compute(AquiferKernels kernels) {
        kernels.nearestCenters(this.horizontalSqr, this.centerY, this.minBlockY, this.nearest);
        this.ready = true;
    }

    public int nearest(int rank, int blockY) {
        return this.nearest[rank * AquiferKernels.STRIDE + blockY - this.minBlockY];
    }

    public int cell(int key) {
        return this.cells[AquiferKernels.center(key)];
    }
}
