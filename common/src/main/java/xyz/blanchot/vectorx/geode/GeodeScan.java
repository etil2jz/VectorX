package xyz.blanchot.vectorx.geode;

import com.mojang.datafixers.util.Pair;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.synth.NormalNoise;

import java.util.List;

@FunctionalInterface
public interface GeodeScan {

    String CONFIG_KEY = "geodes";

    // null = vanilla must try every block
    Iterable<BlockPos> find(BlockPos from, BlockPos to, List<Pair<BlockPos, Integer>> centers, NormalNoise noise, double noiseMultiplier, double outerCrust);
}
