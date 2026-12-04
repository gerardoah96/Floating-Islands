package dev.floatingislands.fabric;

import dev.floatingislands.mc.FloatingIslandsMod;
import java.nio.file.Path;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;

/** Fabric entry point: hooks the shared mod into Fabric's events and registers the island feature. */
public final class FloatingIslandsFabric extends FloatingIslandsMod implements ModInitializer {
    @Override
    public void onInitialize() {
        start();
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(MOD_ID, "islands");
        Registry.register(BuiltInRegistries.FEATURE, id, newIslandFeature());
        ResourceKey<PlacedFeature> placed = ResourceKey.create(Registries.PLACED_FEATURE, id);
        // All three dimensions get the feature; the config decides what actually spawns in each.
        BiomeModifications.addFeature(BiomeSelectors.foundInOverworld(), GenerationStep.Decoration.SURFACE_STRUCTURES, placed);
        BiomeModifications.addFeature(BiomeSelectors.foundInTheNether(), GenerationStep.Decoration.SURFACE_STRUCTURES, placed);
        BiomeModifications.addFeature(BiomeSelectors.foundInTheEnd(), GenerationStep.Decoration.SURFACE_STRUCTURES, placed);
        ResourceLocation sweep = ResourceLocation.fromNamespaceAndPath(MOD_ID, "lava_sweep");
        Registry.register(BuiltInRegistries.FEATURE, sweep, newLavaSweep());
        BiomeModifications.addFeature(BiomeSelectors.foundInOverworld(), GenerationStep.Decoration.TOP_LAYER_MODIFICATION,
                ResourceKey.create(Registries.PLACED_FEATURE, sweep));
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> onRegisterCommands(dispatcher));
        ServerTickEvents.END_SERVER_TICK.register(this::onServerTick);
        ServerLifecycleEvents.SERVER_STARTED.register(this::onServerStarted);
        ServerLifecycleEvents.SERVER_STOPPED.register(this::onServerStopped);
    }

    @Override
    protected Path configDir() {
        return FabricLoader.getInstance().getConfigDir();
    }

    @Override
    protected boolean isModLoaded(String modId) {
        return FabricLoader.getInstance().isModLoaded(modId);
    }

    @Override
    protected String loaderName() {
        return "Fabric";
    }
}
