package xyz.blanchot.vectorx.geode;

import com.mojang.datafixers.util.Pair;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.synth.Noise;

import java.util.List;

/** What {@code VectorX.GEODES} holds while the optimization is enabled. */
@FunctionalInterface
public interface GeodeScan {

    String CONFIG_KEY = "geodes";

    /**
     * Finds the blocks of a box that can be part of a geode.
     *
     * @param centers    what the geode grows around, each with what is added to the squared distance to it
     * @param outerCrust the lowest sum of a block that is part of the geode
     * @return the blocks in the order of {@link BlockPos#betweenClosed(BlockPos, BlockPos)}, or {@code null} if vanilla
     * must try them all
     */
    Iterable<BlockPos> find(BlockPos from, BlockPos to, List<Pair<BlockPos, Integer>> centers, Noise noise, double noiseMultiplier, double outerCrust);
}
