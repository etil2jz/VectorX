package xyz.blanchot.vectorx.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import xyz.blanchot.vectorx.biome.BiomeTreeLeaf;

@Mixin(targets = "net.minecraft.world.level.biome.Climate$RTree$Leaf")
public abstract class BiomeTreeLeafMixin implements BiomeTreeLeaf {

    @Shadow
    @Final
    private Object value;

    @Unique
    private int vectorx$ordinal;

    @Override
    public int vectorx$ordinal() {
        return this.vectorx$ordinal;
    }

    @Override
    public void vectorx$setOrdinal(int ordinal) {
        this.vectorx$ordinal = ordinal;
    }

    @Override
    public Object vectorx$value() {
        return this.value;
    }
}
