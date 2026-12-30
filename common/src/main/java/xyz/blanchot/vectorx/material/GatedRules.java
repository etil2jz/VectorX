package xyz.blanchot.vectorx.material;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.VerticalAnchor;
import net.minecraft.world.level.levelgen.material.MaterialRuleContext;
import net.minecraft.world.level.levelgen.material.rule.RuleEvaluator;

final class GatedRules implements RuleEvaluator {

    private final MaterialRuleContext context;
    private final RuleEvaluator[] steps;
    // null for the steps that are not ore veins
    private final OreVeinBlocks[] oreVeins;

    // one bit per step, indexed by y - minY
    private final long[] stepsByY;
    // same, without the ore veins that are nowhere in the chunk
    private final long[] stepsByYInChunk;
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
    private long[] columnSteps;
    private int minSurfaceLevel;
    private int maxDepthBelowFloor;
    private int maxHeightAboveCeiling;

    GatedRules(MaterialRuleContext context, RuleGate[] gates, RuleEvaluator[] steps, OreVeinBlocks[] oreVeins) {
        this.context = context;
        this.steps = steps;
        this.oreVeins = oreVeins;
        this.minY = context.resolveAnchorY(VerticalAnchor.bottom());
        this.stepsByY = new long[context.resolveAnchorY(VerticalAnchor.top()) - minY + 1];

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
        this.stepsByYInChunk = withoutEmptyOreVeins();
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
        long remaining = indexY >= 0 && indexY < columnSteps.length ? columnSteps[indexY] : allSteps;
        if (blockY < minSurfaceLevel) {
            remaining &= ~surfaceSteps;
        }
        if (context.stoneDepthAbove() > maxDepthBelowFloor) {
            remaining &= ~floorSteps;
        }
        if (context.stoneDepthBelow() > maxHeightAboveCeiling) {
            remaining &= ~ceilingSteps;
        }

        while (remaining != 0) {
            int step = Long.numberOfTrailingZeros(remaining);
            remaining &= remaining - 1;
            OreVeinBlocks oreVein = oreVeins[step];
            if (oreVein != null && !oreVein.mayContain(blockX, blockY, blockZ)) {
                continue;
            }
            BlockState block = steps[step].tryApply(blockX, blockY, blockZ);
            if (block != null) {
                return block;
            }
        }
        return null;
    }

    private long[] withoutEmptyOreVeins() {
        long[] remaining = stepsByY.clone();
        for (int i = 0; i < oreVeins.length; i++) {
            OreVeinBlocks oreVein = oreVeins[i];
            if (oreVein != null && oreVein.isEmpty()) {
                int maxY = Math.min(oreVein.maxY(), minY + remaining.length - 1);
                for (int y = Math.max(oreVein.minY(), minY); y <= maxY; y++) {
                    remaining[y - minY] &= ~(1L << i);
                }
            }
        }
        return remaining;
    }

    private boolean isInChunk(int blockX, int blockZ) {
        for (OreVeinBlocks oreVein : oreVeins) {
            if (oreVein != null && !oreVein.hasColumn(blockX, blockZ)) {
                return false;
            }
        }
        return true;
    }

    private void moveTo(int blockX, int blockZ) {
        columnSteps = isInChunk(blockX, blockZ) ? stepsByYInChunk : stepsByY;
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
