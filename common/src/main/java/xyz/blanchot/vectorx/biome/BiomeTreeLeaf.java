package xyz.blanchot.vectorx.biome;

/** Added to {@code Climate.RTree.Leaf}. */
public interface BiomeTreeLeaf extends BiomeTreeNode {

    /** Only meaningful to the {@link BiomeTreeIndex} that has this leaf at this position. */
    int vectorx$ordinal();

    void vectorx$setOrdinal(int ordinal);

    Object vectorx$value();
}
