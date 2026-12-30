package xyz.blanchot.vectorx.biome;

import net.minecraft.world.level.biome.Climate;

public interface BiomeTreeNode {

    Climate.Parameter[] vectorx$parameterSpace();

    // null for a leaf
    default Object[] vectorx$children() {
        return null;
    }
}
