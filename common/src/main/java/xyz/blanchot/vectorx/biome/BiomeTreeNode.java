package xyz.blanchot.vectorx.biome;

import net.minecraft.world.level.biome.Climate;

/** Added to {@code Climate.RTree.Node}, which other packages cannot access. */
public interface BiomeTreeNode {

    Climate.Parameter[] vectorx$parameterSpace();

    /** @return null for a leaf */
    default Object[] vectorx$children() {
        return null;
    }
}
