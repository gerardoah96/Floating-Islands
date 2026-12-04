package dev.floatingislands.neoforge;

import dev.floatingislands.mc.FloatingIslandsMod;
import java.nio.file.Path;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * NeoForge entry point: hooks the shared mod into NeoForge's events and registers the island feature. The feature is
 * added to overworld, Nether and End biomes by the biome modifier files in data/floatingislands/neoforge/biome_modifier.
 */
@Mod(FloatingIslandsMod.MOD_ID)
public final class FloatingIslandsNeoForge extends FloatingIslandsMod {
    private static final DeferredRegister<Feature<?>> FEATURES = DeferredRegister.create(Registries.FEATURE, MOD_ID);

    static {
        FEATURES.register("islands", FloatingIslandsMod::newIslandFeature);
        FEATURES.register("lava_sweep", FloatingIslandsMod::newLavaSweep);
    }

    public FloatingIslandsNeoForge(IEventBus modBus) {
        start();
        FEATURES.register(modBus);
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> onRegisterCommands(e.getDispatcher()));
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> onServerTick(e.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent e) -> onServerStarted(e.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> onServerStopped(e.getServer()));
    }

    @Override
    protected Path configDir() {
        return FMLPaths.CONFIGDIR.get();
    }

    @Override
    protected boolean isModLoaded(String modId) {
        return ModList.get().isLoaded(modId);
    }

    @Override
    protected String loaderName() {
        return "NeoForge";
    }
}
