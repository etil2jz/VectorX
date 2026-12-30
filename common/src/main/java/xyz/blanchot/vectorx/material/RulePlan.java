package xyz.blanchot.vectorx.material;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.SurfaceRules;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

public final class RulePlan {

    // GatedRules has one bit per step
    static final int MAX_STEPS = Long.SIZE;

    private final List<Step> steps;

    private RulePlan(List<Step> steps) {
        this.steps = steps;
    }

    // Must not apply any source, or exceptions from other mods' rules would be mistaken for ours.
    // null if there is nothing to gain over vanilla
    public static RulePlan of(SurfaceRules.RuleSource rule, SurfaceRules.Context context) {
        Node root = analyze(rule, context);
        if (root == null || root instanceof Leaf) {
            return null;
        }
        List<Step> steps = new ArrayList<>();
        addSteps(root, RuleGate.OPEN, List.of(), steps);
        return steps.size() > MAX_STEPS ? null : new RulePlan(steps);
    }

    public SurfaceRules.SurfaceRule apply(SurfaceRules.Context context) {
        Compiler compiler = new Compiler(context);
        int count = steps.size();
        RuleGate[] gates = new RuleGate[count];
        SurfaceRules.SurfaceRule[] rules = new SurfaceRules.SurfaceRule[count];
        for (int i = 0; i < count; i++) {
            gates[i] = steps.get(i).gate;
            rules[i] = compiler.compile(steps.get(i));
        }
        return new GatedRules(context, gates, rules);
    }

    // null if the rule never applies
    private static Node analyze(SurfaceRules.RuleSource rule, SurfaceRules.Context context) {
        if (rule instanceof SurfaceRules.TestRuleSource test) {
            Node then = analyze(test.thenRun(), context);
            return then == null ? null : new Guarded(test.ifTrue(), then, RuleGate.of(test.ifTrue(), context).and(then.gate()));
        }
        if (rule instanceof SurfaceRules.SequenceRuleSource sequence) {
            List<Node> children = new ArrayList<>();
            for (SurfaceRules.RuleSource child : sequence.sequence()) {
                Node node = analyze(child, context);
                if (node instanceof Sequence nested) {
                    children.addAll(nested.children);
                } else if (node != null) {
                    children.add(node);
                }
                if (!children.isEmpty() && children.getLast().alwaysApplies()) {
                    break;
                }
            }
            return switch (children.size()) {
                case 0 -> null;
                case 1 -> children.getFirst();
                default -> new Sequence(children, children.stream().map(Node::gate).reduce(RuleGate::or).orElseThrow());
            };
        }
        return new Leaf(rule);
    }

    private static void addSteps(Node node, RuleGate outer, List<SurfaceRules.ConditionSource> conditions, List<Step> steps) {
        if (node instanceof Sequence sequence) {
            for (Node child : sequence.children) {
                addSteps(child, outer, conditions, steps);
            }
        } else if (node instanceof Guarded guarded && guarded.then instanceof Sequence sequence && sequence.hasNarrowerChild()) {
            // only split when the gate of a child is narrower than the whole
            List<SurfaceRules.ConditionSource> all = new ArrayList<>(conditions);
            all.add(guarded.condition);
            addSteps(sequence, outer.and(guarded.gate), all, steps);
        } else {
            steps.add(new Step(outer.and(node.gate()), conditions, node));
        }
    }

    private record Step(RuleGate gate, List<SurfaceRules.ConditionSource> conditions, Node node) {
    }

    private sealed interface Node {

        RuleGate gate();

        default boolean alwaysApplies() {
            return false;
        }
    }

    private record Leaf(SurfaceRules.RuleSource rule) implements Node {

        @Override
        public RuleGate gate() {
            return RuleGate.OPEN;
        }

        @Override
        public boolean alwaysApplies() {
            return rule instanceof SurfaceRules.BlockRuleSource;
        }
    }

    private record Guarded(SurfaceRules.ConditionSource condition, Node then, RuleGate gate) implements Node {
    }

    private record Sequence(List<Node> children, RuleGate gate) implements Node {

        boolean hasNarrowerChild() {
            for (Node child : children) {
                if (!child.gate().equals(gate)) {
                    return true;
                }
            }
            return false;
        }
    }

    private static final class Compiler {

        private final SurfaceRules.Context context;
        // vanilla compiles and tests a condition again for each rule that uses it
        private final Map<SurfaceRules.ConditionSource, SurfaceRules.Condition> conditions = new IdentityHashMap<>();

        Compiler(SurfaceRules.Context context) {
            this.context = context;
        }

        SurfaceRules.SurfaceRule compile(Step step) {
            SurfaceRules.SurfaceRule rule = compile(step.node);
            for (SurfaceRules.ConditionSource condition : step.conditions.reversed()) {
                rule = guard(compile(condition), rule);
            }
            return rule;
        }

        private SurfaceRules.SurfaceRule compile(Node node) {
            return switch (node) {
                case Leaf(SurfaceRules.RuleSource rule) -> rule.apply(context);
                case Guarded guarded -> guard(compile(guarded.condition), compile(guarded.then));
                case Sequence sequence -> {
                    SurfaceRules.SurfaceRule[] children = new SurfaceRules.SurfaceRule[sequence.children.size()];
                    for (int i = 0; i < children.length; i++) {
                        children[i] = compile(sequence.children.get(i));
                    }
                    yield firstOf(children);
                }
            };
        }

        private SurfaceRules.Condition compile(SurfaceRules.ConditionSource source) {
            SurfaceRules.Condition condition = conditions.get(source);
            if (condition == null) {
                condition = source.apply(context);
                conditions.put(source, condition);
            }
            return condition;
        }

        private static SurfaceRules.SurfaceRule guard(SurfaceRules.Condition condition, SurfaceRules.SurfaceRule then) {
            return (blockX, blockY, blockZ) -> condition.test() ? then.tryApply(blockX, blockY, blockZ) : null;
        }

        private static SurfaceRules.SurfaceRule firstOf(SurfaceRules.SurfaceRule[] children) {
            return (blockX, blockY, blockZ) -> {
                for (SurfaceRules.SurfaceRule child : children) {
                    BlockState block = child.tryApply(blockX, blockY, blockZ);
                    if (block != null) {
                        return block;
                    }
                }
                return null;
            };
        }
    }
}
