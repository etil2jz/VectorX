package xyz.blanchot.vectorx.material;

import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.material.MaterialRuleContext;
import net.minecraft.world.level.levelgen.material.condition.BiomeCondition;
import net.minecraft.world.level.levelgen.material.condition.ConditionEvaluator;
import net.minecraft.world.level.levelgen.material.condition.MaterialCondition;
import net.minecraft.world.level.levelgen.material.condition.NotCondition;
import net.minecraft.world.level.levelgen.material.rule.BlockRule;
import net.minecraft.world.level.levelgen.material.rule.ConditionRule;
import net.minecraft.world.level.levelgen.material.rule.MaterialRule;
import net.minecraft.world.level.levelgen.material.rule.OreVeinRule;
import net.minecraft.world.level.levelgen.material.rule.RuleEvaluator;
import net.minecraft.world.level.levelgen.material.rule.SequenceRule;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class RulePlan {

    // GatedRules has one bit per step
    static final int MAX_STEPS = Long.SIZE;

    private final List<Step> steps;

    private RulePlan(List<Step> steps) {
        this.steps = steps;
    }

    // Must not compile anything, or exceptions from other mods' rules would be mistaken for ours.
    // null if there is nothing to gain over vanilla
    public static RulePlan of(MaterialRule rule, MaterialRuleContext context) {
        Node root = prune(rule, context);
        if (root == null || root instanceof Leaf) {
            return null;
        }
        List<Step> steps = new ArrayList<>();
        addSteps(root, RuleGate.OPEN, List.of(), steps);
        return steps.size() > MAX_STEPS ? null : new RulePlan(steps);
    }

    public RuleEvaluator compile(MaterialRuleContext context) {
        Compiler compiler = new Compiler(context);
        int count = steps.size();
        RuleGate[] gates = new RuleGate[count];
        RuleEvaluator[] evaluators = new RuleEvaluator[count];
        OreVeinBlocks[] oreVeins = new OreVeinBlocks[count];
        for (int i = 0; i < count; i++) {
            Step step = steps.get(i);
            gates[i] = step.gate;
            evaluators[i] = compiler.compile(step);
            if (step.node instanceof Leaf(MaterialRule rule) && rule instanceof OreVeinRule oreVein) {
                oreVeins[i] = OreVeinBlocks.of(oreVein, context);
            }
        }
        return new GatedRules(context, gates, evaluators, oreVeins);
    }

    static MaterialCondition unwrap(MaterialCondition condition) {
        MaterialCondition unwrapped = condition;
        while (unwrapped instanceof MaterialCondition.HolderHolder(Holder<MaterialCondition> holder)) {
            unwrapped = holder.value();
        }
        return unwrapped;
    }

    private static MaterialRule unwrap(MaterialRule rule) {
        MaterialRule unwrapped = rule;
        while (unwrapped instanceof MaterialRule.HolderHolder(Holder<MaterialRule> holder)) {
            unwrapped = holder.value();
        }
        return unwrapped;
    }

    // null if the rule never applies in this chunk
    private static Node prune(MaterialRule wrapped, MaterialRuleContext context) {
        MaterialRule rule = unwrap(wrapped);
        if (rule instanceof ConditionRule condition) {
            Outcome outcome = outcome(condition.ifTrue(), context.possibleBiomes());
            Node then = outcome == Outcome.NEVER ? null : prune(condition.thenRun(), context);
            if (then == null || outcome == Outcome.ALWAYS) {
                return then;
            }
            return new Guarded(unwrap(condition.ifTrue()), then, RuleGate.of(condition.ifTrue(), context).and(then.gate()));
        }
        if (rule instanceof SequenceRule sequence) {
            List<Node> children = new ArrayList<>();
            for (MaterialRule child : sequence.sequence()) {
                Node node = prune(child, context);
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

    private static Outcome outcome(MaterialCondition wrapped, Set<Holder<Biome>> possibleBiomes) {
        MaterialCondition condition = unwrap(wrapped);
        if (condition instanceof NotCondition(MaterialCondition target)) {
            return switch (outcome(target, possibleBiomes)) {
                case ALWAYS -> Outcome.NEVER;
                case NEVER -> Outcome.ALWAYS;
                case UNKNOWN -> Outcome.UNKNOWN;
            };
        }
        if (possibleBiomes == null || !(condition instanceof BiomeCondition biomeCondition)) {
            return Outcome.UNKNOWN;
        }
        if (biomeCondition.biomes().stream().noneMatch(possibleBiomes::contains)) {
            return Outcome.NEVER;
        }
        return possibleBiomes.stream().allMatch(biomeCondition.biomes()::contains) ? Outcome.ALWAYS : Outcome.UNKNOWN;
    }

    private static void addSteps(Node node, RuleGate outer, List<MaterialCondition> conditions, List<Step> steps) {
        if (node instanceof Sequence sequence) {
            for (Node child : sequence.children) {
                addSteps(child, outer, conditions, steps);
            }
        } else if (node instanceof Guarded guarded && guarded.then instanceof Sequence sequence && sequence.hasNarrowerChild()) {
            // only split when the gate of a child is narrower than the whole
            List<MaterialCondition> all = new ArrayList<>(conditions);
            all.add(guarded.condition);
            addSteps(sequence, outer.and(guarded.gate), all, steps);
        } else {
            steps.add(new Step(outer.and(node.gate()), conditions, node));
        }
    }

    private enum Outcome {
        ALWAYS, NEVER, UNKNOWN
    }

    private record Step(RuleGate gate, List<MaterialCondition> conditions, Node node) {
    }

    private sealed interface Node {

        RuleGate gate();

        default boolean alwaysApplies() {
            return false;
        }
    }

    private record Leaf(MaterialRule rule) implements Node {

        @Override
        public RuleGate gate() {
            return RuleGate.OPEN;
        }

        @Override
        public boolean alwaysApplies() {
            return rule instanceof BlockRule;
        }
    }

    private record Guarded(MaterialCondition condition, Node then, RuleGate gate) implements Node {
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

        private final MaterialRuleContext context;
        // vanilla compiles and tests a condition again for each rule that uses it
        private final Map<MaterialCondition, ConditionEvaluator> conditions = new IdentityHashMap<>();

        Compiler(MaterialRuleContext context) {
            this.context = context;
        }

        RuleEvaluator compile(Step step) {
            RuleEvaluator evaluator = compile(step.node);
            for (MaterialCondition condition : step.conditions.reversed()) {
                evaluator = guard(compile(condition), evaluator);
            }
            return evaluator;
        }

        private RuleEvaluator compile(Node node) {
            return switch (node) {
                case Leaf(MaterialRule rule) -> rule.compile(context);
                case Guarded guarded -> guard(compile(guarded.condition), compile(guarded.then));
                case Sequence sequence -> {
                    RuleEvaluator[] children = new RuleEvaluator[sequence.children.size()];
                    for (int i = 0; i < children.length; i++) {
                        children[i] = compile(sequence.children.get(i));
                    }
                    yield firstOf(children);
                }
            };
        }

        private ConditionEvaluator compile(MaterialCondition condition) {
            ConditionEvaluator evaluator = conditions.get(condition);
            if (evaluator == null) {
                evaluator = condition.compile(context);
                conditions.put(condition, evaluator);
            }
            return evaluator;
        }

        private static RuleEvaluator guard(ConditionEvaluator condition, RuleEvaluator then) {
            return (blockX, blockY, blockZ) -> condition.test() ? then.tryApply(blockX, blockY, blockZ) : null;
        }

        private static RuleEvaluator firstOf(RuleEvaluator[] children) {
            return (blockX, blockY, blockZ) -> {
                for (RuleEvaluator child : children) {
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
