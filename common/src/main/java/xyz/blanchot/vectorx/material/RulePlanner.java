package xyz.blanchot.vectorx.material;

import net.minecraft.world.level.levelgen.SurfaceRules;

// A vector version was no faster.
@FunctionalInterface
public interface RulePlanner {

    String CONFIG_KEY = "materialRules";

    // null = vanilla must apply the rules
    RulePlan plan(SurfaceRules.RuleSource rule, SurfaceRules.Context context);
}
