package xyz.blanchot.vectorx.material;

import net.minecraft.world.level.levelgen.material.MaterialRuleContext;
import net.minecraft.world.level.levelgen.material.rule.MaterialRule;

// A vector version was no faster.
@FunctionalInterface
public interface RulePlanner {

    String CONFIG_KEY = "materialRules";

    // null = vanilla must compile the rules
    RulePlan plan(MaterialRule rule, MaterialRuleContext context);
}
