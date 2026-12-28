package xyz.blanchot.vectorx.mixin;

import net.minecraft.world.level.biome.Climate;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import xyz.blanchot.vectorx.biome.BiomeTreeNode;

@Mixin(targets = "net.minecraft.world.level.biome.Climate$RTree$Node")
public abstract class BiomeTreeNodeMixin implements BiomeTreeNode {

    @Shadow
    @Final
    protected Climate.Parameter[] parameterSpace;

    @Override
    public Climate.Parameter[] vectorx$parameterSpace() {
        return this.parameterSpace;
    }
}
