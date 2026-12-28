package xyz.blanchot.vectorx.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import xyz.blanchot.vectorx.biome.BiomeTreeNode;

import java.util.List;

@Mixin(targets = "net.minecraft.world.level.biome.Climate$RTree$SubTree")
public abstract class BiomeTreeSubTreeMixin implements BiomeTreeNode {

    /** The {@code children} field, whose type is not accessible from here. */
    @Unique
    private Object[] vectorx$children;

    @Inject(method = "<init>(Ljava/util/List;Ljava/util/List;)V", at = @At("TAIL"))
    private void vectorx$init(List<?> parameterSpace, List<?> children, CallbackInfo ci) {
        this.vectorx$children = children.toArray();
    }

    @Override
    public Object[] vectorx$children() {
        return this.vectorx$children;
    }
}
