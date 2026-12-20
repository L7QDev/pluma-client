package clara.client.module.impl;

import clara.client.module.HudModule;

/**
 * Displays elapsed time in the current Pluma Client play session (1-second cached string).
 */
public final class PlaytimeModule extends HudModule {
    private final long sessionStartMs = System.currentTimeMillis();
    private long lastSec = -1L;
    private String cachedText = "00:00";

    public PlaytimeModule() {
        super("playtime", "Playtime", "Mostra o tempo decorrido na sess\u00e3o atual de jogo.", false, 154.0f, 74.0f);
    }

    @Override
    protected void renderHud(boolean previewMode) {
        long secs = Math.max(0L, (System.currentTimeMillis() - sessionStartMs) / 1000L);
        if (secs != lastSec) {
            lastSec = secs;
            long h = secs / 3600L;
            long m = (secs % 3600L) / 60L;
            long s = secs % 60L;
            cachedText = h > 0 ? String.format("%dh %02dm %02ds", h, m, s) : String.format("%02d:%02d", m, s);
        }
        renderPill(cachedText);
    }
}
