package xyz.blanchot.vectorx.material;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.SurfaceRules;
import net.minecraft.world.level.levelgen.VerticalAnchor;

final class GatedRules implements SurfaceRules.SurfaceRule {

    private final SurfaceRules.Context context;
    private final SurfaceRules.SurfaceRule[] steps;

    // one bit per step, indexed by y - minY
    private final long[] stepsByY;
    private final int minY;
    private final long allSteps;
    private final long surfaceSteps;
    private final long floorSteps;
    private final long ceilingSteps;
    private final RuleGate.DepthLimit floorLimit;
    private final RuleGate.DepthLimit ceilingLimit;

    private boolean hasColumn;
    private int columnX;
    private int columnZ;
    private int minSurfaceLevel;
    private int maxDepthBelowFloor;
    private int maxHeightAboveCeiling;

    GatedRules(SurfaceRules.Context context, RuleGate[] gates, SurfaceRules.SurfaceRule[] steps) {
        this.context = context;
        this.steps = steps;
        this.minY = VerticalAnchor.bottom().resolveY(context.context);
        this.stepsByY = new long[VerticalAnchor.top().resolveY(context.context) - minY + 1];

        long all = 0;
        long surface = 0;
        long floor = 0;
        long ceiling = 0;
        RuleGate.DepthLimit widestFloor = null;
        RuleGate.DepthLimit widestCeiling = null;
        for (int i = 0; i < gates.length; i++) {
            RuleGate gate = gates[i];
            long step = 1L << i;
            all |= step;
            if (gate.aboveSurface()) {
                surface |= step;
            }
            if (gate.floor() != null) {
                floor |= step;
                widestFloor = widestFloor == null ? gate.floor() : RuleGate.DepthLimit.max(widestFloor, gate.floor());
            }
            if (gate.ceiling() != null) {
                ceiling |= step;
                widestCeiling = widestCeiling == null ? gate.ceiling() : RuleGate.DepthLimit.max(widestCeiling, gate.ceiling());
            }
            int maxY = Math.min(gate.maxY(), minY + stepsByY.length - 1);
            for (int y = Math.max(gate.minY(), minY); y <= maxY; y++) {
                stepsByY[y - minY] |= step;
            }
        }
        this.allSteps = all;
        this.surfaceSteps = surface;
        this.floorSteps = floor;
        this.ceilingSteps = ceiling;
        this.floorLimit = widestFloor;
        this.ceilingLimit = widestCeiling;
    }

    @Override
    public BlockState tryApply(int blockX, int blockY, int blockZ) {
        if (!hasColumn || blockX != columnX || blockZ != columnZ) {
            moveTo(blockX, blockZ);
        }

        int indexY = blockY - minY;
        long remaining = indexY >= 0 && indexY < stepsByY.length ? stepsByY[indexY] : allSteps;
        if (blockY < minSurfaceLevel) {
            remaining &= ~surfaceSteps;
        }
        if (context.stoneDepthAbove > maxDepthBelowFloor) {
            remaining &= ~floorSteps;
        }
        if (context.stoneDepthBelow > maxHeightAboveCeiling) {
            remaining &= ~ceilingSteps;
        }

        while (remaining != 0) {
            int step = Long.numberOfTrailingZeros(remaining);
            remaining &= remaining - 1;
            BlockState block = steps[step].tryApply(blockX, blockY, blockZ);
            if (block != null) {
                return block;
            }
        }
        return null;
    }

    private void moveTo(int blockX, int blockZ) {
        if (surfaceSteps != 0) {
            minSurfaceLevel = context.getMinSurfaceLevel();
        }
        if (floorLimit != null) {
            maxDepthBelowFloor = floorLimit.inColumn(context);
        }
        if (ceilingLimit != null) {
            maxHeightAboveCeiling = ceilingLimit.inColumn(context);
        }
        columnX = blockX;
        columnZ = blockZ;
        hasColumn = true;
    }
}
