package xyz.blanchot.vectorx.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.level.levelgen.ChunkTerrainBuilder;
import net.minecraft.world.level.levelgen.material.MaterialRuleContext;
import net.minecraft.world.level.levelgen.material.rule.MaterialRule;
import net.minecraft.world.level.levelgen.material.rule.RuleEvaluator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import xyz.blanchot.vectorx.VectorX;
import xyz.blanchot.vectorx.material.RulePlan;
import xyz.blanchot.vectorx.material.RulePlanner;

@Mixin(ChunkTerrainBuilder.class)
public abstract class ChunkTerrainBuilderMixin {

    @WrapOperation(
            method = "<init>",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/level/levelgen/material/rule/MaterialRule;compile(Lnet/minecraft/world/level/levelgen/material/MaterialRuleContext;)Lnet/minecraft/world/level/levelgen/material/rule/RuleEvaluator;"
            )
    )
    private RuleEvaluator vectorx$compile(MaterialRule rule, MaterialRuleContext context, Operation<RuleEvaluator> original) {
        RulePlanner planner = VectorX.MATERIAL_RULES.active();
        RulePlan plan = null;
        if (planner != null) {
            try {
                plan = planner.plan(rule, context);
            } catch (Throwable t) {
                VectorX.MATERIAL_RULES.disable(t);
            }
        }
        // Outside the try: this runs code from Minecraft and other mods, whose exceptions are not VectorX's to handle.
        return plan == null ? original.call(rule, context) : plan.compile(context);
    }
}
