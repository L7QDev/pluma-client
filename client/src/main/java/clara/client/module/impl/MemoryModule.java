package clara.client.module.impl;

import clara.client.module.HudModule;
import clara.client.module.setting.BooleanSetting;

/**
 * Live JVM heap memory monitor HUD widget with 250ms polling and string caching.
 */
public final class MemoryModule extends HudModule {
    private final BooleanSetting showMb = addSetting(
            new BooleanSetting("show_mb", "Mostrar em MB", false));

    private long lastPollMs;
    private long lastVal = Long.MIN_VALUE;
    private boolean lastMode;
    private String cachedText = "Mem: 0%";

    public MemoryModule() {
        super("memory", "Memory HUD", "Monitora uso de mem\u00f3ria RAM da JVM em tempo real.", false, 154.0f, 30.0f);
    }

    @Override
    protected void renderHud(boolean previewMode) {
        long now = System.currentTimeMillis();
        boolean mbMode = showMb.isEnabled();
        if (now - lastPollMs >= 250L || mbMode != lastMode) {
            lastPollMs = now;
            Runtime rt = Runtime.getRuntime();
            long max = Math.max(1L, rt.maxMemory());
            long used = Math.max(0L, rt.totalMemory() - rt.freeMemory());
            if (mbMode) {
                long usedMb = used / (1024L * 1024L);
                long maxMb = max / (1024L * 1024L);
                if (usedMb != lastVal || !lastMode) {
                    lastVal = usedMb;
                    lastMode = true;
                    cachedText = "Mem: " + usedMb + "/" + maxMb + " MB";
                }
            } else {
                long pct = Math.min(100L, Math.round((used * 100.0) / max));
                if (pct != lastVal || lastMode) {
                    lastVal = pct;
                    lastMode = false;
                    cachedText = "Mem: " + pct + "%";
                }
            }
        }
        renderPill(cachedText);
    }
}
