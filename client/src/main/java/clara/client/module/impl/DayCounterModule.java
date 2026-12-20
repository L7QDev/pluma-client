package clara.client.module.impl;

import clara.client.bridge.MinecraftBridge;
import clara.client.module.HudModule;

/**
 * Displays the current Minecraft world day counter (WorldTime / 24000) with string caching.
 */
public final class DayCounterModule extends HudModule {
    private long lastDays = Long.MIN_VALUE;
    private String cachedText = "Dia 0";

    public DayCounterModule() {
        super("day_counter", "DayCounter", "Exibe o contador de dias passados no mundo atual.", false, 154.0f, 96.0f);
    }

    @Override
    protected void renderHud(boolean previewMode) {
        MinecraftBridge b = MinecraftBridge.get();
        long days = b.hasWorld() ? Math.max(0L, b.getWorldTime() / 24000L) : (previewMode ? 12L : 0L);
        if (days != lastDays) {
            lastDays = days;
            cachedText = "Dia " + days;
        }
        renderPill(cachedText);
    }
}
