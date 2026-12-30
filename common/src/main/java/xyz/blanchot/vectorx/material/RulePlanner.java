package xyz.blanchot.vectorx.material;

import net.minecraft.world.level.levelgen.material.MaterialRuleContext;
import net.minecraft.world.level.levelgen.material.rule.MaterialRule;

/** What {@code VectorX.MATERIAL_RULES} holds while the optimization is enabled. There is no vector version: it was no faster. */
@FunctionalInterface
public interface RulePlanner {

    String CONFIG_KEY = "materialRules";

    /**
     * @return {@code null} if the vanilla code must compile the rules
     */
    RulePlan plan(MaterialRule rule, MaterialRuleContext context);
}
