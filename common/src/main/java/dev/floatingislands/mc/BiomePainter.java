package dev.floatingislands.mc;

import dev.floatingislands.core.BiomeArea;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.chunk.ChunkAccess;

/**
 * Changes the real biome inside biome areas (the domes), the way /fillbiome does: the world's biome grid is stored in
 * 4-block cells, and each cell whose middle is inside an area gets the area's biome. Every other cell keeps its own.
 */
final class BiomePainter {
    private BiomePainter() {
    }

    /**
     * For the build command: repaints every chunk an area touches, then sends the new biomes to the players. Each
     * cell's old biome is noted in the snapshot first, so undo can give the ground back its own biome.
     */
    static void paint(ServerLevel level, int ox, int oy, int oz, List<BiomeArea> areas, Snapshot snapshot) {
        if (areas.isEmpty()) {
            return;
        }
        Registry<Biome> registry = level.registryAccess().registryOrThrow(Registries.BIOME);
        List<ChunkAccess> changed = new ArrayList<>();
        Climate.Sampler sampler = level.getChunkSource().randomState().sampler();
        for (BiomeArea a : areas) {
            int x0 = (ox + a.x() - a.r()) >> 4, x1 = (ox + a.x() + a.r()) >> 4, z0 = (oz + a.z() - a.r()) >> 4, z1 = (oz + a.z() + a.r()) >> 4;
            for (int cx = x0; cx <= x1; cx++) {
                for (int cz = z0; cz <= z1; cz++) {
                    ChunkAccess chunk = level.getChunk(cx, cz);
                    if (fill(chunk, registry, sampler, ox, oy, oz, areas, snapshot) && !changed.contains(chunk)) {
                        chunk.setUnsaved(true);
                        changed.add(chunk);
                    }
                }
            }
        }
        level.getChunkSource().chunkMap.resendBiomesForChunks(changed);
    }

    /** For world generation: repaints this one chunk. */
    static void paint(WorldGenLevel level, Climate.Sampler sampler, int chunkX, int chunkZ, int ox, int oy, int oz, List<BiomeArea> areas) {
        if (!areas.isEmpty()) {
            fill(level.getChunk(chunkX, chunkZ), level.registryAccess().registryOrThrow(Registries.BIOME), sampler, ox, oy, oz, areas, null);
        }
    }

    /** For undo: gives every recorded biome cell its old biome back, and sends the change to the players. */
    static void restore(ServerLevel level, Long2ObjectOpenHashMap<Holder<Biome>> old) {
        if (old.isEmpty()) {
            return;
        }
        LongOpenHashSet chunks = new LongOpenHashSet();
        old.keySet().forEach((long k) -> chunks.add(ChunkPos.asLong(QuartPos.toSection(BlockPos.getX(k)), QuartPos.toSection(BlockPos.getZ(k)))));
        Climate.Sampler sampler = level.getChunkSource().randomState().sampler();
        List<ChunkAccess> changed = new ArrayList<>();
        chunks.forEach((long c) -> {
            ChunkAccess chunk = level.getChunk(ChunkPos.getX(c), ChunkPos.getZ(c));
            chunk.fillBiomesFromNoise((qx, qy, qz, s) -> {
                Holder<Biome> was = old.get(BlockPos.asLong(qx, qy, qz));
                return was != null ? was : chunk.getNoiseBiome(qx, qy, qz);
            }, sampler);
            chunk.setUnsaved(true);
            changed.add(chunk);
        });
        level.getChunkSource().chunkMap.resendBiomesForChunks(changed);
    }

    private static boolean fill(ChunkAccess chunk, Registry<Biome> registry, Climate.Sampler sampler, int ox, int oy, int oz, List<BiomeArea> areas,
                                Snapshot snapshot) {
        int minX = chunk.getPos().getMinBlockX(), minZ = chunk.getPos().getMinBlockZ();
        List<BiomeArea> here = new ArrayList<>();
        for (BiomeArea a : areas) {
            if (ox + a.x() + a.r() >= minX && ox + a.x() - a.r() <= minX + 15 && oz + a.z() + a.r() >= minZ && oz + a.z() - a.r() <= minZ + 15) {
                here.add(a);
            }
        }
        if (here.isEmpty()) {
            return false;
        }
        List<Holder<Biome>> targets = new ArrayList<>();
        for (BiomeArea a : here) {
            Holder<Biome> target = null;
            for (String option : a.biome().split("\\|")) {                   // "a|b": the first biome the game knows
                ResourceLocation id = ResourceLocation.tryParse(option);
                target = id == null ? null : registry.getHolder(ResourceKey.create(Registries.BIOME, id)).orElse(null);
                if (target != null) {
                    break;
                }
            }
            targets.add(target);
        }
        chunk.fillBiomesFromNoise((qx, qy, qz, s) -> {
            int x = QuartPos.toBlock(qx) + 2 - ox, y = QuartPos.toBlock(qy) + 2 - oy, z = QuartPos.toBlock(qz) + 2 - oz;
            for (int i = 0; i < here.size(); i++) {
                if (targets.get(i) != null && here.get(i).contains(x, y, z)) {
                    if (snapshot != null) {
                        snapshot.recordBiome(qx, qy, qz, chunk.getNoiseBiome(qx, qy, qz));
                    }
                    return targets.get(i);
                }
            }
            return chunk.getNoiseBiome(qx, qy, qz);
        }, sampler);
        return true;
    }
}
