package xyz.blanchot.vectorx.material;

import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.material.MaterialRuleContext;
import net.minecraft.world.level.levelgen.material.condition.AbovePreliminarySurfaceCondition;
import net.minecraft.world.level.levelgen.material.condition.MaterialCondition;
import net.minecraft.world.level.levelgen.material.condition.NotCondition;
import net.minecraft.world.level.levelgen.material.condition.StoneDepthCondition;
import net.minecraft.world.level.levelgen.material.condition.VerticalGradientCondition;
import net.minecraft.world.level.levelgen.material.condition.YCondition;
import net.minecraft.world.level.levelgen.placement.CaveSurface;

/**
 * Where a material rule may choose a block: outside, it never does. Inside, only the rule itself can tell, so a gate may be
 * too wide but never too narrow.
 *
 * @param aboveSurface whether the rule needs the block to be above the preliminary surface
 * @param floor        how far below a floor the rule may apply, or {@code null} if any depth will do
 * @param ceiling      how far above a ceiling the rule may apply, or {@code null} if any height will do
 */
record RuleGate(int minY, int maxY, boolean aboveSurface, DepthLimit floor, DepthLimit ceiling) {

    static final RuleGate OPEN = new RuleGate(Integer.MIN_VALUE, Integer.MAX_VALUE, false, null, null);

    static RuleGate of(MaterialCondition condition, MaterialRuleContext context) {
        return of(condition, context, false);
    }

    private static RuleGate of(MaterialCondition condition, MaterialRuleContext context, boolean inverted) {
        return switch (RulePlan.unwrap(condition)) {
            case NotCondition not -> of(not.target(), context, !inverted);
            case VerticalGradientCondition gradient -> {
                int trueAtAndBelow = context.resolveAnchorY(gradient.trueAtAndBelow());
                int falseAtAndAbove = context.resolveAnchorY(gradient.falseAtAndAbove());
                yield inverted ? between(trueAtAndBelow + 1, Integer.MAX_VALUE) : between(Integer.MIN_VALUE, Math.max(trueAtAndBelow, falseAtAndAbove - 1));
            }
            case YCondition y when !y.addStoneDepth() && y.surfaceDepthMultiplier() == 0 -> {
                int anchor = context.resolveAnchorY(y.anchor());
                yield inverted ? between(Integer.MIN_VALUE, anchor - 1) : between(anchor, Integer.MAX_VALUE);
            }
            case StoneDepthCondition depth when !inverted && DepthLimit.canRepresent(depth) -> {
                DepthLimit limit = new DepthLimit(depth.offset(), depth.addSurfaceDepth(), depth.secondaryDepthRange());
                yield depth.surfaceType() == CaveSurface.CEILING
                        ? new RuleGate(Integer.MIN_VALUE, Integer.MAX_VALUE, false, null, limit)
                        : new RuleGate(Integer.MIN_VALUE, Integer.MAX_VALUE, false, limit, null);
            }
            case AbovePreliminarySurfaceCondition ignored when !inverted -> new RuleGate(Integer.MIN_VALUE, Integer.MAX_VALUE, true, null, null);
            default -> OPEN;
        };
    }

    private static RuleGate between(int minY, int maxY) {
        return new RuleGate(minY, maxY, false, null, null);
    }

    /** For a rule behind both gates. Keeping either limit is enough. */
    RuleGate and(RuleGate other) {
        return new RuleGate(
                Math.max(minY, other.minY), Math.min(maxY, other.maxY), aboveSurface || other.aboveSurface,
                floor == null ? other.floor : floor, ceiling == null ? other.ceiling : ceiling);
    }

    /** For two rules, each behind its own gate. */
    RuleGate or(RuleGate other) {
        return new RuleGate(
                Math.min(minY, other.minY), Math.max(maxY, other.maxY), aboveSurface && other.aboveSurface,
                DepthLimit.max(floor, other.floor), DepthLimit.max(ceiling, other.ceiling));
    }

    /** The highest stone depth accepted by one or several {@link StoneDepthCondition}. */
    record DepthLimit(int offset, boolean addSurfaceDepth, int secondaryDepthRange) {

        /** Far more than the height of a world, and far from the overflows that vanilla would have. */
        private static final int MAX_TERM = 1 << 20;

        static boolean canRepresent(StoneDepthCondition condition) {
            return Math.abs((long) condition.offset()) <= MAX_TERM && condition.secondaryDepthRange() >= 0 && condition.secondaryDepthRange() <= MAX_TERM;
        }

        static DepthLimit max(DepthLimit a, DepthLimit b) {
            if (a == null || b == null) {
                return null;
            }
            return new DepthLimit(
                    Math.max(a.offset, b.offset), a.addSurfaceDepth || b.addSurfaceDepth, Math.max(a.secondaryDepthRange, b.secondaryDepthRange));
        }

        /** In the current column. Terms that may come from different conditions only count when they raise the limit. */
        int inColumn(MaterialRuleContext context) {
            int limit = 1 + offset;
            if (addSurfaceDepth) {
                limit += Math.max(0, context.surfaceDepth());
            }
            if (secondaryDepthRange != 0) {
                limit += Math.max(0, (int) Mth.map(context.getSurfaceSecondary(), -1.0, 1.0, 0.0, secondaryDepthRange));
            }
            return limit;
        }
    }
}
