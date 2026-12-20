package clara.client;

import clara.client.bench.PlumaBench;
import clara.client.bridge.MinecraftBridge;
import clara.client.config.ProfileManager;
import clara.client.cosmetics.CosmeticsManager;
import clara.client.discord.DiscordRpcManager;
import clara.client.event.EventBus;
import clara.client.module.HudModule;
import clara.client.module.ModuleManager;
import clara.client.module.impl.ArmorStatusModule;
import clara.client.module.impl.AutoTextModule;
import clara.client.module.impl.BlockOutlineModule;
import clara.client.module.impl.BossbarModule;
import clara.client.module.impl.ChatModule;
import clara.client.module.impl.ClickTracker;
import clara.client.module.impl.ClockModule;
import clara.client.module.impl.ColorSaturationModule;
import clara.client.module.impl.ComboCounterModule;
import clara.client.module.impl.CoordsModule;
import clara.client.module.impl.CpsModule;
import clara.client.module.impl.CrosshairModule;
import clara.client.module.impl.DamageTintModule;
import clara.client.module.impl.DayCounterModule;
import clara.client.module.impl.DirectionHudModule;
import clara.client.module.impl.DiscordRpcModule;
import clara.client.module.impl.FogControlModule;
import clara.client.module.impl.FovModifierModule;
import clara.client.module.impl.FpsModule;
import clara.client.module.impl.FreelookModule;
import clara.client.module.impl.FullbrightModule;
import clara.client.module.impl.HitColorModule;
import clara.client.module.impl.HurtCamModule;
import clara.client.module.impl.ItemCounterModule;
import clara.client.module.impl.KeystrokesModule;
import clara.client.module.impl.LowFireModule;
import clara.client.module.impl.MemoryModule;
import clara.client.module.impl.MomentumModule;
import clara.client.module.impl.NickHiderModule;
import clara.client.module.impl.OldVisualsModule;
import clara.client.module.impl.OptiFineBoostModule;
import clara.client.module.impl.PackDisplayModule;
import clara.client.module.impl.PerformanceModule;
import clara.client.module.impl.PingModule;
import clara.client.module.impl.PlaytimeModule;
import clara.client.module.impl.PotionEffectsModule;
import clara.client.module.impl.ReachDisplayModule;
import clara.client.module.impl.SaturationModule;
import clara.client.module.impl.ScoreboardModule;
import clara.client.module.impl.ServerDisplayModule;
import clara.client.module.impl.SnaplookModule;
import clara.client.module.impl.StopwatchModule;
import clara.client.module.impl.TabListModule;
import clara.client.module.impl.TimeChangerModule;
import clara.client.module.impl.ToggleSprintModule;
import clara.client.module.impl.UnfocusedFpsModule;
import clara.client.module.impl.WeatherChangerModule;
import clara.client.module.impl.ZoomModule;
import clara.client.perf.EntityCullingEngine;
import clara.client.render.Animation;
import clara.client.render.ClaraTextureManager;
import clara.client.render.Render2D;
import clara.client.ui.ClaraMainMenu;
import clara.client.ui.HudEditorScreen;
import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.Display;

import java.util.List;

/**
 * Clara Client 1.8.9 Engine Core — 41 native modules covering HUD, PvP, Visuals, and Performance.
 */
public final class ClaraClient {
    public static final String NAME = "Pluma Client";
    public static final String VERSION = "0.2.0";

    private static final ClaraClient INSTANCE = new ClaraClient();

    private final EventBus eventBus = new EventBus();
    private final ModuleManager moduleManager = new ModuleManager();
    private ProfileManager profileManager;
    private CosmeticsManager cosmeticsManager;
    private DiscordRpcManager discordRpcManager;

    private ZoomModule zoomModule;
    private FreelookModule freelookModule;
    private PerformanceModule performanceModule;
    private ReachDisplayModule reachDisplayModule;
    private ComboCounterModule comboCounterModule;
    private CrosshairModule crosshairModule;
    private HitColorModule hitColorModule;
    private OldVisualsModule oldVisualsModule;
    private TimeChangerModule timeChangerModule;
    private WeatherChangerModule weatherChangerModule;
    private HurtCamModule hurtCamModule;
    private FovModifierModule fovModifierModule;
    private BlockOutlineModule blockOutlineModule;
    private LowFireModule lowFireModule;
    private FogControlModule fogControlModule;
    private DamageTintModule damageTintModule;
    private NickHiderModule nickHiderModule;
    private ColorSaturationModule colorSaturationModule;
    private BossbarModule bossbarModule;
    private ScoreboardModule scoreboardModule;
    private ChatModule chatModule;
    private TabListModule tabListModule;
    private CpsModule cpsModule;
    private KeystrokesModule keystrokesModule;
    private UnfocusedFpsModule unfocusedFpsModule;
    private DiscordRpcModule discordRpcModule;

    private volatile boolean started;
    private volatile boolean hudEditorOpen;
    private Class<?> generatedHostClass;
    private boolean rightShiftWasDown;

    private ClaraClient() {
    }

    public static ClaraClient get() {
        return INSTANCE;
    }

    public synchronized void bootstrap() {
        if (started) {
            return;
        }
        MinecraftBridge bridge = MinecraftBridge.get();
        bridge.init();

        // HUD modules (21)
        moduleManager.register(new FpsModule());
        cpsModule = moduleManager.register(new CpsModule());
        moduleManager.register(new ToggleSprintModule());
        keystrokesModule = moduleManager.register(new KeystrokesModule());
        moduleManager.register(new CoordsModule());
        moduleManager.register(new PingModule());
        moduleManager.register(new ServerDisplayModule());
        moduleManager.register(new ArmorStatusModule());
        moduleManager.register(new PotionEffectsModule());
        moduleManager.register(new DirectionHudModule());
        moduleManager.register(new ClockModule());
        moduleManager.register(new MemoryModule());
        moduleManager.register(new StopwatchModule());
        moduleManager.register(new PlaytimeModule());
        moduleManager.register(new DayCounterModule());
        moduleManager.register(new MomentumModule());
        moduleManager.register(new SaturationModule());
        moduleManager.register(new ItemCounterModule());
        moduleManager.register(new PackDisplayModule());
        bossbarModule = moduleManager.register(new BossbarModule());
        scoreboardModule = moduleManager.register(new ScoreboardModule());
        chatModule = moduleManager.register(new ChatModule());
        tabListModule = moduleManager.register(new TabListModule());

        // PvP & Combat modules (6)
        reachDisplayModule = moduleManager.register(new ReachDisplayModule());
        comboCounterModule = moduleManager.register(new ComboCounterModule());
        crosshairModule = moduleManager.register(new CrosshairModule());
        hitColorModule = moduleManager.register(new HitColorModule());
        oldVisualsModule = moduleManager.register(new OldVisualsModule());
        moduleManager.register(new AutoTextModule());

        // Visual & Camera modules (13 -> 3 core + 10 Lunar-parity)
        zoomModule = moduleManager.register(new ZoomModule());
        freelookModule = moduleManager.register(new FreelookModule());
        moduleManager.register(new FullbrightModule());
        timeChangerModule = moduleManager.register(new TimeChangerModule());
        weatherChangerModule = moduleManager.register(new WeatherChangerModule());
        hurtCamModule = moduleManager.register(new HurtCamModule());
        fovModifierModule = moduleManager.register(new FovModifierModule());
        blockOutlineModule = moduleManager.register(new BlockOutlineModule());
        lowFireModule = moduleManager.register(new LowFireModule());
        fogControlModule = moduleManager.register(new FogControlModule());
        moduleManager.register(new SnaplookModule());
        damageTintModule = moduleManager.register(new DamageTintModule());
        nickHiderModule = moduleManager.register(new NickHiderModule());
        colorSaturationModule = moduleManager.register(new ColorSaturationModule());

        // Performance & System modules (4)
        performanceModule = moduleManager.register(new PerformanceModule());
        unfocusedFpsModule = moduleManager.register(new UnfocusedFpsModule());
        moduleManager.register(new OptiFineBoostModule());
        discordRpcModule = moduleManager.register(new DiscordRpcModule());

        cosmeticsManager = new CosmeticsManager(bridge.getGameDir());
        discordRpcManager = new DiscordRpcManager(bridge.getGameDir());
        profileManager = new ProfileManager(bridge.getGameDir());
        boolean hadProfile = profileManager.hasActiveProfileFile();
        profileManager.load(moduleManager);
        if (!hadProfile) {
            profileManager.save(moduleManager);
        }
        discordRpcManager.start();
        if (discordRpcModule != null) {
            discordRpcModule.pushSnapshot();
        }

        try {
            if (Display.isCreated()) {
                Display.setTitle(NAME + " 1.8.9 \u2022 " + bridge.getLoaderDisplayBadge());
                ClaraTextureManager.applyWindowIcon();
            }
        } catch (Throwable ignored) {
        }

        started = true;
        if (PlumaBench.ENABLED) {
            PlumaBench.onPostInit();
        }
        System.out.println("[ClaraClient] Initialized " + moduleManager.getModules().size()
                + " modules on loader: " + bridge.getLoaderDisplayBadge());
    }

    public boolean isStarted() {
        return started;
    }

    public EventBus getEventBus() {
        return eventBus;
    }

    public ModuleManager getModuleManager() {
        return moduleManager;
    }

    public ProfileManager getProfileManager() {
        return profileManager;
    }

    public CosmeticsManager getCosmeticsManager() {
        return cosmeticsManager;
    }

    public DiscordRpcManager getDiscordRpcManager() {
        return discordRpcManager;
    }

    public ColorSaturationModule getColorSaturationModule() {
        return colorSaturationModule;
    }

    public BossbarModule getBossbarModule() {
        return bossbarModule;
    }

    public ScoreboardModule getScoreboardModule() {
        return scoreboardModule;
    }

    public ChatModule getChatModule() {
        return chatModule;
    }

    public TabListModule getTabListModule() {
        return tabListModule;
    }

    public String getDisplayUsername() {
        String raw = MinecraftBridge.get().getUsername();
        return nickHiderModule != null ? nickHiderModule.filterUsername(raw) : raw;
    }

    public ZoomModule getZoomModule() {
        return zoomModule;
    }

    public FreelookModule getFreelookModule() {
        return freelookModule;
    }

    public PerformanceModule getPerformanceModule() {
        return performanceModule;
    }

    public ReachDisplayModule getReachDisplayModule() {
        return reachDisplayModule;
    }

    public ComboCounterModule getComboCounterModule() {
        return comboCounterModule;
    }

    public CrosshairModule getCrosshairModule() {
        return crosshairModule;
    }

    public HitColorModule getHitColorModule() {
        return hitColorModule;
    }

    public OldVisualsModule getOldVisualsModule() {
        return oldVisualsModule;
    }

    public TimeChangerModule getTimeChangerModule() {
        return timeChangerModule;
    }

    public WeatherChangerModule getWeatherChangerModule() {
        return weatherChangerModule;
    }

    public HurtCamModule getHurtCamModule() {
        return hurtCamModule;
    }

    public FovModifierModule getFovModifierModule() {
        return fovModifierModule;
    }

    public BlockOutlineModule getBlockOutlineModule() {
        return blockOutlineModule;
    }

    public LowFireModule getLowFireModule() {
        return lowFireModule;
    }

    public FogControlModule getFogControlModule() {
        return fogControlModule;
    }

    public boolean isHudEditorOpen() {
        return hudEditorOpen;
    }

    public void setHudEditorOpen(boolean open) {
        this.hudEditorOpen = open;
    }

    public void saveConfig() {
        if (profileManager != null) {
            profileManager.save(moduleManager);
        }
    }

    public void onShutdown() {
        EntityCullingEngine.shutdown();
        if (discordRpcManager != null) {
            discordRpcManager.shutdown();
        }
        if (unfocusedFpsModule != null) {
            unfocusedFpsModule.restoreOnShutdown();
        }
        saveConfig();
    }

    public void onFrameStart(float partialTicks) {
        if (!started) {
            return;
        }
        Animation.tickFrame();
        if ((cpsModule != null && cpsModule.isEnabled()) || (keystrokesModule != null && keystrokesModule.isEnabled())) {
            ClickTracker.pollFrame();
        }
        EntityCullingEngine.onFrameStart();
        moduleManager.onFrame(partialTicks);
        eventBus.postFrame(partialTicks);
        if (PlumaBench.ENABLED) {
            PlumaBench.onFrame();
        }
    }

    public void onClientTick() {
        if (!started) {
            return;
        }
        MinecraftBridge b = MinecraftBridge.get();
        if (Keyboard.isCreated() && b.inGameHasFocus() && b.getCurrentScreen() == null) {
            boolean rShift = Keyboard.isKeyDown(Keyboard.KEY_RSHIFT);
            if (rShift && !rightShiftWasDown) {
                b.openClaraScreen(new HudEditorScreen());
            }
            rightShiftWasDown = rShift;
        } else {
            rightShiftWasDown = false;
        }
        b.pollMouseOnlyVanillaKeybinds();

        moduleManager.onTick();
        EntityCullingEngine.onClientTick();
        eventBus.postTick();
        if (PlumaBench.ENABLED) {
            PlumaBench.onTick();
        }
    }

    public void onRenderOverlay(float partialTicks) {
        if (!started) {
            return;
        }
        MinecraftBridge b = MinecraftBridge.get();
        Object currentScreen = b.getCurrentScreen();
        if (currentScreen != null) {
            Class<?> sc = currentScreen.getClass();
            if (sc == generatedHostClass) {
                return;
            }
            if (generatedHostClass == null && sc.getName().endsWith("GeneratedGuiScreenHost")) {
                generatedHostClass = sc;
                return;
            }
        }
        int[] metrics = b.getScaledMetrics();
        int sw = metrics[0];
        int sh = metrics[1];

        Render2D.beginUiBatch();
        try {
            if (damageTintModule != null && damageTintModule.isEnabled()) {
                damageTintModule.renderOverlay();
            }
            if (crosshairModule != null && crosshairModule.isEnabled()) {
                crosshairModule.renderOverlay();
            }

            HudModule[] huds = moduleManager.getActiveHudModules();
            for (int i = 0; i < huds.length; i++) {
                huds[i].renderForScreen(sw, sh, false);
            }
            eventBus.postRender2D(sw, sh, partialTicks);
        } finally {
            Render2D.endUiBatch();
            Render2D.restoreMinecraftOverlayState();
        }
    }

    public Object filterGuiScreen(Object requestedScreen) {
        if (!started) {
            bootstrap();
        }
        if (performanceModule != null && !performanceModule.isCustomMainMenuActive()) {
            return requestedScreen;
        }
        MinecraftBridge b = MinecraftBridge.get();
        if (b.isVanillaMainMenu(requestedScreen) || (requestedScreen == null && !b.hasWorld())) {
            return b.wrapClaraScreen(new ClaraMainMenu());
        }
        return requestedScreen;
    }
}
