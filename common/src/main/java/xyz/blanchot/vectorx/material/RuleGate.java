package xyz.blanchot.vectorx.material;

import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.SurfaceRules;
import net.minecraft.world.level.levelgen.placement.CaveSurface;

// A rule never applies outside its gate. The gate can be too wide, but never too narrow.
record RuleGate(int minY, int maxY, boolean aboveSurface, DepthLimit floor, DepthLimit ceiling) {

    static final RuleGate OPEN = new RuleGate(Integer.MIN_VALUE, Integer.MAX_VALUE, false, null, null);

    static RuleGate of(SurfaceRules.ConditionSource condition, SurfaceRules.Context context) {
        return of(condition, context, false);
    }

    private static RuleGate of(SurfaceRules.ConditionSource condition, SurfaceRules.Context context, boolean inverted) {
        return switch (condition) {
            case SurfaceRules.NotConditionSource not -> of(not.target(), context, !inverted);
            case SurfaceRules.VerticalGradientConditionSource gradient -> {
                int trueAtAndBelow = gradient.trueAtAndBelow().resolveY(context.context);
                int falseAtAndAbove = gradient.falseAtAndAbove().resolveY(context.context);
                yield inverted ? between(trueAtAndBelow + 1, Integer.MAX_VALUE) : between(Integer.MIN_VALUE, Math.max(trueAtAndBelow, falseAtAndAbove - 1));
            }
            case SurfaceRules.YConditionSource y when !y.addStoneDepth() && y.surfaceDepthMultiplier() == 0 -> {
                int anchor = y.anchor().resolveY(context.context);
                yield inverted ? between(Integer.MIN_VALUE, anchor - 1) : between(anchor, Integer.MAX_VALUE);
            }
            case SurfaceRules.StoneDepthCheck depth when !inverted && DepthLimit.canRepresent(depth) -> {
                DepthLimit limit = new DepthLimit(depth.offset(), depth.addSurfaceDepth(), depth.secondaryDepthRange());
                yield depth.surfaceType() == CaveSurface.CEILING
                        ? new RuleGate(Integer.MIN_VALUE, Integer.MAX_VALUE, false, null, limit)
                        : new RuleGate(Integer.MIN_VALUE, Integer.MAX_VALUE, false, limit, null);
            }
            case SurfaceRules.AbovePreliminarySurface ignored when !inverted -> new RuleGate(Integer.MIN_VALUE, Integer.MAX_VALUE, true, null, null);
            default -> OPEN;
        };
    }

    private static RuleGate between(int minY, int maxY) {
        return new RuleGate(minY, maxY, false, null, null);
    }

    // Keeping either limit is enough.
    RuleGate and(RuleGate other) {
        return new RuleGate(
                Math.max(minY, other.minY), Math.min(maxY, other.maxY), aboveSurface || other.aboveSurface,
                floor == null ? other.floor : floor, ceiling == null ? other.ceiling : ceiling);
    }

    RuleGate or(RuleGate other) {
        return new RuleGate(
                Math.min(minY, other.minY), Math.max(maxY, other.maxY), aboveSurface && other.aboveSurface,
                DepthLimit.max(floor, other.floor), DepthLimit.max(ceiling, other.ceiling));
    }

    record DepthLimit(int offset, boolean addSurfaceDepth, int secondaryDepthRange) {

        // far from the overflows that vanilla would have
        private static final int MAX_TERM = 1 << 20;

        static boolean canRepresent(SurfaceRules.StoneDepthCheck condition) {
            return Math.abs((long) condition.offset()) <= MAX_TERM && condition.secondaryDepthRange() >= 0 && condition.secondaryDepthRange() <= MAX_TERM;
        }

        static DepthLimit max(DepthLimit a, DepthLimit b) {
            if (a == null || b == null) {
                return null;
            }
            return new DepthLimit(
                    Math.max(a.offset, b.offset), a.addSurfaceDepth || b.addSurfaceDepth, Math.max(a.secondaryDepthRange, b.secondaryDepthRange));
        }

        int inColumn(SurfaceRules.Context context) {
            int limit = 1 + offset;
            if (addSurfaceDepth) {
                limit += Math.max(0, context.surfaceDepth);
            }
            if (secondaryDepthRange != 0) {
                limit += Math.max(0, (int) Mth.map(context.getSurfaceSecondary(), -1.0, 1.0, 0.0, secondaryDepthRange));
            }
            return limit;
        }
    }
}
