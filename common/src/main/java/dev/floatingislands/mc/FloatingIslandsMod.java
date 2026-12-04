package dev.floatingislands.mc;

import com.mojang.brigadier.CommandDispatcher;
import java.nio.file.Path;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Everything the mod does that is the same on every mod loader. Each loader (Fabric, NeoForge) has a small subclass
 * that says where the config folder is, whether another mod is installed, and hooks these methods to its own events:
 * server ticks, server start and stop, and command registration. The world-generation feature is made here too; each
 * loader registers it its own way.
 */
public abstract class FloatingIslandsMod {
    public static final String MOD_ID = "floatingislands";
    public static final Logger LOG = LoggerFactory.getLogger(MOD_ID);
    static final JobRunner JOBS = new JobRunner();
    static final BuildWizard WIZARD = new BuildWizard(JOBS);
    private static FloatingIslandsMod platform;

    /** The loader the mod is running on. Set once, when the loader starts the mod. */
    static FloatingIslandsMod platform() {
        return platform;
    }

    /** The folder the loader keeps config files in. */
    protected abstract Path configDir();

    /** Whether a mod with this id is installed. Used for optional support (Lootr, FTB Chunks, Cobblemon...). */
    protected abstract boolean isModLoaded(String modId);

    /** The loader's name, for the log. */
    protected abstract String loaderName();

    /** Call once from the loader's entry point, before anything else. */
    protected final void start() {
        platform = this;
        WorldIslands.configure(SpawnConfig.load(configDir()));
        Compat.detect(this::isModLoaded);
        LOG.info("Floating Islands loaded on {}", loaderName());
    }

    /** The world-generation feature that places islands. Each loader registers it under floatingislands:islands. */
    protected static Feature<NoneFeatureConfiguration> newIslandFeature() {
        return new IslandFeature(NoneFeatureConfiguration.CODEC);
    }

    /** The continent's lava sweep, run last when a chunk is decorated (see {@link LavaSweep}). */
    protected static Feature<NoneFeatureConfiguration> newLavaSweep() {
        return new LavaSweep(NoneFeatureConfiguration.CODEC);
    }

    protected final void onRegisterCommands(CommandDispatcher<CommandSourceStack> dispatcher) {
        FislandsCommand.register(dispatcher, WIZARD);
    }

    protected final void onServerStarted(MinecraftServer server) {
        WorldIslands.serverStarted(server);
        Pregen.serverStarted(server, JOBS);
        ContinentJob.resume(server, JOBS);                                  // a continent build left unfinished carries on
    }

    protected final void onServerTick(MinecraftServer server) {
        JOBS.tick(server);
        Pregen.tick(server);
        CrystalPulse.tick(server);
    }

    protected final void onServerStopped(MinecraftServer server) {
        Pregen.serverStopped();
        CrystalPulse.serverStopped();
        JOBS.clear();
        WIZARD.clear();
        WorldIslands.serverStopped();
    }
}
