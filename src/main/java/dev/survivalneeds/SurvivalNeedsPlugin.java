package dev.survivalneeds;

import com.hypixel.hytale.assetstore.event.LoadedAssetsEvent;
import com.hypixel.hytale.server.core.HytaleServer;
import com.hypixel.hytale.server.core.modules.entitystats.asset.EntityStatType;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.plugin.JavaPluginInit;
import dev.survivalneeds.core.ConfigLoader;
import dev.survivalneeds.core.HudLayouts;
import dev.survivalneeds.core.NeedsConfig;
import dev.survivalneeds.core.NutritionRegistry;
import dev.survivalneeds.hytale.ConsumptionSystems;
import dev.survivalneeds.hytale.HudCommand;
import dev.survivalneeds.hytale.NeedsCommand;
import dev.survivalneeds.hytale.PlayerNeedsService;

import javax.annotation.Nonnull;
import java.nio.file.Path;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;

public class SurvivalNeedsPlugin extends JavaPlugin {

    public static final String STAT_HUNGER = "SurvivalNeeds_Hunger";
    public static final String STAT_THIRST = "SurvivalNeeds_Thirst";

    private static SurvivalNeedsPlugin instance;

    private final NutritionRegistry registry = new NutritionRegistry();
    private volatile NeedsConfig config = new NeedsConfig();
    private ConfigLoader loader;
    private HudLayouts hudLayouts;
    private PlayerNeedsService service;

    public SurvivalNeedsPlugin(@Nonnull JavaPluginInit init) { super(init); }

    public static SurvivalNeedsPlugin get() { return instance; }
    public NutritionRegistry registry() { return registry; }
    public NeedsConfig config() { return config; }
    public HudLayouts hudLayouts() { return hudLayouts; }
    public PlayerNeedsService service() { return service; }

    public void log(Level level, String msg) { getLogger().at(level).log("[SurvivalNeeds] " + msg); }

    @Override
    protected void setup() {
        instance = this;
        loader = new ConfigLoader(Path.of("plugin-data", "SurvivalNeeds"), m -> log(Level.WARNING, m), m -> log(Level.INFO, m));
        reload();
        hudLayouts = new HudLayouts(Path.of("plugin-data", "SurvivalNeeds", "HudLayouts.json"),
                m -> log(Level.WARNING, m));
        service = new PlayerNeedsService(this);
        getEntityStoreRegistry().registerSystem(new ConsumptionSystems.Start(service));
        getEntityStoreRegistry().registerSystem(new ConsumptionSystems.DropRequest(service));
        getEntityStoreRegistry().registerSystem(new ConsumptionSystems.Drop(service));
        getEntityStoreRegistry().registerSystem(new ConsumptionSystems.Place(service));
        getCommandRegistry().registerCommand(new NeedsCommand(this));
        getCommandRegistry().registerCommand(new HudCommand(this));

        // Les index des stats ne sont garantis qu'après le chargement des assets.
        getEventRegistry().register(LoadedAssetsEvent.class, EntityStatType.class, this::onStatsLoaded);
    }

    @Override
    protected void start() {
        long period = Math.max(100, config.Detection.PollIntervalMs);
        @SuppressWarnings("unchecked")
        ScheduledFuture<Void> task = (ScheduledFuture<Void>) HytaleServer.get().getTaskScheduler().scheduleWithFixedDelay(
                () -> {
                    try { service.poll(); }
                    catch (Throwable t) { log(Level.SEVERE, "Erreur dans la boucle principale : " + t); }
                },
                2000, period, TimeUnit.MILLISECONDS);
        getTaskRegistry().registerTask(task);
        log(Level.INFO, "Démarré. " + registry.size() + " règle(s) de nutrition chargée(s).");
    }

    @Override
    protected void shutdown() {
        hudLayouts.save();
        service.clearAll();
    }

    /** Recharge Config.json et les fichiers de nutrition (la couche API est conservée). */
    public void reload() {
        config = loader.loadConfig();
        loader.loadNutrition(registry);
    }

    private void onStatsLoaded(LoadedAssetsEvent<?, EntityStatType, ?> event) { service.resolveStatIndices(); }
}
