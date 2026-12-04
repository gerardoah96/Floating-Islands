package dev.floatingislands.core;

import java.util.List;

/**
 * What a build produces.
 *
 * @param blocks     the blocks to place, relative to the build's centre and ground level
 * @param dugColumns each dug column as {x, z, base}: the game side also clears whatever stands above base there
 * @param lifts      each column of land an island carries up with it, as {x, z, ground, rise}: the game side copies
 *                   the real blocks from three below the ground height upward (soil, plants, trees) up by "rise"
 * @param biomes     parts whose real biome is changed (a biome dome), relative to the build's centre
 * @param summary    a few lines describing what was rolled
 * @param placements game structures to stand on the islands, as {token, x, y, z}: the structure the game side planned
 *                   under that token goes with its reference point at (x, y, z), relative to the build's centre
 */
public record BuildResult(BlockBuffer blocks, List<long[]> dugColumns, List<long[]> lifts, List<BiomeArea> biomes, List<String> summary,
                          List<long[]> placements) {
}
